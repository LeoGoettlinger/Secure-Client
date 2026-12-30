package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integration test of the mod pack configuration.
 *
 * <p>The test serves the files of the mod pack with a small HTTP server, reads them with the
 * same repository class that the mod uses at runtime and checks that every field of the mod pack
 * ends up in the configuration. The files in {@code src/test/resources/sc-modpack} are a copy of
 * the {@code secure-client} folder of https://github.com/LeoGoettlinger/SC-ModPack.</p>
 */
class ScModPackTest {
	private HttpServer server;
	private Path fixture;
	private Path gameDirectory;

	@BeforeEach
	void startServer() throws IOException {
		fixture = Path.of(URI.create(ScModPackTest.class.getResource("/sc-modpack").toString()));
		gameDirectory = Files.createTempDirectory("sc-modpack-test");

		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			String name = exchange.getRequestURI().getPath();

			if (name.startsWith("/")) {
				name = name.substring(1);
			}

			Path file = fixture.resolve(name).normalize();

			if (!file.startsWith(fixture) || !Files.isRegularFile(file)) {
				exchange.sendResponseHeaders(404, -1);
				exchange.close();
				return;
			}

			byte[] body = Files.readAllBytes(file);

			exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
			exchange.sendResponseHeaders(200, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();

		System.setProperty(ModPackRepository.GAME_DIR_PROPERTY, gameDirectory.toString());
		System.setProperty(ModPackRepository.PROPERTY_BASE_URL, baseUrl());
	}

	@AfterEach
	void stopServer() {
		System.clearProperty(ModPackRepository.PROPERTY_BASE_URL);
		System.clearProperty(ModPackRepository.GAME_DIR_PROPERTY);

		if (server != null) {
			server.stop(0);
		}
	}

	private String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@Test
	void everyFileOfTheModPackIsDownloaded() {
		ModPackRepository repository = new ModPackRepository();

		assertTrue(repository.fetchText(ModPackRepository.MAIN_FILE).isPresent());
		assertTrue(repository.fetchText(ModPackRepository.ALLOWLIST_FILE).isPresent());
		assertTrue(repository.fetchText(ModPackRepository.ALLOWED_USERNAMES_FILE).isPresent());
		assertTrue(repository.fetchText(ModPackRepository.DISABLED_FUNCTIONS_FILE).isPresent());
		assertTrue(repository.fetchText(ModPackRepository.BANS_FILE).isPresent());
		assertTrue(repository.fetchText(ModPackRepository.ADMINS_FILE).isPresent());
	}

	@Test
	void theAdministratorsOfTheModPackAreRead() {
		ScConfig.Data config = readConfig();

		// The administrator of the mod pack is recognised by its UUID.
		assertEquals(1, config.admins().size());
		assertTrue(config.isAdmin(java.util.UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5")));
		assertFalse(config.isAdmin(java.util.UUID.fromString("11111111-2222-3333-4444-555555555555")));

		// Every entry names its account - the list has no weak entry that is only
		// recognised by the name.
		assertFalse(config.admins().hasNameOnlyEntries());
	}

	@Test
	void theWholeModPackIsRead() {
		ScConfig.Data config = readConfig();

		// The server part of the main file.
		assertEquals(25565, config.serverPort());
		assertEquals("Server Spielen", config.serverLabel());

		// The features of the main file.
		assertTrue(config.modCheckEnabled());
		assertTrue(config.resourcePackCheckEnabled());
		assertTrue(config.shaderCheckEnabled());
		assertTrue(config.injectionCheckEnabled());
		assertFalse(config.forceConfigFilesEnabled());
		assertTrue(config.noriskFunctionsEnabled());
		assertTrue(config.requireModOnServer());
		assertEquals(15, config.kickTimeoutSeconds());
		assertEquals(300, config.checkIntervalSeconds());

		// Nothing is deactivated and nobody is banned.
		assertFalse(config.deactivated());
		assertFalse(config.globalDeactivated());
		assertTrue(config.bans().isEmpty());
		assertTrue(config.disabledNoriskFunctions().isEmpty());

		// The administrator of the mod pack is always exempt.
		assertEquals(List.of("Sample_Craft"), config.allowedUsernames());
		assertTrue(config.isAllowedUsername("sample_craft"));

		// The allow list of the mod pack: the 25 mods of the official production pack
		// for Minecraft 26.3 with Fabric - and the mod itself, which updates itself
		// from the mod pack.
		assertEquals(26, config.allowedMods().size());
		assertTrue(config.allowedResourcePacks().isEmpty());
		assertTrue(config.allowedShaders().isEmpty());
		assertTrue(config.allowedAgents().isEmpty());
		assertTrue(config.blockedKeywords().contains("wurst"));
		assertTrue(config.restoreMissingFiles());

		// The mod pack does not force any config file at the moment.
		assertEquals(0, config.forcedConfigFiles().size());
	}

	@Test
	void theAllowedModsAreTheOfficialNoRiskMods() {
		ScConfig.Data config = readConfig();
		List<String> ids = config.allowedMods().stream().map(ScConfig.AllowedEntry::id).toList();

		assertTrue(ids.contains("nrc-client"));
		assertTrue(ids.contains("nrc-abstraction"));
		assertTrue(ids.contains("sodium"));

		// The mod itself is on the list as well - it updates itself from the mod pack.
		assertTrue(ids.contains("secureclientadditions"));

		assertEquals(26, ids.size());
		assertEquals(26, ids.stream().distinct().count());

		for (ScConfig.AllowedEntry entry : config.allowedMods()) {
			assertFalse(entry.id().isBlank());
			assertFalse(entry.name().isBlank());
		}
	}

	@Test
	void noAllowedModIsOnTheBlockList() {
		ScConfig.Data config = readConfig();

		for (ScConfig.AllowedEntry entry : config.allowedMods()) {
			for (String keyword : config.blockedKeywords()) {
				String normalized = ScConfig.normalize(keyword);

				assertFalse(ScConfig.normalize(entry.id()).contains(normalized),
						entry.id() + " is blocked by " + keyword);
				assertFalse(ScConfig.normalize(entry.name()).contains(normalized),
						entry.name() + " is blocked by " + keyword);
			}
		}
	}

	@Test
	void everyForcedConfigFileExistsInTheRepository() {
		ScConfig.Data config = readConfig();
		ModPackRepository repository = new ModPackRepository();

		for (ScConfig.ForcedConfig forced : config.forcedConfigFiles()) {
			assertNotNull(repository.fetchText(forced.path()).orElse(null),
					"The forced config file " + forced.path() + " is missing in the mod pack");
		}
	}

	@Test
	void everyAllowedFileExistsInTheRepository() {
		ScConfig.Data config = readConfig();
		ModPackRepository repository = new ModPackRepository();

		List<ScConfig.AllowedEntry> entries = new java.util.ArrayList<>();

		entries.addAll(config.allowedMods());
		entries.addAll(config.allowedResourcePacks());
		entries.addAll(config.allowedShaders());
		entries.addAll(config.allowedAgents());

		for (ScConfig.AllowedEntry entry : entries) {
			if (entry.file() == null || entry.file().isBlank()) {
				continue;
			}

			assertNotNull(repository.fetch(entry.file()).orElse(null),
					"The file " + entry.file() + " is missing in the mod pack");
		}
	}

	/**
	 * The NoRisk mods are not stored in the mod pack. They are named with their address, so that
	 * the client can download them from the official NoRisk repositories the same way the
	 * official launcher does it with its mod cache.
	 */
	@Test
	void everyAllowedEntryHasASource() {
		ScConfig.Data config = readConfig();

		List<ScConfig.AllowedEntry> entries = new java.util.ArrayList<>();

		entries.addAll(config.allowedMods());
		entries.addAll(config.allowedResourcePacks());
		entries.addAll(config.allowedShaders());
		entries.addAll(config.allowedAgents());

		for (ScConfig.AllowedEntry entry : entries) {
			assertTrue(entry.hasSource(),
					"The entry " + entry.name() + " has neither a file nor an address");

			assertFalse(entry.targetName().isBlank(),
					"The entry " + entry.name() + " has no target name");
		}
	}

	@Test
	void everyAddressOfTheAllowListIsSecure() {
		ScConfig.Data config = readConfig();

		for (ScConfig.AllowedEntry entry : config.allowedMods()) {
			String url = entry.url();

			if (url == null || url.isBlank()) {
				continue;
			}

			URI uri = URI.create(url);

			assertEquals("https", uri.getScheme(), "The address " + url + " is not secure");
			assertNotNull(uri.getHost(), "The address " + url + " has no host");
		}
	}

	/**
	 * The NoRisk mods are named with their address, so that the client can download them the same
	 * way the official launcher does it with its mod cache. The mod pack itself carries no jars.
	 */
	@Test
	void theNoRiskModsAreNamedWithTheirAddress() {
		ScConfig.Data config = readConfig();

		int withAddress = 0;

		for (ScConfig.AllowedEntry entry : config.allowedMods()) {
			if (entry.url() == null || entry.url().isBlank()) {
				continue;
			}

			withAddress++;

			assertTrue(entry.url().contains("/"),
					"The address " + entry.url() + " has no file name");
			assertTrue(entry.targetName().endsWith(".jar"),
					"The target " + entry.targetName() + " is no jar");
		}

		assertEquals(config.allowedMods().size(), withAddress,
				"Every mod of the official pack is named with its address");
	}

	/** A file of the mod pack is downloaded into the cache and kept there. */
	@Test
	void aFileOfTheModPackIsCached() {
		ModPackRepository repository = new ModPackRepository();

		Optional<byte[]> content = repository.fetch(ModPackRepository.ALLOWLIST_FILE);

		assertTrue(content.isPresent(), "The allow list was not downloaded");
		assertTrue(repository.cached(ModPackRepository.ALLOWLIST_FILE).isPresent(),
				"The allow list was not cached");
	}

	/**
	 * A mod that is named with an address is downloaded into the mod cache and kept there.
	 *
	 * <p>This is what the official launcher does as well: it downloads every mod once into its
	 * central cache and copies it from there into the instance.</p>
	 */
	@Test
	void aModIsDownloadedIntoTheModCache() {
		ModPackRepository repository = new ModPackRepository();

		String address = baseUrl() + "/" + ModPackRepository.ALLOWLIST_FILE;

		Optional<byte[]> content = repository.fetchUrl(address);

		assertTrue(content.isPresent(), "The mod was not downloaded");

		Path cached = repository.modCacheDir()
				.resolve(ModPackRepository.cacheNameOf(address));

		assertTrue(Files.isRegularFile(cached),
				"The mod is not in the mod cache: " + cached);

		// The second call does not download anything again.
		Optional<byte[]> again = repository.fetchUrl(address);

		assertTrue(again.isPresent(), "The mod was not found in the cache");
	}

	/** The download can be switched off, so that a test does not pull the mods from the net. */
	@Test
	void theDownloadCanBeSwitchedOff() {
		ModPackRepository repository = new ModPackRepository();

		System.setProperty(ModPackRepository.PROPERTY_NO_DOWNLOADS, "true");

		try {
			assertTrue(ModPackRepository.downloadsDisabled(), "The download was not switched off");

			String address = baseUrl() + "/" + ModPackRepository.BANS_FILE;

			assertTrue(repository.fetchUrl(address).isEmpty(), "The file was downloaded anyway");
		} finally {
			System.clearProperty(ModPackRepository.PROPERTY_NO_DOWNLOADS);
		}

		assertFalse(ModPackRepository.downloadsDisabled(), "The download stayed switched off");
	}

	@Test
	void theFilesOfTheModPackAreValidJson() throws IOException {
		for (String name : List.of(ModPackRepository.MAIN_FILE, ModPackRepository.ALLOWLIST_FILE,
				ModPackRepository.ALLOWED_USERNAMES_FILE, ModPackRepository.DISABLED_FUNCTIONS_FILE,
				ModPackRepository.BANS_FILE)) {
			String content = Files.readString(fixture.resolve(name), StandardCharsets.UTF_8);

			assertFalse(content.isBlank());

			com.google.gson.JsonElement element = com.google.gson.JsonParser.parseString(content);

			// A broken file would be treated like a missing file by the parser.
			assertTrue(element.isJsonObject() || element.isJsonArray(),
					name + " is not valid json");
		}
	}

	/**
	 * The path of a file of the mod pack must not be able to leave the cache.
	 *
	 * <p>The path comes from the mod pack. A path with a {@code ..} in it would write a
	 * file anywhere on the computer of the player.</p>
	 */
	@Test
	void theCacheCannotBeLeft() throws IOException {
		ModPackRepository repository = new ModPackRepository();

		Path outside = gameDirectory.getParent().resolve("outside-the-cache.txt");

		repository.cache("../outside-the-cache.txt", "secret".getBytes(StandardCharsets.UTF_8));

		assertFalse(Files.exists(outside), "A file was written outside of the cache");
		assertTrue(repository.cached("../outside-the-cache.txt").isEmpty(),
				"A file was read from outside of the cache");
	}

	/** A file of the mod pack is written into the cache and nowhere else. */
	@Test
	void aFileOfTheModPackIsWrittenIntoTheCache() throws IOException {
		ModPackRepository repository = new ModPackRepository();

		repository.cache("files/mods/test.jar", "content".getBytes(StandardCharsets.UTF_8));

		Path expected = repository.cacheDir().resolve("files").resolve("mods").resolve("test.jar");

		assertTrue(Files.isRegularFile(expected), "The file is not in the cache: " + expected);
		assertEquals("content", Files.readString(expected));
	}

	/**
	 * Two different addresses can carry the same file name.
	 *
	 * <p>They must not share a place in the cache - otherwise the first file that was
	 * downloaded would be used for the second one as well, and the second mod would never
	 * be installed because its hash does not match.</p>
	 */
	@Test
	void twoAddressesWithTheSameNameGetDifferentPlaces() {
		String first = ModPackRepository.cacheNameOf("https://example.org/mods/mod.jar");
		String second = ModPackRepository.cacheNameOf("https://other.example.org/mods/mod.jar");

		assertFalse(first.equals(second), "Two addresses share one place in the cache");
		assertTrue(first.startsWith("mod-"), "The name is not built from the file name: " + first);
		assertTrue(first.endsWith(".jar"), "The ending is not kept: " + first);
	}

	@Test
	void theSameAddressAlwaysGetsTheSamePlace() {
		String first = ModPackRepository.cacheNameOf("https://example.org/mods/mod.jar");
		String second = ModPackRepository.cacheNameOf("https://example.org/mods/mod.jar");

		assertEquals(first, second);
	}

	@Test
	void aFileWithoutAnEndingStillGetsAName() {
		String name = ModPackRepository.cacheNameOf("https://example.org/mods/mod");

		assertTrue(name.startsWith("mod-"), "The name is not built from the file name: " + name);
	}

	private ScConfig.Data readConfig() {
		ModPackRepository repository = new ModPackRepository();

		return ScConfig.merge(
			repository.fetchText(ModPackRepository.MAIN_FILE).orElse(null),
			repository.fetchText(ModPackRepository.ALLOWLIST_FILE).orElse(null),
			repository.fetchText(ModPackRepository.ALLOWED_USERNAMES_FILE).orElse(null),
			repository.fetchText(ModPackRepository.DISABLED_FUNCTIONS_FILE).orElse(null),
			repository.fetchText(ModPackRepository.BANS_FILE).orElse(null),
			repository.fetchText(ModPackRepository.ADMINS_FILE).orElse(null));
	}
}
