package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for the parsing of the configuration files of the mod pack repository.
 */
class ScConfigTest {
	@Test
	void defaultsAreUsedWhenNoFileIsAvailable() {
		ScConfig.Data config = ScConfig.merge(null, null, null, null, null);

		assertEquals("", config.serverAddress());
		assertEquals(25565, config.serverPort());
		assertEquals("Secure Client", config.serverLabel());
		assertTrue(config.modCheckEnabled());
		assertTrue(config.requireModOnServer());
		assertEquals(15, config.kickTimeoutSeconds());
		assertTrue(config.allowedMods().isEmpty());
		assertFalse(config.deactivated());
	}

	@Test
	void theServerIsReadFromTheMainFile() {
		String main = """
				{
				  "server": { "address": "play.example.com", "port": 25566, "label": "Mein Server" },
				  "features": { "modCheck": false, "kickTimeoutSeconds": 42 }
				}
				""";

		ScConfig.Data config = ScConfig.merge(main, null, null, null, null);

		assertEquals("play.example.com", config.serverAddress());
		assertEquals(25566, config.serverPort());
		assertEquals("Mein Server", config.serverLabel());
		assertFalse(config.modCheckEnabled());
		assertEquals(42, config.kickTimeoutSeconds());
		assertEquals("play.example.com:25566", config.serverHostPort());
	}

	@Test
	void flatValuesAreAlsoAccepted() {
		String main = """
				{ "serverAddress": "flat.example.com", "serverPort": 25567, "modCheck": false }
				""";

		ScConfig.Data config = ScConfig.merge(main, null, null, null, null);

		assertEquals("flat.example.com", config.serverAddress());
		assertEquals(25567, config.serverPort());
		assertFalse(config.modCheckEnabled());
	}

	@Test
	void anAddressWithAPortIsNotChanged() {
		String main = """
				{ "server": { "address": "play.example.com:25599" } }
				""";

		ScConfig.Data config = ScConfig.merge(main, null, null, null, null);

		assertEquals("play.example.com:25599", config.serverHostPort());
	}

	@Test
	void theAllowListIsRead() {
		String allowlist = """
				{
				  "mods": [
				    { "id": "sodium", "name": "Sodium", "version": "0.6.0", "sha256": "abc" },
				    { "name": "OptiFine" }
				  ],
				  "resourcePacks": [ { "name": "MyPack.zip" } ],
				  "shaders": [ { "name": "Complementary.zip" } ],
				  "agents": [ { "name": "agent.jar" } ],
				  "blockedKeywords": [ "wurst" ],
				  "restoreMissingFiles": true
				}
				""";

		ScConfig.Data config = ScConfig.merge(null, allowlist, null, null, null);

		assertEquals(2, config.allowedMods().size());
		assertEquals(1, config.allowedResourcePacks().size());
		assertEquals(1, config.allowedShaders().size());
		assertEquals(1, config.allowedAgents().size());
		assertEquals(List.of("wurst"), config.blockedKeywords());
		assertTrue(config.restoreMissingFiles());

		ScConfig.AllowedEntry sodium = config.allowedMods().get(0);
		assertEquals("sodium", sodium.id());
		assertEquals("Sodium", sodium.name());
		assertTrue(sodium.hasHash());
		assertTrue(sodium.matchesHash("ABC"));
		assertFalse(sodium.matchesHash("def"));
		assertTrue(sodium.matchesVersion("0.6.0"));
		assertFalse(sodium.matchesVersion("0.5.0"));

		ScConfig.AllowedEntry optifine = config.allowedMods().get(1);
		assertFalse(optifine.hasHash());
		// Ohne Hash gibt es nichts zu vergleichen - die bereits installierte Datei
		// bleibt. Heruntergeladen wird sie trotzdem nicht, siehe isDownloadable().
		assertTrue(optifine.matchesHash("irgendwas"));
	}

