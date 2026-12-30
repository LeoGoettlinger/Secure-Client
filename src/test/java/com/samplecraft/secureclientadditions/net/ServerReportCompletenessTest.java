package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

/**
 * Tests that the server only accepts a report that it can really check.
 *
 * <p>A report that leaves a list out or that speaks an unknown protocol does not say
 * that the player has nothing - it says nothing at all. The server cannot check what it
 * does not know, and a player whose installation cannot be checked may not play.</p>
 */
public class ServerReportCompletenessTest {
	/** A report that is complete and speaks the right protocol. */
	private static JsonObject vollstaendig() {
		JsonObject report = new JsonObject();

		report.addProperty("protocol", ModReportPayload.PROTOCOL_VERSION);
		report.add("mods", new com.google.gson.JsonArray());
		report.add("resourcePacks", new com.google.gson.JsonArray());
		report.add("shaders", new com.google.gson.JsonArray());
		report.add("agents", new com.google.gson.JsonArray());

		return report;
	}

	@Test
	public void einVollstaendigerReportIstErlaubt() {
		ServerGate.Result result = ServerGate.reportOf(vollstaendig());

		assertTrue(result.isAllowed(), "ein vollstaendiger Report muss erlaubt sein");
	}

	@Test
	public void einReportDerNichtsIstIstNichtErlaubt() {
		ServerGate.Result result = ServerGate.reportOf(null);

		assertFalse(result.isAllowed(), "ohne Report ist der Spieler nicht freigegeben");
		assertEquals(ServerGate.Decision.NO_REPORT, result.decision());
	}

	@Test
	public void einUnvollstaendigerReportIstNichtErlaubt() {
		JsonObject report = vollstaendig();
		report.remove("agents");

		ServerGate.Result result = ServerGate.reportOf(report);

		assertFalse(result.isAllowed(), "ein unvollstaendiger Report darf nicht freigeben");
		assertEquals(ServerGate.Decision.INCOMPLETE_REPORT, result.decision());
	}

	@Test
	public void einReportMitAllenListenIstVollstaendig() {
		assertTrue(ClientReport.isComplete(vollstaendig()),
				"der Report mit allen vier Listen muss vollstaendig sein");
	}

	@Test
	public void einReportOhneProtokollIstNichtErlaubt() {
		JsonObject report = vollstaendig();
		report.remove("protocol");

		ServerGate.Result result = ServerGate.reportOf(report);

		assertFalse(result.isAllowed(), "ohne Protokoll darf der Report nicht freigeben");
		assertEquals(ServerGate.Decision.WRONG_PROTOCOL, result.decision());
	}

	@Test
	public void einReportMitFalschemProtokollIstNichtErlaubt() {
		JsonObject report = vollstaendig();
		report.addProperty("protocol", "1");

		ServerGate.Result result = ServerGate.reportOf(report);

		assertFalse(result.isAllowed(), "ein altes Protokoll darf nicht freigeben");
		assertEquals(ServerGate.Decision.WRONG_PROTOCOL, result.decision());
	}

	@Test
	public void eineLeereListeIstVollstaendig() {
		// Eine leere Liste heisst: der Spieler hat nichts. Das ist eine Aussage
		// und keine Luecke.
		JsonObject report = vollstaendig();

		assertTrue(ClientReport.isComplete(report), "eine leere Liste ist vollstaendig");
	}

	@Test
	public void eineListeDieKeineListeIstIstUnvollstaendig() {
		JsonObject report = vollstaendig();
		report.addProperty("shaders", "keine Liste");

		assertFalse(ClientReport.isComplete(report), "ein Text ist keine Liste");
	}

	@Test
	public void nurAngenommeneReportsZaehlenAlsReport() {
		assertTrue(ServerGate.isAccepted("checks-ok"), "checks-ok ist angenommen");
		assertTrue(ServerGate.isAccepted("checks-reported"), "checks-reported ist angenommen");
		assertTrue(ServerGate.isAccepted("checks-blocked"), "checks-blocked ist angenommen");

		assertFalse(ServerGate.isAccepted("proof-unfit"), "ein Beweis, der nicht passt, ist kein Report");
		assertFalse(ServerGate.isAccepted("replay"), "eine Wiederholung ist kein Report");
		assertFalse(ServerGate.isAccepted("rejected"), "ein abgelehnter Report ist kein Report");
		assertFalse(ServerGate.isAccepted("violation"), "ein Verstoss ist kein Report");
		assertFalse(ServerGate.isAccepted(""), "ohne Status gibt es keinen Report");
	}

	@Test
	public void einBeweisDerNichtPasstIstKeinReport() {
		// Ein Spieler, der einmal einen guten Report geschickt hat, darf nicht mit
		// einem kaputten Report weiterkommen.
		ServerGate.Result result = ServerGate.missingReport("proof-unfit", System.currentTimeMillis(),
				System.currentTimeMillis(), System.currentTimeMillis(), 30);

		assertFalse(result.isAllowed(), "ein kaputter Report darf den Zustand nicht behalten");
	}

