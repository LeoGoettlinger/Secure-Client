package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.samplecraft.secureclientadditions.config.ScConfig;

import org.junit.jupiter.api.Test;

/**
 * Tests the audit of the server about the reports of the clients.
 *
 * <p>The audit applies the same rule as the check of the client: every reported mod has to
 * fit the allow list - where its file lies and who put it there does not matter, because the
 * report of a client cannot prove that anyway. What the allow list requires has to be in the
 * report, unless the entry is optional. A report that fits is accepted; one that names
 * something that does not fit is a violation, and the player does not stay on the server.</p>
 */
class ServerReportAuditTest {
	/** The UUID of the player of the test. */
	private static final String PLAYER = "069a79f4-44e9-4726-a5be-fca90e38aaf5";

	/** The allow list of the test. */
	private static final List<ScConfig.AllowedEntry> ALLOW_LIST = List.of(
			new ScConfig.AllowedEntry("Sodium", "sodium", null, "aaa", "", null, "sodium.jar", null),
			new ScConfig.AllowedEntry("Fabric API", "fabric-api", null, "bbb", "", null, "fabric-api.jar", null));

	/** A mod that is on the allow list. */
	private static ModReportPayload.ModInfo sodium() {
		return new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "sodium.jar");
	}

	/** The second mod of the allow list. */
	private static ModReportPayload.ModInfo fabricApi() {
		return new ModReportPayload.ModInfo("fabric-api", "Fabric API", "0.100.0", "bbb",
				"fabric-api.jar");
	}

	/** A mod that is not on the allow list. */
	private static ModReportPayload.ModInfo hack() {
		return new ModReportPayload.ModInfo("hackclient", "Hack Client", "1.0.0", "ccc",
				"hackclient.jar");
	}

	/** The mods that fit the allow list of the test. */
	private static List<ModReportPayload.ModInfo> fitting() {
		return List.of(sodium(), fabricApi());
	}

	@Test
	void aReportThatFitsIsAccepted() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, fitting(), ALLOW_LIST,
				List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty());
	}

	/**
	 * Fabric Language Kotlin in the file name the loader libraries use: a version
	 * with the Kotlin version behind a plus sign, against the build id name of the
	 * official pack. The audit must accept this file - it was reported as not the
	 * allowed file in every report, while the client let the mod pass by its name.
	 */
	@Test
	void fabricLanguageKotlinWithSuffixVersionFitsItsEntry() {
		List<ScConfig.AllowedEntry> allowList = List.of(new ScConfig.AllowedEntry(
				"Fabric Language Kotlin", "fabric-language-kotlin", null, "", "", null,
				"fabric-language-kotlin-SKW1BTL3.jar", null));

		ServerReportAudit audit = new ServerReportAudit();
		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("fabric-language-kotlin",
						"Fabric Language Kotlin", "1.14.4+kotlin.2.5.0", "",
						"fabric-language-kotlin-1.14.4+kotlin.2.5.0.jar")),
				allowList, List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty(), result.findings().toString());
	}

	@Test
	void aModThatIsNotAllowedIsAViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		List<ModReportPayload.ModInfo> mods = new java.util.ArrayList<>(fitting());
		mods.add(hack());

		ServerReportAudit.Result result = audit.check(PLAYER, mods, ALLOW_LIST,
				List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertEquals(1, result.findings().size());
		assertTrue(result.findings().get(0).fatal());
		assertEquals("hackclient", result.findings().get(0).modId());
	}

	@Test
	void aModOnTheBlockListIsAViolationEvenWhenItIsAllowed() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, fitting(), ALLOW_LIST,
				List.of("sodium"), true, true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertEquals(1, result.findings().size());
		assertTrue(result.findings().get(0).fatal());
	}

	/** A required entry that the report does not name is missing - a violation. */
	@Test
	void aMissingRequiredModIsAViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(sodium()), ALLOW_LIST,
				List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertEquals(1, result.findings().size());
		assertEquals("fabric-api", result.findings().get(0).modId());
		assertTrue(result.findings().get(0).reason().contains("fehlt"),
				result.findings().get(0).reason());
		assertTrue(result.findings().get(0).fatal());
	}

	/** An optional entry may be missing from the report. */
	@Test
	void aMissingOptionalModIsNoViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		List<ScConfig.AllowedEntry> allowList = List.of(
				new ScConfig.AllowedEntry("Sodium", "sodium", null, "aaa", "", null, "sodium.jar",
						null, false, true),
				new ScConfig.AllowedEntry("Fabric API", "fabric-api", null, "bbb", "", null,
						"fabric-api.jar", null, false, true));

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(sodium()), allowList,
				List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty());
	}

	/** An empty allow list means that the mods are not checked - on the server as well. */
	@Test
	void anEmptyAllowListChecksNothing() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(hack()), ALLOW_LIST,
				List.of(), true, false);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty());
	}

	@Test
	void aModOfTheInstallationIsNotAFindingAtAll() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("minecraft", "Minecraft", "26.3", "",
								"minecraft.jar"),
						new ModReportPayload.ModInfo("fabricloader", "Fabric Loader", "0.20.1", "",
								"fabric-loader.jar")),
				List.of(), List.of(), true, true);

		// Das Spiel und der Loader stehen nie in der Allowlist - sie sind keine Mod
		// des Spielers.
		assertTrue(result.findings().isEmpty());
		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
	}

	/** The detail of the audit names every violation - for the log and for the player. */
	@Test
	void theDetailNamesEveryViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		List<ModReportPayload.ModInfo> mods = new java.util.ArrayList<>(fitting());
		mods.add(hack());

		ServerReportAudit.Result result = audit.check(PLAYER, mods, ALLOW_LIST,
				List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertTrue(result.detail().contains("Hack Client"), result.detail());
		assertTrue(result.detail().contains("Allowlist"), result.detail());
		assertFalse(result.detail().contains("Sodium"), result.detail());
	}

	/** A hash that does not fit the allow list is a violation - and the report is rejected. */
	@Test
	void aHashThatDoesNotFitIsAViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "zzz",
								"sodium.jar"),
						fabricApi()),
				ALLOW_LIST, List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertEquals(1, audit.rejectedReports(PLAYER));
		assertEquals(1, audit.violationCount(PLAYER));
	}

	@Test
	void withoutAnAllowListNothingIsChecked() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(hack()), ALLOW_LIST,
				List.of(), false, true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty());
		assertEquals("keine Allowlist geladen", result.detail());
	}

	/**
	 * A hash that changes between two reports is noticed - without rejecting the report.
	 *
	 * <p>The allow list of this test names no hash, so both reports fit it. The change
	 * itself is written down: a mod that is exchanged while the game runs is worth a
	 * look, but it is nothing the player did wrong in this report.</p>
	 */
	@Test
	void aHashThatChangesBetweenTwoReportsIsNoticed() {
		ServerReportAudit audit = new ServerReportAudit();

		List<ScConfig.AllowedEntry> allowList = List.of(new ScConfig.AllowedEntry("Sodium",
				"sodium", null, null, "", null, "sodium.jar", null));

		audit.check(PLAYER, List.of(sodium()), allowList, List.of(), true, true);

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "ddd",
						"sodium.jar")),
				allowList, List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertEquals(1, result.findings().size());
		assertFalse(result.findings().get(0).fatal());
		assertEquals(1, audit.changedHashCount(PLAYER));
		assertEquals(0, audit.rejectedReports(PLAYER));
	}

	@Test
	void theNumberOfTheReportsIsCounted() {
		ServerReportAudit audit = new ServerReportAudit();

		audit.check(PLAYER, fitting(), ALLOW_LIST, List.of(), true, true);
		audit.check(PLAYER, fitting(), ALLOW_LIST, List.of(), true, true);

		assertEquals(2, audit.reportCount(PLAYER));
		assertEquals(0, audit.rejectedReports(PLAYER));
	}

	@Test
	void aForgottenPlayerIsNotCountedAnyMore() {
		ServerReportAudit audit = new ServerReportAudit();

		audit.check(PLAYER, fitting(), ALLOW_LIST, List.of(), true, true);
		audit.forget(PLAYER);

		assertEquals(0, audit.reportCount(PLAYER));
	}

	/** Only the id decides whether a mod belongs to the installation. */
	@Test
	void theModsOfTheInstallationAreRecognizedByTheirId() {
		assertTrue(ServerReportAudit.belongsToTheInstallation(
				new ModReportPayload.ModInfo("minecraft", "Minecraft", "26.3", "",
						"minecraft.jar")));
		assertTrue(ServerReportAudit.belongsToTheInstallation(
				new ModReportPayload.ModInfo("fabricloader", "Fabric Loader", "0.20.1", "",
						"fabric-loader.jar")));
		assertFalse(ServerReportAudit.belongsToTheInstallation(
				new ModReportPayload.ModInfo("sodium", "Sodium", "1", "a", "sodium.jar")));
		assertFalse(ServerReportAudit.belongsToTheInstallation(
				new ModReportPayload.ModInfo(null, "Sodium", "1", "a", "sodium.jar")));
		assertFalse(ServerReportAudit.belongsToTheInstallation(null));
	}

	/**
	 * A file that is not the file of the allow list is a violation.
	 *
	 * <p>The allow list names the mod {@code sodium} and the file
	 * {@code sodium.jar}. A file that calls itself {@code sodium} but is called
	 * {@code evil.jar} is a different file - it is not allowed. Without this rule a
	 * cheat client would only have to call itself like an allowed mod.</p>
	 */
	@Test
	void aFileThatIsNotTheFileOfTheAllowListIsAViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa",
						"evil.jar")),
				List.of(ALLOW_LIST.get(0)), List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertEquals(1, result.findings().size());
		assertTrue(result.findings().get(0).fatal());
		assertTrue(result.findings().get(0).reason().contains("erlaubte Datei"),
				result.findings().get(0).reason());
	}

	/**
	 * The same mod in another build is still the file of the allow list.
	 *
	 * <p>The official pack delivers a different build of every mod for every Minecraft
	 * version. The build ends the name of the file. Such a file is the file of the
	 * allow list - and the player is not reported for it.</p>
	 */
	@Test
	void theSameModInAnotherBuildIsAllowed() {
		ServerReportAudit audit = new ServerReportAudit();

		ScConfig.AllowedEntry pinned = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, "", null, "sodium-WpLMZKBh.jar", null);

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "",
						"sodium-Q5eO2uNw.jar")),
				List.of(pinned), List.of(), true, true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty(), "die Datei ist die erlaubte - nur ein anderer Build");
	}
}
