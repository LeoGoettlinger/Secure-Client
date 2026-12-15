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
		return new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER");
	}

	/** A mod of the player that is not on the allow list. */
	private static ModReportPayload.ModInfo hack() {
		return new ModReportPayload.ModInfo("hackclient", "Hack Client", "1.0.0", "ccc", "PLAYER");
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
				List.of(new ModReportPayload.ModInfo("launchermod", "Launcher Mod", "1.0.0", "ddd", "LAUNCHER")),
				ALLOW_LIST, List.of(), true);

		// Der Besitz des Launchers bleibt ohne Folgen fuer den Spieler.
		assertEquals(ServerReportAudit.Verdict.VIOLATION, result.verdict());
		assertFalse(result.findings().get(0).fatal());
		assertEquals(0, audit.violationCount(PLAYER));
	}

	@Test
	void aHashThatDoesNotFitIsRejected() {
		ServerReportAudit audit = new ServerReportAudit();

		ServerReportAudit.Result result = audit.check(PLAYER,
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "zzz", "LAUNCHER")),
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
				List.of(new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "ddd", "LAUNCHER")),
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
				new ModReportPayload.ModInfo("hack", "Hack", "1", "a", "PLAYER")));
		assertTrue(ServerReportAudit.isPlayerFile(
				new ModReportPayload.ModInfo("hack", "Hack", "1", "a", "Spieler")));
		assertFalse(ServerReportAudit.isPlayerFile(
				new ModReportPayload.ModInfo("sodium", "Sodium", "1", "a", "LAUNCHER")));
		assertFalse(ServerReportAudit.isPlayerFile(
				new ModReportPayload.ModInfo("sodium", "Sodium", "1", "a", null)));
	}
}
