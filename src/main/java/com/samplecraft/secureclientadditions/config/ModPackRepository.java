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
	public static final String ADMINS_FILE = "admins.json";
	public static final String DISABLED_FUNCTIONS_FILE = "disabled-norisk-functions.json";
	public static final String BANS_FILE = "bans.json";
	public static final String FORCED_CONFIG_DIR = "forced-configs";
	public static final String FILES_DIR = "files";

	/**
	 * The folder in which the mods of the official NoRisk repositories are kept.
	 *
	 * <p>The official launcher does the same: it downloads every mod once into a central cache and
	 * copies it from there into the instance. The mod pack itself only names the mods and their
	 * addresses, it never carries the jars.</p>
	 */
	public static final String MOD_CACHE_DIR = "mod_cache";

	/**
	 * Switches the download of the allowed files off.
	 *
	 * <p>The runtime test uses it so that the test does not download the mods of the official
	 * pack. The system property {@code secureclientadditions.noDownloads} and the environment
	 * variable {@code SECURECLIENTADDITIONS_NO_DOWNLOADS} both work.</p>
	 */
	public static final String PROPERTY_NO_DOWNLOADS = "secureclientadditions.noDownloads";
	public static final String ENV_NO_DOWNLOADS = "SECURECLIENTADDITIONS_NO_DOWNLOADS";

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

	/**
	 * Downloads a file from an absolute address.
	 *
	 * <p>The NoRisk mods are not stored in the mod pack repository. They are downloaded from the
	 * official NoRisk repositories, the same way the official launcher does it with its mod cache,
	 * and the allow list only names them with their address and their hash. The file is kept in
	 * the mod cache, so that the client keeps working while offline and downloads every mod only
	 * once.</p>
	 */
	public Optional<byte[]> fetchUrl(String absoluteUrl) {
		if (absoluteUrl == null || absoluteUrl.isBlank()) {
			return Optional.empty();
		}

		Path cached = modCacheDir().resolve(cacheNameOf(absoluteUrl));

		// The cache is asked first, so that a mod is downloaded only once.
		try {
			if (Files.isRegularFile(cached)) {
				return Optional.of(Files.readAllBytes(cached));
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not read the cached mod {}: {}", cached, e.toString());
		}

		if (downloadsDisabled()) {
			SecureClientAdditions.LOGGER.info("The download of {} is switched off", absoluteUrl);
			return Optional.empty();
		}

		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(absoluteUrl))
					.timeout(Duration.ofSeconds(60))
					.header("User-Agent", "SecureClientAdditions/" + SecureClientAdditions.version())
					.GET()
					.build();

			HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());

			if (response.statusCode() == 200 && response.body() != null) {
				store(cached, response.body());
				return Optional.of(response.body());
			}

			SecureClientAdditions.LOGGER.warn("The server answered {} for {}", response.statusCode(), absoluteUrl);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			SecureClientAdditions.LOGGER.warn("The download of {} was interrupted", absoluteUrl);
		} catch (IOException | RuntimeException e) {
			SecureClientAdditions.LOGGER.warn("Could not download {}: {}", absoluteUrl, e.toString());
		}

		return Optional.empty();
	}

	/** The folder in which the mods of the official NoRisk repositories are kept. */
	public Path modCacheDir() {
		return cacheDir.resolve(MOD_CACHE_DIR);
	}

	/** Whether the download of the allowed files is switched off. */
	public static boolean downloadsDisabled() {
		String property = System.getProperty(PROPERTY_NO_DOWNLOADS);

		if (property != null && !property.isBlank()) {
			return Boolean.parseBoolean(property.trim());
		}

		String env = System.getenv(ENV_NO_DOWNLOADS);

		return env != null && !env.isBlank() && Boolean.parseBoolean(env.trim());
	}

	private static void store(Path file, byte[] data) {
		try {
			Files.createDirectories(file.getParent());
			Files.write(file, data);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not store {}: {}", file, e.toString());
		}
	}

	private static String fileNameOf(String url) {
		int query = url.indexOf('?');
		String path = query < 0 ? url : url.substring(0, query);

		int slash = path.lastIndexOf('/');

		return slash < 0 ? "file" : path.substring(slash + 1);
	}

	/**
	 * The name of a file in the mod cache.
	 *
	 * <p>The name of the file alone is not enough: two different addresses can carry the
	 * same file name - for example when the address has a version or a token in it. The
	 * first file that was downloaded would then be used for the second one as well, and the
	 * second mod would never be installed because its hash does not match. The name
	 * therefore carries a fingerprint of the address.</p>
	 *
	 * @param url the address of the file
	 * @return the name of the file in the cache
	 */
	public static String cacheNameOf(String url) {
		String name = fileNameOf(url);
		String fingerprint = fingerprintOf(url);

		int dot = name.lastIndexOf('.');

		if (dot <= 0) {
			return name + "-" + fingerprint;
		}

		return name.substring(0, dot) + "-" + fingerprint + name.substring(dot);
	}

	/** A short, stable fingerprint of an address. */
	private static String fingerprintOf(String url) {
		try {
			byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
					.digest(url.getBytes(StandardCharsets.UTF_8));

			return java.util.HexFormat.of().formatHex(digest, 0, 6);
		} catch (java.security.NoSuchAlgorithmException e) {
			return "000000000000";
		}
	}

	/** Returns the cached copy of a repository file, if there is one. */
	public Optional<byte[]> cached(String relativePath) {
		Path cacheFile = cacheFile(relativePath);

		if (cacheFile == null) {
			return Optional.empty();
		}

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

		if (cacheFile == null) {
			SecureClientAdditions.LOGGER.warn("The path {} lies outside of the cache - it is not cached",
					relativePath);
			return;
		}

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

	/**
	 * The place of a file of the repository in the local cache.
	 *
	 * <p>The path comes from the mod pack. It must stay inside the cache folder - otherwise
	 * a mod pack could write and read files anywhere on the computer of the player.</p>
	 *
	 * @param relativePath the path of the file in the repository
	 * @return the place in the cache, or {@code null} when the path leaves the cache
	 */
	private Path cacheFile(String relativePath) {
		return ConfigPaths.inside(cacheDir, relativePath);
	}

	/** Copies a file that was downloaded into the cache into its final destination. */
	public void copyFromCache(String relativePath, Path destination) {
		try {
			Path cacheFile = cacheFile(relativePath);

			if (cacheFile == null || !Files.isRegularFile(cacheFile)) {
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
