package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Tests the resolution of the official pack - the same resolution the script
 * {@code scripts/generate_allowlist.py} does, inside the running game.
 *
 * <p>The pack comes from the configuration repository of NoRisk. Parents first,
 * later parents overwrite earlier ones, the mods of the pack overwrite the inherited
 * ones, the excluded mods are removed last. The address of a mod is built from its
 * source: a direct address, a Maven repository or Modrinth.</p>
 */
class OfficialPackTest {
	/** The Maven repositories of the official configuration. */
	private static final String REPOSITORIES = """
			{"modrinth": "https://api.modrinth.com/maven/",
			 "noriskproduction": "https://maven.norisk.gg/repository/norisk-production/",
			 "fabric": "https://maven.fabricmc.net/"}
			""";

	/**
	 * A pack that inherits two parents and overrides one mod.
	 *
	 * <p>The later parent wins over the earlier one, the pack itself wins over both,
	 * and the excluded mod is gone.</p>
	 */
	@Test
	void parentsOverwriteEachOtherAndThePackWins() {
		String parentA = """
				{"mods": [
					{"id": "sodium", "displayName": "Sodium",
					 "source": {"type": "modrinth", "projectSlug": "sodium"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "OLD", "filename": null, "source": null}}}},
					{"id": "removed", "displayName": "Removed",
					 "source": {"type": "modrinth", "projectSlug": "removed"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "X1", "filename": null, "source": null}}}}
				]}
				""";
		String parentB = """
				{"excludeMods": ["removed"],
				 "mods": [
					{"id": "sodium", "displayName": "Sodium",
					 "source": {"type": "modrinth", "projectSlug": "sodium"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "NEW", "filename": null, "source": null}}}}
				]}
				""";
		String pack = """
				{"inheritsFrom": ["parent-a", "parent-b"],
				 "mods": [
					{"id": "nrc-client", "displayName": "NoRisk Client",
					 "source": {"type": "maven", "repositoryRef": "noriskproduction",
					 "groupId": "gg.norisk", "artifactId": "nrc-client"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "26.4.1", "filename": null, "source": null}}}}
				]}
				""";

		List<OfficialPack.Entry> entries = OfficialPack.resolve(REPOSITORIES,
				Map.of("parent-a", parentA, "parent-b", parentB, "norisk-prod", pack),
				"norisk-prod", "26.3", "fabric");

		assertEquals(2, entries.size(), "der ausgeschlossene Mod ist weg: " + entries);

		OfficialPack.Entry sodium = entries.stream()
				.filter(e -> e.id().equals("sodium")).findFirst().orElseThrow();

		assertEquals("https://api.modrinth.com/maven/maven/modrinth/sodium/NEW/sodium-NEW.jar",
				sodium.url(), "der spaetere Elternpack gewinnt");
		assertEquals("sodium-NEW.jar", sodium.target());

		OfficialPack.Entry client = entries.stream()
				.filter(e -> e.id().equals("nrc-client")).findFirst().orElseThrow();

		assertEquals("https://maven.norisk.gg/repository/norisk-production/gg/norisk/nrc-client/26.4.1/nrc-client-26.4.1.jar",
				client.url(), "ein Maven-Mod aus dem Repository des Packs");
	}

