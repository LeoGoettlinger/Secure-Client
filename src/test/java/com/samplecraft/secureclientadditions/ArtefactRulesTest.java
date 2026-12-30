package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the rules that decide whether an installed file belongs to the mod pack.
 *
 * <p>These rules decide whether a file on the computer of a player belongs to the mod
 * pack. A rule that is wrong lets a hack client through, or reports a mod that the server
 * wants. Every rule is therefore checked on its own.</p>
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
				"https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar");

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
				null, null, null, "waveycapes-HzJI5xeL.jar", null);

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
				null, null, null, "wavey-capes-HzJI5xeL.jar", null);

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
				null, null, null, null, "cloth-config-fg2uyxOW.jar", null);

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
		assertTrue(ArtefactRules.isPartOfTheInstallation("minecraft"));
		assertTrue(ArtefactRules.isPartOfTheInstallation("mixinextras"));
		assertTrue(ArtefactRules.isPartOfTheInstallation("java"));
	}

	@Test
	void aNormalModDoesNotBelongToTheInstallation() {
		assertFalse(ArtefactRules.isPartOfTheInstallation("sodium"));
		assertFalse(ArtefactRules.isPartOfTheInstallation("doomsday"));
		assertFalse(ArtefactRules.isPartOfTheInstallation(null));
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
	 * Every file is checked the same way - by its entry alone.
	 *
	 * <p>Where a file comes from decides nothing: a swapped file must be reported,
	 * no matter who put it in the mods folder.</p>
	 */
	@Test
	void everyFileIsCheckedTheSameWay() {
		ScConfig.AllowedEntry pinned = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null);

		assertEquals(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactRules.check(List.of(), pinned,
				"sodium", "Sodium", "0.6.0", "def", ""));

		assertEquals(ArtefactRules.Verdict.VERSION_MISMATCH, ArtefactRules.check(List.of(), pinned,
				"sodium", "Sodium", "0.5.0", "abc", ""));

		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), pinned,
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
	 * A file name from Modrinth and the build id of the official pack are the
	 * same file.
	 *
	 * <p>The official pack names its files with the build id of Modrinth
	 * ({@code sodium-WpLMZKBh.jar}); a player who installs the mod himself gets
	 * the file name of Modrinth ({@code modmenu-21.0.3.jar},
	 * {@code sodium-mc26.3-0.9.4-fabric.jar}). Both names say which build they
	 * are - the stem in front of it must be the same. A name without any build
	 * information stays a different file.</p>
	 */
	@Test
	void aModrinthFileNameIsTheBuildOfTheOfficialEntry() {
		assertTrue(ArtefactRules.sameFile("sodium-WpLMZKBh.jar", "sodium-0.9.4.jar"),
				"eine Version statt einer Build-ID ist derselbe Build");
		assertTrue(ArtefactRules.sameFile("sodium-WpLMZKBh.jar",
				"sodium-mc26.3-0.9.4-fabric.jar"),
				"mc-Version und Loader im Namen sind kein Unterschied");
		assertTrue(ArtefactRules.sameFile("modmenu-kyy7dbrZ.jar", "modmenu-21.0.3.jar"),
				"Mod Menu aus dem Mods-Ordner ist die Datei des offiziellen Packs");
		assertTrue(ArtefactRules.sameFile("cloth-config-fg2uyxOW.jar",
				"cloth-config-26.3.172.jar"),
				"Cloth Config aus dem Mods-Ordner ist die Datei des offiziellen Packs");
		assertFalse(ArtefactRules.sameFile("sodium-WpLMZKBh.jar", "sodium-fabric.jar"),
				"ein Loader allein ist keine Build-Angabe");
		assertFalse(ArtefactRules.sameFile("sodium-WpLMZKBh.jar", "sodium-evil-1.0.jar"),
				"ein anderer Stamm ist eine andere Datei");
		assertFalse(ArtefactRules.sameFile("sodium-WpLMZKBh.jar", "sodium.jar"),
				"ohne Build-Angabe bleibt es eine andere Datei");
	}

	/**
	 * A version with a suffix behind a plus sign is a version: the file of Fabric
	 * Language Kotlin carries its Kotlin version in the name
	 * ({@code fabric-language-kotlin-1.14.4+kotlin.2.5.0.jar}), while the entry of
	 * the official pack names the build id of Modrinth. The server reported this
	 * file as not the allowed file in every report.
	 */
	@Test
	void aVersionWithASuffixIsTheBuildOfTheOfficialEntry() {
		assertTrue(ArtefactRules.sameFile("fabric-language-kotlin-SKW1BTL3.jar",
				"fabric-language-kotlin-1.14.4+kotlin.2.5.0.jar"),
				"der Anhang hinter dem Plus gehoert zur Version");
		assertTrue(ArtefactRules.sameFile("fabric-language-kotlin-SKW1BTL3.jar",
				"fabric-language-kotlin-mc26.3-1.14.4+kotlin.2.5.0.jar"),
				"mc-Version und Version mit Anhang zusammen");
		assertFalse(ArtefactRules.sameFile("fabric-language-kotlin-SKW1BTL3.jar",
				"fabric-language-kotlin-1.14.4+kotlin.2.5.0-evil.jar"),
				"ein Wort hinter der Version bleibt eine andere Datei");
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
				null, "", null, "sodium-WpLMZKBh.jar", null);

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
				null, "", null, "sodium-WpLMZKBh.jar", null);

		assertEquals(ArtefactRules.Verdict.NOT_ALLOWED, ArtefactRules.check(List.of(), pinned,
				"sodium", "Sodium", "0.6.0", "", "evil.jar"),
				"eine Datei, die nicht die erlaubte ist, ist nicht erlaubt");

		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), pinned,
				"sodium", "Sodium", "0.6.0", "", "sodium-Q5eO2uNw.jar"),
				"dieselbe Mod in einer anderen Baustufe ist erlaubt");
	}

}
