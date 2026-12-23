package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.samplecraft.secureclientadditions.ArtefactOwner;
import com.samplecraft.secureclientadditions.config.ScConfig;

import org.junit.jupiter.api.Test;

/**
 * Tests the audit of the server about the reports of the clients.
 *
 * <p>The audit decides what the server does with a report: it accepts it, it rejects it
 * because a hash does not fit, or it records a violation because the report names a mod
 * of the player that is not allowed.</p>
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
		return new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER",
				"sodium.jar");
	}

	/** A mod of the player that is not on the allow list. */
	private static ModReportPayload.ModInfo hack() {
		return new ModReportPayload.ModInfo("hackclient", "Hack Client", "1.0.0", "ccc", "PLAYER",
				"hackclient.jar");
	}

	@Test
	void aReportThatFitsIsAccepted() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(sodium()), ALLOW_LIST,
				List.of(), true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty());
	}

	@Test
	void aModOfThePlayerThatIsNotAllowedIsAViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(sodium(), hack()), ALLOW_LIST,
				List.of(), true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertEquals(1, result.findings().size());
		assertTrue(result.findings().get(0).fatal());
	}

	@Test
	void aModOnTheBlockListIsAViolationEvenWhenItIsAllowed() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(sodium()), ALLOW_LIST,
				List.of("sodium"), true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertTrue(result.findings().get(0).fatal());
	}

	@Test
	void aModOfTheLauncherThatIsNotAllowedIsOnlyRecorded() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("launchermod", "Launcher Mod", "1.0.0", "ddd", "LAUNCHER",
						"launchermod.jar")),
				ALLOW_LIST, List.of(), true);

		// Der Besitz des Launchers bleibt ohne Folgen fuer den Spieler: die Datei wird
		// aufgezeichnet, aber der Report ist kein Verstoss.
		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertEquals(1, result.findings().size());
		assertFalse(result.findings().get(0).fatal());
		assertEquals(0, audit.violationCount(PLAYER));
	}

	@Test
	void aModOfTheInstallationIsNotAFindingAtAll() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("minecraft", "Minecraft", "26.3", "", "INSTALLATION",
							"minecraft.jar"),
						new ModReportPayload.ModInfo("fabricloader", "Fabric Loader", "0.20.1", "", "INSTALLATION",
							"fabric-loader.jar")),
				ALLOW_LIST, List.of(), true);

		// Das Spiel und der Loader stehen nie in der Allowlist - sie sind keine Mod
		// des Spielers.
		assertTrue(result.findings().isEmpty());
		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
	}

	@Test
	void theTextNamesOnlyTheFaultsOfThePlayerAndCountsTheRest() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(hack(),
						new ModReportPayload.ModInfo("launchermod", "Launcher Mod", "1.0.0", "ddd", "LAUNCHER",
						"launchermod.jar")),
				ALLOW_LIST, List.of(), true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertTrue(result.detail().contains("Hack Client"), result.detail());
		assertFalse(result.detail().contains("Launcher Mod"), result.detail());
		assertTrue(result.detail().contains("1 Datei des Launchers"), result.detail());
	}

	@Test
	void aHashThatDoesNotFitIsRejected() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "zzz", "LAUNCHER", "sodium.jar")),
				ALLOW_LIST, List.of(), true);

		assertEquals(ServerReportAudit.Verdict.REJECTED, result.verdict());
		assertEquals(1, audit.rejectedReports(PLAYER));
	}

	@Test
	void withoutAnAllowListNothingIsChecked() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER, List.of(hack()), ALLOW_LIST,
				List.of(), false);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty());
	}

	@Test
	void aHashThatChangesBetweenTwoReportsIsNoticed() {
		ServerReportAudit audit = new ServerReportAudit();

		audit.check(PLAYER, List.of(sodium()), ALLOW_LIST, List.of(), true);

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "ddd", "LAUNCHER", "sodium.jar")),
				ALLOW_LIST, List.of(), true);

		// Der Report selbst passt nicht mehr zur Allowlist - er wird abgelehnt.
		assertEquals(ServerReportAudit.Verdict.REJECTED, result.verdict());
	}

	@Test
	void theNumberOfTheReportsIsCounted() {
		ServerReportAudit audit = new ServerReportAudit();

		audit.check(PLAYER, List.of(sodium()), ALLOW_LIST, List.of(), true);
		audit.check(PLAYER, List.of(sodium()), ALLOW_LIST, List.of(), true);

		assertEquals(2, audit.reportCount(PLAYER));
		assertEquals(0, audit.rejectedReports(PLAYER));
	}

	@Test
	void aForgottenPlayerIsNotCountedAnyMore() {
		ServerReportAudit audit = new ServerReportAudit();

		audit.check(PLAYER, List.of(sodium()), ALLOW_LIST, List.of(), true);
		audit.forget(PLAYER);

		assertEquals(0, audit.reportCount(PLAYER));
	}

	@Test
	void theFilesOfThePlayerAreRecognized() {
		assertTrue(ServerReportAudit.isPlayerFile(
				new ModReportPayload.ModInfo("hack", "Hack", "1", "a", "PLAYER", "hack.jar")));
		assertTrue(ServerReportAudit.isPlayerFile(
				new ModReportPayload.ModInfo("hack", "Hack", "1", "a", "Spieler", "hack.jar")));
		assertFalse(ServerReportAudit.isPlayerFile(
				new ModReportPayload.ModInfo("sodium", "Sodium", "1", "a", "LAUNCHER", "sodium.jar")));
		assertFalse(ServerReportAudit.isPlayerFile(
				new ModReportPayload.ModInfo("sodium", "Sodium", "1", "a", null, "sodium.jar")));
	}

	/**
	 * A file that is not the file of the allow list is a violation.
	 *
	 * <p>The allow list names the mod {@code sodium} and the file
	 * {@code sodium.jar}. A file that calls itself {@code sodium} but is called
	 * {@code evil.jar} is a different file - it is not allowed, and it belongs to the
	 * player, even when the client says that the launcher owns it. Without this rule a
	 * cheat client would only have to call itself like an allowed mod to get the
	 * protection of the launcher.</p>
	 */
	@Test
	void aFileThatIsNotTheFileOfTheAllowListIsAViolation() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER",
						"evil.jar")),
				ALLOW_LIST, List.of(), true);

		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertEquals(1, result.findings().size());
		assertTrue(result.findings().get(0).fatal(),
				"eine Datei, die nicht die erlaubte ist, gehoert dem Spieler");
	}

	/**
	 * The owner is computed from the allow list, not taken from the client.
	 *
	 * <p>The client is the program of the player - it can be replaced by one that lies.
	 * The entry of the allow list names the launcher as the owner of its file; that
	 * protection belongs to the file the entry names.</p>
	 */
	@Test
	void theOwnerIsComputedFromTheAllowList() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, "", null, "sodium.jar", null, ScConfig.OWNER_LAUNCHER);

		// Die erlaubte Datei gehoert dem Launcher - egal was der Client behauptet.
		assertEquals(ArtefactOwner.LAUNCHER, ServerReportAudit.effectiveOwner(launcher,
				new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "PLAYER",
						"sodium.jar")));

		// Eine andere Datei mit demselben Namen gehoert dem Spieler - die Behauptung
		// des Launchers kann sie nicht schuetzen.
		assertEquals(ArtefactOwner.PLAYER, ServerReportAudit.effectiveOwner(launcher,
				new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER",
						"evil.jar")));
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

		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				null, "", null, "sodium-WpLMZKBh.jar", null, ScConfig.OWNER_LAUNCHER);

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "", "LAUNCHER",
						"sodium-Q5eO2uNw.jar")),
				List.of(launcher), List.of(), true);

		assertEquals(ServerReportAudit.Verdict.ACCEPTED, result.verdict());
		assertTrue(result.findings().isEmpty(), "die Datei ist die erlaubte - nur ein anderer Build");
	}
}