	/**
	 * The three kinds of sources, as the script builds them.
	 *
	 * <p>A direct address stands in the identifier itself. A Maven mod takes its
	 * repository from the configuration, a Modrinth mod its slug.</p>
	 */
	@Test
	void theThreeSourcesAreResolved() {
		String pack = """
				{"mods": [
					{"id": "direct", "displayName": "Direct",
					 "source": {"type": "url"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "https://example.com/direct-1.0.jar", "filename": "direct-1.0.jar", "source": null}}}},
					{"id": "mavenmod", "displayName": "Maven Mod",
					 "source": {"type": "maven", "repositoryRef": "fabric",
					 "groupId": "net.fabricmc", "artifactId": "fabric-api"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "0.141.0", "filename": null, "source": null}}}},
					{"id": "wrenched", "displayName": "Wrenched",
					 "source": {"type": "modrinth", "projectSlug": "wrenched"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "abc123", "filename": "custom-name.jar", "source": null}}}}
				]}
				""";

		List<OfficialPack.Entry> entries = OfficialPack.resolve(REPOSITORIES,
				Map.of("norisk-prod", pack), "norisk-prod", "26.3", "fabric");

		assertEquals(3, entries.size(), entries.toString());
		assertEquals("https://example.com/direct-1.0.jar", entries.get(0).url());
		assertEquals("direct-1.0.jar", entries.get(0).target());
		assertEquals("https://maven.fabricmc.net/net/fabricmc/fabric-api/0.141.0/fabric-api-0.141.0.jar",
				entries.get(1).url());
		assertEquals("https://api.modrinth.com/maven/maven/modrinth/wrenched/abc123/custom-name.jar",
				entries.get(2).url(), "der Dateiname des Packs gewinnt ueber den gebauten");
		assertEquals("custom-name.jar", entries.get(2).target());
	}

	/**
	 * A source that the build itself carries wins over the source of the mod.
	 */
	@Test
	void theSourceOfTheBuildWins() {
		String pack = """
				{"mods": [
					{"id": "special", "displayName": "Special",
					 "source": {"type": "modrinth", "projectSlug": "special"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "https://example.com/special.jar",
					 "filename": "special.jar",
					 "source": {"type": "url"}}}}}
				]}
				""";

		List<OfficialPack.Entry> entries = OfficialPack.resolve(REPOSITORIES,
				Map.of("norisk-prod", pack), "norisk-prod", "26.3", "fabric");

		assertEquals(1, entries.size());
		assertEquals("https://example.com/special.jar", entries.get(0).url());
	}

	/**
	 * A mod without a build for this game is not in the pack - and a pack that cannot
	 * be read resolves to nothing.
	 */
	@Test
	void nothingComesOutOfNothing() {
		String pack = """
				{"mods": [
					{"id": "oldonly", "displayName": "Old Only",
					 "source": {"type": "modrinth", "projectSlug": "oldonly"},
					 "compatibility": {"1.21.1": {"fabric": {"identifier": "old1", "filename": null, "source": null}}}}
				]}
				""";

		assertTrue(OfficialPack.resolve(REPOSITORIES, Map.of("norisk-prod", pack),
				"norisk-prod", "26.3", "fabric").isEmpty());
		assertTrue(OfficialPack.resolve("", Map.of(), "norisk-prod", "26.3", "fabric").isEmpty());
		assertTrue(OfficialPack.resolve(REPOSITORIES, Map.of("norisk-prod", "{kaputt"),
				"norisk-prod", "26.3", "fabric").isEmpty());
		assertTrue(OfficialPack.resolve(REPOSITORIES, Map.of("norisk-prod", pack),
				"norisk-prod", "", "fabric").isEmpty());
	}

	/**
	 * A pack that inherits itself does not loop forever, and an unknown repository
	 * makes the mod undownloadable instead of inventing an address.
	 */
	@Test
	void aLoopAndAnUnknownRepositoryGiveNothing() {
		String loop = """
				{"inheritsFrom": ["norisk-prod"],
				 "mods": [
					{"id": "loopy", "displayName": "Loopy",
					 "source": {"type": "maven", "repositoryRef": "gibtsnicht",
					 "groupId": "x", "artifactId": "y"},
					 "compatibility": {"26.3": {"fabric": {"identifier": "1", "filename": null, "source": null}}}}
				]}
				""";

		assertTrue(OfficialPack.resolve(REPOSITORIES, Map.of("norisk-prod", loop),
				"norisk-prod", "26.3", "fabric").isEmpty(),
				"unbekanntes Repository: keine erfundene Adresse");
	}
}
