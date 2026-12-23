package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the rules that decide whether an installed file belongs to the mod pack.
 *
 * <p>These rules decide what happens to a file on the computer of a player. A rule that is
 * wrong lets a hack client through, or removes a mod that the server wants. Every rule is
 * therefore checked on its own.</p>
 */
class ArtefactRulesTest {
	@Test
	void aFileExtensionIsRemoved() {
		assertEquals("sodium", ArtefactRules.stripFileName("sodium.jar"));
		assertEquals("sodium-0.6.0", ArtefactRules.stripFileName("sodium-0.6.0.jar"));
	}

	@Test
	void aNameWithoutAnExtensionStaysAsItIs() {
		assertEquals("sodium", ArtefactRules.stripFileName("sodium"));
	}

	@Test
	void aLeadingDotIsNoExtension() {
		// ".jar" is a hidden file without a name - there is nothing to strip.
		assertEquals(".jar", ArtefactRules.stripFileName(".jar"));
	}

	@Test
	void nothingIsNoName() {
		assertEquals("", ArtefactRules.stripFileName(null));
	}

	@Test
	void aVersionSuffixIsRemoved() {
		assertEquals("sodium", ArtefactRules.stripVersion("sodium-0.6.0"));
		assertEquals("sodium", ArtefactRules.stripVersion("sodium-1"));
		assertEquals("sodium", ArtefactRules.stripVersion("sodium-1.2.3"));
		assertEquals("sodium", ArtefactRules.stripVersion("sodium-1_2_3"));
		assertEquals("sodium", ArtefactRules.stripVersion("sodium-1.2.3+"));
	}

	@Test
	void aVersionWithLettersIsNoVersion() {
		// "1.2.3+build" contains letters - that is no version the client can read.
		assertEquals("sodium-1.2.3+build", ArtefactRules.stripVersion("sodium-1.2.3+build"));
	}

	@Test
	void aNameThatIsNoVersionStaysAsItIs() {
		// "beta" does not start with a digit - that is no version.
		assertEquals("sodium-beta", ArtefactRules.stripVersion("sodium-beta"));
		// A trailing dash is no version either.
		assertEquals("sodium-", ArtefactRules.stripVersion("sodium-"));
		// A dash at the beginning is no version.
		assertEquals("-sodium", ArtefactRules.stripVersion("-sodium"));
	}

	@Test
	void aVersionWithLettersStaysAsItIs() {
		// "0.6.0-beta" contains letters - that is not a version the client can read.
		assertEquals("sodium-0.6.0-beta", ArtefactRules.stripVersion("sodium-0.6.0-beta"));
	}