	@Test
	public void eineWiederholungIstKeinReport() {
		ServerGate.Result result = ServerGate.missingReport("replay", System.currentTimeMillis(),
				System.currentTimeMillis(), System.currentTimeMillis(), 30);

		assertFalse(result.isAllowed(), "eine Wiederholung darf den Zustand nicht behalten");
	}

	@Test
	public void einAngenommenerReportBleibtErlaubt() {
		ServerGate.Result result = ServerGate.missingReport("checks-ok", System.currentTimeMillis(),
				System.currentTimeMillis(), System.currentTimeMillis(), 30);

		assertTrue(result.isAllowed(), "ein angenommener Report darf den Spieler behalten");
	}

	@Test
	public void einUnbekannterStatusIstNichtErlaubt() {
		ServerGate.Result result = ServerGate.statusOf("irgendwas-anderes");

		assertFalse(result.isAllowed(), "ein unbekannter Status darf nicht freigeben");
	}

	@Test
	public void einFrischerReportIstErlaubt() {
		ServerGate.Result result = ServerGate.staleReport("checks-ok",
				System.currentTimeMillis(), System.currentTimeMillis(), 105);

		assertTrue(result.isAllowed(), "ein frischer Report darf den Spieler behalten");
	}

	@Test
	public void einAlterReportIstNichtErlaubt() {
		// Der Client antwortet nicht mehr. Seine Installation kann sich in der
		// Zeit geaendert haben - der alte Report gilt nicht mehr.
		long alt = System.currentTimeMillis() - 600_000L;

		ServerGate.Result result = ServerGate.staleReport("checks-ok", alt,
				System.currentTimeMillis(), 105);

		assertFalse(result.isAllowed(), "ein alter Report darf den Spieler nicht behalten");
		assertEquals(ServerGate.Decision.STALE_REPORT, result.decision());
	}

	@Test
	public void einReportDerNichtAngenommenWurdeIstNichtAlt() {
		// Das ist der Fall von missingReport - hier gibt es nichts zu melden.
		ServerGate.Result result = ServerGate.staleReport("proof-unfit",
				System.currentTimeMillis() - 600_000L, System.currentTimeMillis(), 105);

		assertTrue(result.isAllowed(), "das ist der Fall von missingReport");
	}

	@Test
	public void einVerstossIstEinReport() {
		// Der Server hat einen Report gelesen und gemerkt, dass eine Datei nicht
		// erlaubt ist. Das ist ein Report - der Spieler wird nicht deshalb
		// entfernt, weil der Report zu alt ist. Ob er spielen darf, entscheidet
		// der ModPack (kickOnNotAllowedMod), nicht das Alter des Reports.
		assertTrue(ServerGate.hasReport("violation"), "ein Verstoss ist ein Report");
		assertTrue(ServerGate.hasReport("artefact-violation"), "ein Verstoss ist ein Report");
		assertTrue(ServerGate.hasReport("rejected"), "ein abgelehnter Report ist ein Report");
		assertTrue(ServerGate.hasReport("checks-failed"), "ein Report, der nicht sperren konnte, ist ein Report");

		assertFalse(ServerGate.hasReport("proof-unfit"), "ein Beweis, der nicht passt, ist kein Report");
		assertFalse(ServerGate.hasReport("replay"), "eine Wiederholung ist kein Report");
		assertFalse(ServerGate.hasReport(""), "ohne Status gibt es keinen Report");
	}

	@Test
	public void einVerstossBehaeltDenSpieler() {
		// Der ModPack will bei einem Verstoss nur melden, nicht kicken. Der
		// Spieler muss dann auch bleiben.
		ServerGate.Result result = ServerGate.missingReport("violation",
				System.currentTimeMillis(), System.currentTimeMillis(), System.currentTimeMillis(), 15);

		assertTrue(result.isAllowed(), "ein Verstoss ist kein fehlender Report");
	}

	@Test
	public void einAlterVerstossIstAuchEinVerstoss() {
		ServerGate.Result result = ServerGate.staleReport("violation",
				System.currentTimeMillis() - 600_000L, System.currentTimeMillis(), 105);

		assertFalse(result.isAllowed(), "ein alter Report gilt nicht mehr");
	}

	@Test
	public void derClientMeldetAlleVierListen() {
		ModReportPayload payload = ModReportPayload.report("Spieler", ModReportPayload.Status.OK,
				"1.1.9", "26.3", List.of(), List.of(), "nonce", "beweis");

		JsonObject report = ClientReport.parse(payload.json());

		assertTrue(ClientReport.isComplete(report),
				"der Report des Clients muss alle vier Listen haben");
		assertEquals(ModReportPayload.PROTOCOL_VERSION, ClientReport.protocol(report),
				"der Client muss die Version des Protokolls nennen");
	}
}