	/**
	 * A file is only downloaded when the allow list names its hash. Without a hash the file
	 * cannot be checked - a wrong file would end up in the game otherwise.
	 */
	@Test
	void aFileIsOnlyDownloadedWhenItsHashIsKnown() {
		ScConfig.AllowedEntry withHash = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", "files/mods/sodium.jar", "sodium.jar", null);

		assertTrue(withHash.isDownloadable());

		ScConfig.AllowedEntry withoutHash = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, "0.6.0", "files/mods/sodium.jar", "sodium.jar", null);

		assertFalse(withoutHash.isDownloadable());

		// A blank hash is as good as no hash.
		ScConfig.AllowedEntry withBlankHash = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"   ", "0.6.0", "files/mods/sodium.jar", "sodium.jar", null);

		assertFalse(withBlankHash.isDownloadable());

		// Without an address there is nothing to download.
		ScConfig.AllowedEntry withoutSource = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, "sodium.jar", null);

		assertFalse(withoutSource.isDownloadable());
	}

	/** A file that is not in the game folder is never touched. */
	@Test
	void theNameOfTheFileInTheGameFolderIsTakenFromTheTarget() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", "files/mods/sodium-0.6.0.jar", null, null);

		assertEquals("sodium-0.6.0.jar", entry.targetName());
	}

	@Test
	void allowedUsernamesAreReadFromAnArrayAndFromAnObject() {
		ScConfig.Data fromArray = ScConfig.merge(null, null, """
				[ "SampleCraft", "Admin" ]
				""", null, null);

		assertEquals(2, fromArray.allowedUsernames().size());
		assertTrue(fromArray.isAllowedUsername("samplecraft"));
		assertTrue(fromArray.isAllowedUsername("ADMIN"));
		assertFalse(fromArray.isAllowedUsername("someone"));

		ScConfig.Data fromObject = ScConfig.merge(null, null, """
				{ "usernames": [ "Player1" ] }
				""", null, null);

		assertEquals(List.of("Player1"), fromObject.allowedUsernames());
	}

	@Test
	void bansAreRead() {
		String bans = """
				{
				  "deactivated": true,
				  "entries": [
				    { "username": "Cheater", "reason": "Cheating", "duration": "7d" },
				    { "username": "Permanent", "reason": "Worse", "duration": "permanent", "permanent": true }
				  ]
				}
				""";

		ScConfig.Data config = ScConfig.merge(null, null, null, null, bans);

		assertTrue(config.globalDeactivated());
		assertEquals(2, config.bans().size());

		ScConfig.BanEntry ban = config.banFor("cheater");
		assertNotNull(ban);
		assertEquals("Cheating", ban.reason());
		assertEquals("7d", ban.duration());
		assertFalse(ban.permanent());

		assertTrue(config.banFor("Permanent").permanent());
		assertEquals(null, config.banFor("Nobody"));
	}

	@Test
	void disabledFunctionsAreRead() {
		ScConfig.Data config = ScConfig.merge(null, null, null, """
				{ "functions": [ "KillAura", "Reach" ] }
				""", null);

		assertEquals(List.of("KillAura", "Reach"), config.disabledNoriskFunctions());
	}

	/**
	 * The switch decides whether the server switches off the NoRisk modules at all. It is the
	 * only place where the modules are switched off.
	 */
	@Test
	void theNoRiskModulesCanBeSwitchedOff() {
		ScConfig.Data on = ScConfig.merge("{ \"features\": { \"noriskFunctions\": true } }",
				null, null, null, null);
		ScConfig.Data off = ScConfig.merge("{ \"features\": { \"noriskFunctions\": false } }",
				null, null, null, null);

		assertTrue(on.noriskFunctionsEnabled());
		assertFalse(off.noriskFunctionsEnabled());
		assertTrue(ScConfig.merge(null, null, null, null, null).noriskFunctionsEnabled());
	}

	@Test
	void forcedConfigFilesAreRead() {
		String main = """
				{
				  "forcedConfigFiles": [
				    { "path": "forced-configs/config/norisk/settings.json",
				      "target": "config/norisk/settings.json",
				      "sha256": "abc" },
				    { "file": "forced-configs/options.txt" }
				  ]
				}
				""";

		ScConfig.Data config = ScConfig.merge(main, null, null, null, null);

		assertEquals(2, config.forcedConfigFiles().size());
		assertEquals("forced-configs/config/norisk/settings.json", config.forcedConfigFiles().get(0).path());
		assertEquals("config/norisk/settings.json", config.forcedConfigFiles().get(0).target());
		assertEquals("abc", config.forcedConfigFiles().get(0).sha256());
		assertEquals("forced-configs/options.txt", config.forcedConfigFiles().get(1).path());
		assertEquals("forced-configs/options.txt", config.forcedConfigFiles().get(1).target());
	}

	@Test
	void invalidJsonIsIgnored() {
		ScConfig.Data config = ScConfig.merge("{ kein json", "[", null, null, null);

		assertEquals("", config.serverAddress());
		assertTrue(config.allowedMods().isEmpty());
	}

	@Test
	void namesAreNormalised() {
		assertEquals("killaura", ScConfig.normalize("Kill Aura"));
		assertEquals("killaura", ScConfig.normalize("kill_aura"));
		assertEquals("killaura", ScConfig.normalize("kill-aura"));
		assertEquals("killaura", ScConfig.normalize("KILL AURA"));
		assertEquals("", ScConfig.normalize(null));
	}

	@Test
	void allowedFilesAreRestoredByDefault() {
		assertTrue(ScConfig.merge(null, null, null, null, null).restoreMissingFiles());
		assertTrue(ScConfig.DEFAULTS.restoreMissingFiles());

		ScConfig.Data disabled = ScConfig.merge(null, "{ \"restoreMissingFiles\": false }", null, null, null);

		assertFalse(disabled.restoreMissingFiles());
	}

	/**
	 * The target of an entry comes from the mod pack.
	 *
	 * <p>It must be a plain file name - a path with a {@code ..} in it or an absolute path
	 * would write the file outside of the mods folder, on every computer of every
	 * player.</p>
	 */
	@Test
	void aTargetOutsideOfTheFolderIsNotUsed() {
		assertEquals("", targetNameOf("../outside.jar"));
		assertEquals("", targetNameOf("config/outside.jar"));
		assertEquals("", targetNameOf("/etc/passwd"));
		assertEquals("", targetNameOf(".."));
	}

	@Test
	void aPlainTargetIsUsed() {
		assertEquals("sodium-0.6.0.jar", targetNameOf("sodium-0.6.0.jar"));
	}

	/** The target name of an entry of the allow list. */
	private static String targetNameOf(String target) {
		String allowlist = """
				{
				  "mods": [
				    { "id": "sodium", "name": "Sodium", "target": "%s" }
				  ]
				}
				""".formatted(target);

		ScConfig.Data config = ScConfig.merge(null, allowlist, null, null, null);

		return config.allowedMods().get(0).targetName();
	}

	/**
	 * The mod pack decides how often the client checks the installed files.
	 *
	 * <p>A shorter interval must have an effect - otherwise the setting of the
	 * administrator would be ignored and a mod that is installed while the game is
	 * running would stay unnoticed for a long time.</p>
	 */
	@Test
	void theIntervalOfTheModPackIsUsed() {
		assertEquals(20 * 30, configWithInterval(30).checkIntervalTicks());
		assertEquals(20 * 60, configWithInterval(60).checkIntervalTicks());
		assertEquals(20 * 300, configWithInterval(300).checkIntervalTicks());
	}

	/** A longer interval than the own one does not make sense. */
	@Test
	void aLongerIntervalIsShortened() {
		assertEquals(ScConfig.MAX_CHECK_INTERVAL_TICKS, configWithInterval(3600).checkIntervalTicks());
	}

	/** The configuration of a mod pack with a given interval. */
	private static ScConfig.Data configWithInterval(int seconds) {
		return ScConfig.merge("{\"features\":{\"checkIntervalSeconds\":" + seconds + "}}",
				null, null, null, null);
	}

	/** A name with a space at the end must still work. */
	@Test
	void theNamesAreTrimmed() {
		ScConfig.Data config = ScConfig.merge(null, null, "[\"Sample_Craft  \"]", null, null);

		assertEquals(List.of("Sample_Craft"), config.allowedUsernames());
		assertTrue(config.isAllowedUsername("Sample_Craft"));
	}

	@Test
	void theDeactivationCanBeSetInTheDeactivationObject() {
		ScConfig.Data nested = ScConfig.merge("{ \"deactivation\": { \"deactivated\": true } }",
				null, null, null, null);

		assertTrue(nested.deactivated());
		assertTrue(nested.globalDeactivated());

		ScConfig.Data flat = ScConfig.merge("{ \"deactivated\": true }", null, null, null, null);

		assertTrue(flat.deactivated());
		assertTrue(flat.globalDeactivated());
	}

	/**
	 * The allow list says who is in charge of a file.
	 *
	 * <p>The official NoRisk launcher keeps the mods of the official packs in its own mod
	 * cache and puts the mods of a mod pack into the mods folder of the instance. Such a
	 * file must not be installed by the client a second time - the game refuses to start
	 * with two copies of the same mod.</p>
	 */
	@Test
	void theOwnerIsReadFromTheAllowList() {
		ScConfig.Data config = ScConfig.merge(null, """
				{
				  "mods": [
				    { "id": "sodium", "name": "Sodium", "owner": "launcher" },
				    { "id": "waypoints", "name": "Waypoints" }
				  ]
				}
				""", null, null, null);

		ScConfig.AllowedEntry launcher = config.allowedMods().get(0);
		ScConfig.AllowedEntry modpack = config.allowedMods().get(1);

		assertTrue(launcher.isLauncherOwned());
		assertFalse(modpack.isLauncherOwned());

		// Ohne einen Besitzer gehoert die Datei dem ModPack - das ist die Regel,
		// die vor den Besitzern galt.
		assertEquals(ScConfig.OWNER_MODPACK, modpack.owner());
	}

	/**
	 * A file that the launcher owns is never installed by the client.
	 *
	 * <p>Der Hash allein macht die Datei nicht installierbar: der Besitzer entscheidet
	 * darueber, wer die Datei in das Spiel legt.</p>
	 */
	@Test
	void aLauncherOwnedFileIsNeverInstalled() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", "files/mods/sodium.jar", "sodium.jar", null, ScConfig.OWNER_LAUNCHER);

		assertTrue(launcher.hasHash());
		assertFalse(launcher.isDownloadable(), "The client must not install a file of the launcher");

		ScConfig.AllowedEntry modpack = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", "files/mods/sodium.jar", "sodium.jar", null, ScConfig.OWNER_MODPACK);

		assertTrue(modpack.isDownloadable());
	}

	/**
	 * The allow list is only read when it is really there.
	 *
	 * <p>Eine leere Liste heisst bei den Shadern und den Resource Packs "nichts ist
	 * erlaubt". Das darf nur gelten, wenn die Allowlist auch gelesen wurde - sonst
	 * wuerde ein Repository, das gerade nicht erreichbar ist, alle Dateien des
	 * Spielers loeschen.</p>
	 */
	@Test
	void theAllowListIsOnlyReadWhenItIsThere() {
		assertFalse(ScConfig.merge(null, null, null, null, null).allowlistLoaded(),
				"Ohne Allowlist ist nichts gelesen");

		assertFalse(ScConfig.merge(null, "   ", null, null, null).allowlistLoaded(),
				"Leere Allowlist ist nichts gelesen");

		assertFalse(ScConfig.merge(null, "[", null, null, null).allowlistLoaded(),
				"Eine kaputte Allowlist ist nichts gelesen");

		assertTrue(ScConfig.merge(null, "{}", null, null, null).allowlistLoaded(),
				"Eine leere, aber gelesene Allowlist ist gelesen");

		assertTrue(ScConfig.merge(null, "{ \"mods\": [] }", null, null, null).allowlistLoaded());
	}
}