	@Test
	void anEntryIsFoundByItsName() {
		ScConfig.AllowedEntry entry = entry("sodium");

		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "sodium", "Sodium", ""));
	}

	@Test
	void anEntryIsFoundByItsId() {
		ScConfig.AllowedEntry entry = entry("sodium");

		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "sodium", "Ein Anderer Name", ""));
	}

	@Test
	void theNameIsComparedWithoutCase() {
		ScConfig.AllowedEntry entry = entry("sodium");

		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "sodium", "SODIUM", ""));
		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "SODIUM", "sodium", ""));
	}

	@Test
	void anEntryIsFoundByTheNameOfTheFile() {
		// The display name of a mod does not always match the name of its file.
		ScConfig.AllowedEntry entry = entry("Simple Voice Chat");

		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "voicechat",
				"Simple Voice Chat", "simple-voice-chat-OLnMVWXy.jar"));
	}

	@Test
	void anEntryIsFoundByTheFileWithoutItsVersion() {
		ScConfig.AllowedEntry entry = entry("sodium");

		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "sodium", "Sodium",
				"sodium-0.6.0.jar"));
	}

	@Test
	void anUnknownFileHasNoEntry() {
		ScConfig.AllowedEntry entry = entry("sodium");

		assertNull(ArtefactRules.findEntry(List.of(entry), "doomsday", "Doomsday Client",
				"doomsday-client.jar"));
	}

	/**
	 * The official pack delivers a different build of every mod for every Minecraft
	 * version, and the file name of the Modrinth mods carries the id of the build
	 * ("sodium-WpLMZKBh.jar" for 26.3 and "sodium-Q5eO2uNw.jar" for 26.4). The suffix does
	 * not start with a digit, so it is not a version that could be cut off. The entry must
	 * still be found, because the allow list names the mod and not its build.
	 */
	@Test
	void anEntryIsFoundForTheBuildOfAnotherMinecraftVersion() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, null, null, "sodium-WpLMZKBh.jar",
				"https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar",
				"launcher");

		// The build of 26.3 - the file name is the one of the allow list.
		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "sodium", "Sodium",
				"sodium-WpLMZKBh.jar"));

		// The build of 26.4 - a different file name, the same mod.
		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "sodium", "Sodium",
				"sodium-Q5eO2uNw.jar"));

		// The build of 26.4 of a mod with a longer name.
		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "sodium", "Sodium",
				"sodium-Q5eO2uNw.jar.disabled"));
	}

	/**
	 * The four mods that the official pack only delivers for 26.3 are named in the allow
	 * list as well. They must be found when a player uses another version - the allow list
	 * may name more mods than the pack delivers, never fewer.
	 */
	@Test
	void anEntryIsFoundEvenIfThePackDoesNotDeliverItForThisVersion() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Wavey Capes", "waveycapes", null,
				null, null, null, "waveycapes-HzJI5xeL.jar", null, "launcher");

		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "waveycapes", "Wavey Capes",
				"waveycapes-HzJI5xeL.jar"));
	}

	/**
	 * The official pack names a mod by the slug of its project ("wavey-capes"), while the
	 * mod itself announces another id in its fabric.mod.json. The difference between a dash,
	 * an underscore and a space is not a difference - otherwise a mod of the official pack
	 * would look like an unknown mod and the player would be reported for it.
	 */
	@Test
	void anEntryIsFoundWhenOnlyTheSeparatorsDiffer() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("WaveyCapes", "waveycapes", null,
				null, null, null, "wavey-capes-HzJI5xeL.jar", null, "launcher");

		// The mod announces an id with a dash.
		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "wavey-capes", "Wavey Capes",
				"wavey-capes-HzJI5xeL.jar"));

		// The mod announces an id with an underscore.
		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "wavey_capes", "Wavey Capes",
				"wavey_capes-HzJI5xeL.jar"));

		// The mod announces an id with a space.
		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "wavey capes", "Wavey Capes",
				"wavey capes.jar"));
	}

	/**
	 * The same rule for a mod whose id in the allow list is the slug of the project and
	 * whose name in the jar is written with a space.
	 */
	@Test
	void anEntryIsFoundWhenTheNameOfTheModCarriesASpace() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Cloth Config API", "cloth-config",
				null, null, null, null, "cloth-config-fg2uyxOW.jar", null, "launcher");

		assertEquals(entry, ArtefactRules.findEntry(List.of(entry), "clothconfig", "Cloth Config API",
				"cloth-config-fg2uyxOW.jar"));
	}

	@Test
	void anEmptyAllowListHasNoEntry() {
		assertNull(ArtefactRules.findEntry(List.of(), "sodium", "Sodium", "sodium.jar"));
		assertNull(ArtefactRules.findEntry(null, "sodium", "Sodium", "sodium.jar"));
	}

	@Test
	void aBlockedNameIsBlocked() {
		assertTrue(ArtefactRules.isBlocked(List.of("doomsday"), "doomsday", "Doomsday Client"));
	}

	@Test
	void aBlockedNameIsBlockedEvenWithADifferentCase() {
		assertTrue(ArtefactRules.isBlocked(List.of("Doomsday"), "DOOMSDAY", "Doomsday Client"));
	}

	@Test
	void aBlockedNameIsFoundInTheMiddle() {
		assertTrue(ArtefactRules.isBlocked(List.of("doomsday"), "my-doomsday-client",
				"Irgendein Client"));
	}

	@Test
	void aBlockedNameWithoutSpaceAlsoBlocksTheNameWithSpace() {
		// "Kill Aura" has to block a mod that is called "KillAura" as well.
		assertTrue(ArtefactRules.isBlocked(List.of("kill aura"), "killaura", "KillAura"));
	}

	@Test
	void anAllowedNameIsNotBlocked() {
		assertFalse(ArtefactRules.isBlocked(List.of("doomsday"), "sodium", "Sodium"));
	}

	@Test
	void anEmptyBlockListBlocksNothing() {
		assertFalse(ArtefactRules.isBlocked(List.of(), "doomsday", "Doomsday Client"));
		assertFalse(ArtefactRules.isBlocked(List.of(""), "doomsday", "Doomsday Client"));
		assertFalse(ArtefactRules.isBlocked(List.of("   "), "doomsday", "Doomsday Client"));
		assertFalse(ArtefactRules.isBlocked(null, "doomsday", "Doomsday Client"));
	}

	@Test
	void theModItselfIsAlwaysAllowed() {
		assertTrue(ArtefactRules.isAlwaysAllowed("secureclientadditions"));
		assertTrue(ArtefactRules.isAlwaysAllowed("SecureClientAdditions"));
	}

	@Test
	void theModsOfFabricAreAlwaysAllowed() {
		// The mods of Fabric belong to the loader. A player who has an older one must not
		// lose it - the mod pack names them as well, but not every player has the same set.
		assertTrue(ArtefactRules.isAlwaysAllowed("fabric-api"));
		assertTrue(ArtefactRules.isAlwaysAllowed("fabricloader"));
		assertTrue(ArtefactRules.isAlwaysAllowed("fabric-language-kotlin"));
	}

	@Test
	void aModThatOnlyLooksLikeFabricIsNotAlwaysAllowed() {
		// "fabric" alone is not one of the mods of the loader - a mod with that id belongs
		// to the player and is checked like every other mod.
		assertFalse(ArtefactRules.isAlwaysAllowed("fabric"));
		assertFalse(ArtefactRules.isAlwaysAllowed("fabricated-client"));
		assertFalse(ArtefactRules.isAlwaysAllowed("my-fabric-mod"));
	}

	@Test
	void aNormalModIsNotAlwaysAllowed() {
		assertFalse(ArtefactRules.isAlwaysAllowed("sodium"));
		assertFalse(ArtefactRules.isAlwaysAllowed("doomsday"));
		assertFalse(ArtefactRules.isAlwaysAllowed(""));
		assertFalse(ArtefactRules.isAlwaysAllowed(null));
	}

	@Test
	void theGameAndTheLoaderBelongToTheInstallation() {
		// These files must never be removed - they would destroy the installation.
		assertTrue(ArtefactRules.isOwnedByTheInstallation("minecraft"));
		assertTrue(ArtefactRules.isOwnedByTheInstallation("mixinextras"));
		assertTrue(ArtefactRules.isOwnedByTheInstallation("java"));
	}

	@Test
	void aNormalModDoesNotBelongToTheInstallation() {
		assertFalse(ArtefactRules.isOwnedByTheInstallation("sodium"));
		assertFalse(ArtefactRules.isOwnedByTheInstallation("doomsday"));
		assertFalse(ArtefactRules.isOwnedByTheInstallation(null));
	}

	@Test
	void theFirstEntryThatFitsWins() {
		ScConfig.AllowedEntry first = entry("sodium");
		ScConfig.AllowedEntry second = entry("sodium");

		assertEquals(first, ArtefactRules.findEntry(List.of(first, second), "sodium", "Sodium", ""));
	}

	/** The decision of the check for one installed file. */
	@Test
	void aFileOnTheAllowListIsAllowed() {
		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), entry("sodium"),
				"sodium", "Sodium", "0.6.0", "abc", ""));
	}

	@Test
	void aBlockedNameIsAViolation() {
		assertEquals(ArtefactRules.Verdict.BLOCKED, ArtefactRules.check(List.of("wurst"), entry("wurst"),
				"wurst", "Wurst Client", "1.0.0", "abc", ""));
	}

	/** A file on the block list is a violation even when the allow list names it. */
	@Test
	void aBlockedNameIsAViolationEvenWithAnEntry() {
		assertEquals(ArtefactRules.Verdict.BLOCKED, ArtefactRules.check(List.of("wurst"), entry("wurst"),
				"wurst", "Wurst Client", "1.0.0", "abc", ""));
	}

	@Test
	void aFileThatIsNotNamedIsAViolation() {
		assertEquals(ArtefactRules.Verdict.NOT_ALLOWED, ArtefactRules.check(List.of(), null,
				"unknown", "Unknown Mod", "1.0.0", "abc", ""));
	}

	@Test
	void aWrongHashIsAViolation() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null);

		assertEquals(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactRules.check(List.of(), entry,
				"sodium", "Sodium", "0.6.0", "def", ""));
	}

	@Test
	void aWrongVersionIsAViolation() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null);

		assertEquals(ArtefactRules.Verdict.VERSION_MISMATCH, ArtefactRules.check(List.of(), entry,
				"sodium", "Sodium", "0.5.0", "abc", ""));
	}

	/** The hash is compared before the version - the content is the bigger problem. */
	@Test
	void theHashIsComparedBeforeTheVersion() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null);

		assertEquals(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactRules.check(List.of(), entry,
				"sodium", "Sodium", "0.5.0", "def", ""));
	}

	/** An entry without a hash accepts every file. */
	@Test
	void anEntryWithoutAHashAcceptsEveryFile() {
		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), entry("sodium"),
				"sodium", "Sodium", "0.6.0", "irgendwas", ""));
	}

	/** An entry without a version accepts every version. */
	@Test
	void anEntryWithoutAVersionAcceptsEveryVersion() {
		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), entry("sodium"),
				"sodium", "Sodium", "9.9.9", "abc", ""));
	}

	/**
	 * A file that the launcher owns is still checked.
	 *
	 * <p>Der Besitzer entscheidet darueber, wer die Datei installiert - nicht darueber,
	 * ob sie geprueft wird. Eine ausgetauschte Datei eines Spielers muss auffallen,
	 * auch wenn der Launcher sie verwaltet.</p>
	 */
	@Test
	void aLauncherOwnedFileIsStillChecked() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null, ScConfig.OWNER_LAUNCHER);

		assertEquals(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactRules.check(List.of(), launcher,
				"sodium", "Sodium", "0.6.0", "def", ""));

		assertEquals(ArtefactRules.Verdict.VERSION_MISMATCH, ArtefactRules.check(List.of(), launcher,
				"sodium", "Sodium", "0.5.0", "abc", ""));

		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), launcher,
				"sodium", "Sodium", "0.6.0", "abc", ""));
	}

	/**
	 * The list of the mods keeps the rule that an empty list checks nothing.
	 *
	 * <p>Waere die Liste der Mods eine Positivliste, wuerde eine leere Allowlist alle
	 * Mods des Spielers loeschen - auch die des ModPacks. Das Spiel waere dann nicht
	 * mehr spielbar.</p>
	 */
	@Test
	void anEmptyModListChecksNothing() {
		assertFalse(ArtefactRules.checksMods(ScConfig.DEFAULTS));
	}

	/**
	 * The list of the shaders and of the resource packs is a positive list.
	 *
	 * <p>Ist die Allowlist gelesen, wird auch eine leere Liste geprueft: der
	 * Administrator erlaubt dann keinen Shader. Ist die Allowlist nicht erreichbar,
	 * wird nichts geprueft.</p>
	 */
	@Test
	void anEmptyShaderListChecksEverythingWhenTheAllowListWasRead() {
		ScConfig.Data read = ScConfig.merge(null, "{ \"shaders\": [] }", null, null, null);

		assertTrue(read.allowlistLoaded());
		assertTrue(ArtefactRules.checksShaders(read),
				"Eine gelesene Allowlist mit leerer Shader-Liste heisst 'kein Shader erlaubt'");
		assertTrue(ArtefactRules.checksResourcePacks(read));

		ScConfig.Data notRead = ScConfig.merge(null, null, null, null, null);

		assertFalse(notRead.allowlistLoaded());
		assertFalse(ArtefactRules.checksShaders(notRead),
				"Ohne Allowlist wird kein Shader geprueft");
		assertFalse(ArtefactRules.checksResourcePacks(notRead));
	}

	/**
	 * A file in the mods folder belongs to the player - also when it calls itself
	 * "minecraft".
	 *
	 * <p>Der offizielle NoRisk-Launcher gibt dem Loader einen eigenen Ordner, legt die
	 * Mods eines ModPacks aber in den Mods-Ordner des Spiels. Beide Ordner muessen
	 * gelten, sonst wuerde eine so benannte Mod der Installation zugerechnet und nicht
	 * geprueft.</p>
	 */
	@Test
	void aFileInAModsFolderBelongsToThePlayer() throws IOException {
		Path game = Files.createTempDirectory("secure-client");
		Path loader = game.resolve("mods").resolve("nrc-26.3-fabric");
		Files.createDirectories(loader);

		Path inGameFolder = game.resolve("mods").resolve("minecraft.jar");
		Files.write(inGameFolder, "cheat".getBytes(StandardCharsets.UTF_8));

		Path inLoaderFolder = loader.resolve("java.jar");
		Files.write(inLoaderFolder, "cheat".getBytes(StandardCharsets.UTF_8));

		Path inTheLauncher = game.resolve("mod_cache").resolve("mixinextras.jar");
		Files.createDirectories(inTheLauncher.getParent());
		Files.write(inTheLauncher, "game".getBytes(StandardCharsets.UTF_8));

		assertTrue(ArtefactRules.isPlayerModFile(inGameFolder, loader, game.resolve("mods")),
				"Eine Datei im Mods-Ordner des Spiels gehoert dem Spieler");
		assertTrue(ArtefactRules.isPlayerModFile(inLoaderFolder, loader, game.resolve("mods")),
				"Eine Datei im Ordner des Loaders gehoert dem Spieler");
		assertFalse(ArtefactRules.isPlayerModFile(inTheLauncher, loader, game.resolve("mods")),
				"Eine Datei im Mod-Cache des Launchers gehoert nicht dem Spieler");
		assertFalse(ArtefactRules.isPlayerModFile(null, loader, game.resolve("mods")));
	}

	/**
	 * A mod that the player installed with the mod downloader of the launcher belongs to
	 * the player - even though it lies in the mod cache of the launcher.
	 *
	 * <p>The official launcher keeps the mods of the official pack in its mod cache - and
	 * it keeps the mods that the player installs with the built-in mod downloader in the
	 * very same cache. The allow list tells the two apart: a mod that it does not name is
	 * a mod of the player. That is the only way a cheat client that was installed over the
	 * launcher can be found at all - it would otherwise look like a mod of the official
	 * pack and would never be reported.</p>
	 */
	@Test
	void aModOfTheCacheOfTheLauncherThatIsNotNamedBelongsToThePlayer() {
		// Der Pfad liegt im Mod-Cache des Launchers: der Besitzer nach dem Pfad
		// ist der Launcher.
		ArtefactOwner pathOwner = ArtefactOwner.LAUNCHER;

		// Die Allowlist nennt die Mod nicht: sie ist eine Mod des Spielers.
		ArtefactOwner owner = ArtefactRules.ownerOf(null, pathOwner, false, "");

		assertEquals(ArtefactOwner.PLAYER, owner,
				"eine Mod des Launchers, die die Allowlist nicht nennt, gehoert dem Spieler");

		// Und deshalb wird sie gemeldet - der Server haelt den Spieler fest.
		assertEquals(ArtefactAction.REPORT, ArtefactRules.actionFor(null,
				ArtefactRules.Verdict.NOT_ALLOWED, owner, true, ""),
				"die Mod wird gemeldet, damit der Server den Spieler hinauswirft");
	}

	/**
	 * A mod of the official pack stays with the launcher.
	 *
	 * <p>The allow list names it as a mod of the launcher - with the address of the
	 * official pack. It is never checked, never blocked and never reported: the launcher
	 * updates it itself.</p>
	 */
	@Test
	void aModOfTheOfficialPackStaysWithTheLauncher() {
		ScConfig.AllowedEntry official = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"", "", null, "sodium-WpLMZKBh.jar",
				"https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar",
				ScConfig.OWNER_LAUNCHER);

		ArtefactOwner owner = ArtefactRules.ownerOf(official, ArtefactOwner.LAUNCHER, false, "");

		assertEquals(ArtefactOwner.LAUNCHER, owner);
		assertEquals(ArtefactAction.NONE, ArtefactRules.actionFor(official,
				ArtefactRules.Verdict.NOT_ALLOWED, owner, true, ""),
				"eine Mod des offiziellen Packs wird nie angefasst");
	}

	/** An allow list entry that only names a mod. */
	private static ScConfig.AllowedEntry entry(String name) {
		assertNotNull(name);
		return new ScConfig.AllowedEntry(name, null, null, null, null, null, null, null);
	}

	/**
	 * Two names mean the same file when they only differ in the build or in the
	 * version at the end of the name.
	 */
	@Test
	void twoNamesCanMeanTheSameFile() {
		// Der offizielle Pack liefert fuer jede Minecraft-Version eine andere
		// Baustufe - die Baustufe steht am Ende des Dateinamens.
		assertTrue(ArtefactRules.sameFile("sodium-WpLMZKBh.jar", "sodium-Q5eO2uNw.jar"),
				"zwei Baustufen derselben Mod sind dieselbe Datei");
		assertTrue(ArtefactRules.sameFile("sodium-0.6.0.jar", "sodium-0.7.0.jar"),
				"zwei Versionen derselben Mod sind dieselbe Datei");
		assertTrue(ArtefactRules.sameFile("sodium.jar", "sodium.jar.disabled"),
				"eine gesperrte Datei ist dieselbe Datei");
		assertTrue(ArtefactRules.sameFile("wavey-capes-HzJI5xeL.jar", "waveycapes-HzJI5xeL.jar"),
				"ein Bindestrich ist kein Unterschied");
	}

	/**
	 * A new build of the same mod is the same file.
	 *
	 * <p>The mods of the official pack carry their build number in the middle of the
	 * name. A new build has another number in the same place - otherwise the client
	 * would report every file of the launcher after every update, and the server would
	 * throw out every player.</p>
	 */
	@Test
	void aNewBuildOfTheSameModIsTheSameFile() {
		assertTrue(ArtefactRules.sameFile("nrc-client-26.4.6297484-working+fabric.26.3.jar",
				"nrc-client-26.4.6351046-working+fabric.26.3.jar"),
				"ein neuer Build derselben Mod ist dieselbe Datei");
		assertTrue(ArtefactRules.sameFile("nrc-client-26.4.6297484-working+fabric.26.3.jar",
				"nrc-client-26.4.6297484-working+fabric.26.4.jar"),
				"dieselbe Datei fuer eine andere Version des Spiels");
		assertFalse(ArtefactRules.sameFile("nrc-client-26.4.6297484-working+fabric.26.3.jar",
				"sodium-26.4.6297484-working+fabric.26.3.jar"),
				"eine andere Mod mit derselben Nummer ist eine andere Datei");
	}

	/** A file with another name is another file. */
	@Test
	void anotherNameIsAnotherFile() {
		assertFalse(ArtefactRules.sameFile("sodium-WpLMZKBh.jar", "evil.jar"),
				"eine andere Datei ist nicht dieselbe Datei");
		assertFalse(ArtefactRules.sameFile("sodium-WpLMZKBh.jar", "doomsday-client.jar"));

		// Der nackte Name ist eine andere Form als der Name mit einem Build.
		// Sonst wuerde ein Cheat mit dem einfachsten Namen tarnen - und die
		// erlaubte Datei sein.
		assertFalse(ArtefactRules.sameFile("sodium.jar", "sodium-WpLMZKBh.jar"),
				"ein Name ohne Build ist nicht der Name mit einem Build");
		assertFalse(ArtefactRules.sameFile("sodium.jar", "sodium-0.6.0.jar"),
				"ein Name ohne Version ist nicht der Name mit einer Version");
		assertFalse(ArtefactRules.sameFile(null, "sodium.jar"));
		assertFalse(ArtefactRules.sameFile("sodium.jar", null));
		assertFalse(ArtefactRules.sameFile("", "sodium.jar"));
	}

	/**
	 * A word at the end of a name is not a build.
	 *
	 * <p>This is the rule that keeps a file which only calls itself like an allowed mod
	 * from inheriting the protection of the launcher. The protection of the launcher
	 * means that a file is never blocked and never reported - it must belong to the
	 * file that the allow list names, and not to every file with a similar name.</p>
	 */
	@Test
	void aWordAtTheEndOfANameIsNotABuild() {
		assertFalse(ArtefactRules.sameFile("sodium-evil.jar", "sodium-WpLMZKBh.jar"),
				"ein Wort am Ende ist keine Baustufe");
		assertFalse(ArtefactRules.sameFile("sodium-Evil.jar", "sodium-WpLMZKBh.jar"),
				"auch mit einem Grossbuchstaben ist es kein Build");
		assertFalse(ArtefactRules.sameFile("nrc-client.jar", "nrc-AbCdEfGh.jar"),
				"das Wort 'client' in nrc-client ist kein Build");
		assertFalse(ArtefactRules.sameFile("nrc-client.jar", "nrc-standalone.jar"),
				"zwei verschiedene Mods sind zwei Dateien");

		// Die Baustufen des offiziellen Packs werden erkannt.
		assertTrue(ArtefactRules.isBuildPart("WpLMZKBh"));
		assertTrue(ArtefactRules.isBuildPart("kyy7dbrZ"));
		assertTrue(ArtefactRules.isBuildPart("gjM2TO0L"));
		assertFalse(ArtefactRules.isBuildPart("client"));
		assertFalse(ArtefactRules.isBuildPart("evil"));
		assertFalse(ArtefactRules.isBuildPart("WpLMZKBhx"));
		assertFalse(ArtefactRules.isBuildPart("WpLMZ-Bh"));
	}

	/**
	 * An entry that names a file allows exactly that file.
	 *
	 * <p>An entry that names only the mod allows every file of that mod.</p>
	 */
	@Test
	void anEntryThatNamesAFileAllowsThatFile() {
		ScConfig.AllowedEntry pinned = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, "", null, "sodium-WpLMZKBh.jar", null, ScConfig.OWNER_LAUNCHER);

		assertTrue(ArtefactRules.allowsArtefact(pinned, "sodium-WpLMZKBh.jar"),
				"die erlaubte Datei ist erlaubt");
		assertTrue(ArtefactRules.allowsArtefact(pinned, "sodium-Q5eO2uNw.jar"),
				"dieselbe Mod in einer anderen Baustufe ist erlaubt");
		assertFalse(ArtefactRules.allowsArtefact(pinned, "evil.jar"),
				"eine andere Datei, die sich wie die erlaubte Mod nennt, ist nicht erlaubt");

		ScConfig.AllowedEntry onlyMod = entry("sodium");

		assertTrue(ArtefactRules.allowsArtefact(onlyMod, "beliebig.jar"),
				"ein Eintrag ohne Dateinamen erlaubt jede Datei der Mod");
		assertFalse(ArtefactRules.allowsArtefact(null, "beliebig.jar"));
	}

	/**
	 * A file that the entry does not allow is not allowed - even when the entry
	 * names the mod.
	 */
	@Test
	void aFileThatTheEntryDoesNotAllowIsNotAllowed() {
		ScConfig.AllowedEntry pinned = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, "", null, "sodium-WpLMZKBh.jar", null, ScConfig.OWNER_LAUNCHER);

		assertEquals(ArtefactRules.Verdict.NOT_ALLOWED, ArtefactRules.check(List.of(), pinned,
				"sodium", "Sodium", "0.6.0", "", "evil.jar"),
				"eine Datei, die nicht die erlaubte ist, ist nicht erlaubt");

		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), pinned,
				"sodium", "Sodium", "0.6.0", "", "sodium-Q5eO2uNw.jar"),
				"dieselbe Mod in einer anderen Baustufe ist erlaubt");
	}

	/**
	 * The protection of the launcher belongs to the file that the entry names.
	 *
	 * <p>A file that only calls itself like an allowed mod of the launcher must not
	 * inherit that protection - it would never be blocked and never be reported.</p>
	 */
	@Test
	void theProtectionOfTheLauncherBelongsToTheFileItNames() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, "", null, "sodium-WpLMZKBh.jar", null, ScConfig.OWNER_LAUNCHER);

		// Die erlaubte Datei gehoert dem Launcher und wird nie angefasst.
		ArtefactOwner erlaubt = ArtefactRules.ownerOf(launcher, ArtefactOwner.LAUNCHER, false,
				"sodium-WpLMZKBh.jar");

		assertEquals(ArtefactOwner.LAUNCHER, erlaubt);
		assertEquals(ArtefactAction.NONE, ArtefactRules.actionFor(launcher,
				ArtefactRules.Verdict.ALLOWED, erlaubt, true, "sodium-WpLMZKBh.jar"));

		// Eine andere Datei, die sich so nennt, gehoert dem Spieler.
		ArtefactOwner fremd = ArtefactRules.ownerOf(launcher, ArtefactOwner.PLAYER, false,
				"evil.jar");

		assertEquals(ArtefactOwner.PLAYER, fremd,
				"eine Datei, die nicht die erlaubte ist, gehoert dem Spieler");
		assertEquals(ArtefactAction.BLOCK, ArtefactRules.actionFor(launcher,
				ArtefactRules.Verdict.NOT_ALLOWED, fremd, false, "evil.jar"),
				"eine fremde Datei wird gesperrt und nicht geschuetzt");
	}
}
