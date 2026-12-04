package com.samplecraft.secureclientadditions.config;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Optional;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Thin HTTP client for the external mod pack repository. The repository is the single source of
 * truth for every configuration value of this mod - the mod itself never stores a configuration.
 *
 * <p>The base url can be overridden with the system property {@code secureclientadditions.repoBaseUrl},
 * the environment variable {@code SECURECLIENTADDITIONS_REPO_BASE_URL} or a plain text file
 * {@code <gameDir>/secure-client-additions/repo-url.txt}.</p>
 */
public final class ModPackRepository {
	public static final String DEFAULT_BASE_URL = "https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/secure-client";
	public static final String PROPERTY_BASE_URL = "secureclientadditions.repoBaseUrl";
	public static final String ENV_BASE_URL = "SECURECLIENTADDITIONS_REPO_BASE_URL";
	public static final String GAME_DIR_PROPERTY = "secureclientadditions.gameDir";

	public static final String MAIN_FILE = "main.json";
	public static final String ALLOWLIST_FILE = "allowlist.json";
	public static final String ALLOWED_USERNAMES_FILE = "allowed-usernames.json";
	public static final String DISABLED_FUNCTIONS_FILE = "disabled-norisk-functions.json";
	public static final String BANS_FILE = "bans.json";
	public static final String FORCED_CONFIG_DIR = "forced-configs";
	public static final String FILES_DIR = "files";

	private final String baseUrl;
	private final Path cacheDir;
	private final HttpClient httpClient;

	public ModPackRepository() {
		this.baseUrl = resolveBaseUrl();
		this.cacheDir = gameDirectory().resolve("secure-client-additions").resolve("cache");
		this.httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(10))
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();
	}

	public String baseUrl() {
		return baseUrl;
	}

	public Path cacheDir() {
		return cacheDir;
	}

	/** Downloads a file from the repository. Returns an empty optional when it is not available. */
	public Optional<byte[]> fetch(String relativePath) {
		String url = url(relativePath);

		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url))
					.timeout(Duration.ofSeconds(20))
					.header("User-Agent", "SecureClientAdditions/" + SecureClientAdditions.version())
					.GET()
					.build();

			HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());

			if (response.statusCode() == 200 && response.body() != null) {
				cache(relativePath, response.body());
				return Optional.of(response.body());
			}

			SecureClientAdditions.LOGGER.warn("Repository answered {} for {}", response.statusCode(), url);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			SecureClientAdditions.LOGGER.warn("The download of {} was interrupted", url);
		} catch (IOException | RuntimeException e) {
			SecureClientAdditions.LOGGER.warn("Could not download {}: {}", url, e.toString());
		}

		return cached(relativePath);
	}

	/** Downloads a text file from the repository. */
	public Optional<String> fetchText(String relativePath) {
		return fetch(relativePath).map(body -> new String(body, StandardCharsets.UTF_8));
	}

	/** Returns the cached copy of a repository file, if there is one. */
	public Optional<byte[]> cached(String relativePath) {
		Path cacheFile = cacheFile(relativePath);

		try {
			if (Files.isRegularFile(cacheFile)) {
				return Optional.of(Files.readAllBytes(cacheFile));
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not read cached file {}: {}", cacheFile, e.toString());
		}

		return Optional.empty();
	}

	/** Stores a copy of a repository file locally so that the client keeps working while offline. */
	public void cache(String relativePath, byte[] data) {
		Path cacheFile = cacheFile(relativePath);

		try {
			Files.createDirectories(cacheFile.getParent());
			Files.write(cacheFile, data);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not cache {}: {}", relativePath, e.toString());
		}
	}

	/** Stores a text file in the local cache (used for files that are created by the client). */
	public void cacheText(String relativePath, String content) {
		cache(relativePath, content.getBytes(StandardCharsets.UTF_8));
	}

	public String url(String relativePath) {
		String cleaned = relativePath.startsWith("/") ? relativePath.substring(1) : relativePath;
		return baseUrl.endsWith("/") ? baseUrl + cleaned : baseUrl + "/" + cleaned;
	}

	private Path cacheFile(String relativePath) {
		String cleaned = relativePath.replace('\\', '/');

		while (cleaned.startsWith("/")) {
			cleaned = cleaned.substring(1);
		}

		return cacheDir.resolve(cleaned).normalize();
	}

	/** Copies a file that was downloaded into the cache into its final destination. */
	public void copyFromCache(String relativePath, Path destination) {
		try {
			Path cacheFile = cacheFile(relativePath);

			if (!Files.isRegularFile(cacheFile)) {
				return;
			}

			Files.createDirectories(destination.getParent());
			Files.copy(cacheFile, destination, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not copy {} to {}: {}", relativePath, destination, e.toString());
		}
	}

	/**
	 * The directory of the game. The system property {@code secureclientadditions.gameDir} can be
	 * used to point the mod at another directory, which is needed when the mod is tested outside
	 * of a running game.
	 */
	public static Path gameDirectory() {
		String override = System.getProperty(GAME_DIR_PROPERTY);

		if (override != null && !override.isBlank()) {
			return Path.of(override);
		}

		try {
			return FabricLoader.getInstance().getGameDir();
		} catch (Throwable t) {
			// The mod runs outside of the game, for example in a test.
			return Path.of(".");
		}
	}

	private static String resolveBaseUrl() {
		String property = System.getProperty(PROPERTY_BASE_URL);

		if (property != null && !property.isBlank()) {
			return stripTrailingSlash(property.trim());
		}

		String env = System.getenv(ENV_BASE_URL);

		if (env != null && !env.isBlank()) {
			return stripTrailingSlash(env.trim());
		}

		try {
			Path file = gameDirectory().resolve("secure-client-additions").resolve("repo-url.txt");

			if (Files.isRegularFile(file)) {
				String content = Files.readString(file, StandardCharsets.UTF_8).trim();

				if (!content.isBlank()) {
					return stripTrailingSlash(content);
				}
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not read the repository url override: {}", e.toString());
		}

		return DEFAULT_BASE_URL;
	}

	private static String stripTrailingSlash(String value) {
		String result = value;

		while (result.endsWith("/")) {
			result = result.substring(0, result.length() - 1);
		}

		return result;
	}
}
