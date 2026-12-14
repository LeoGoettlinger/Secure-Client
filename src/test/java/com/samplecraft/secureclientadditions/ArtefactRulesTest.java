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
				"sodium", "Sodium", "0.6.0", "abc"));
	}

	@Test
	void aBlockedNameIsAViolation() {
		assertEquals(ArtefactRules.Verdict.BLOCKED, ArtefactRules.check(List.of("wurst"), entry("wurst"),
				"wurst", "Wurst Client", "1.0.0", "abc"));
	}

	/** A file on the block list is a violation even when the allow list names it. */
	@Test
	void aBlockedNameIsAViolationEvenWithAnEntry() {
		assertEquals(ArtefactRules.Verdict.BLOCKED, ArtefactRules.check(List.of("wurst"), entry("wurst"),
				"wurst", "Wurst Client", "1.0.0", "abc"));
	}

	@Test
	void aFileThatIsNotNamedIsAViolation() {
		assertEquals(ArtefactRules.Verdict.NOT_ALLOWED, ArtefactRules.check(List.of(), null,
				"unknown", "Unknown Mod", "1.0.0", "abc"));
	}

	@Test
	void aWrongHashIsAViolation() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null);

		assertEquals(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactRules.check(List.of(), entry,
				"sodium", "Sodium", "0.6.0", "def"));
	}

	@Test
	void aWrongVersionIsAViolation() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null);

		assertEquals(ArtefactRules.Verdict.VERSION_MISMATCH, ArtefactRules.check(List.of(), entry,
				"sodium", "Sodium", "0.5.0", "abc"));
	}

	/** The hash is compared before the version - the content is the bigger problem. */
	@Test
	void theHashIsComparedBeforeTheVersion() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"abc", "0.6.0", null, null, null);

		assertEquals(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactRules.check(List.of(), entry,
				"sodium", "Sodium", "0.5.0", "def"));
	}

	/** An entry without a hash accepts every file. */
	@Test
	void anEntryWithoutAHashAcceptsEveryFile() {
		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), entry("sodium"),
				"sodium", "Sodium", "0.6.0", "irgendwas"));
	}

	/** An entry without a version accepts every version. */
	@Test
	void anEntryWithoutAVersionAcceptsEveryVersion() {
		assertEquals(ArtefactRules.Verdict.ALLOWED, ArtefactRules.check(List.of(), entry("sodium"),
				"sodium", "Sodium", "9.9.9", "abc"));
	}

	/** An allow list entry that only names a mod. */
	private static ScConfig.AllowedEntry entry(String name) {
		assertNotNull(name);
		return new ScConfig.AllowedEntry(name, null, null, null, null, null, null, null);
	}
}
