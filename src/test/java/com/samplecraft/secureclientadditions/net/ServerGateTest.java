package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the gate of the server: the fallback for everything that cannot be fixed on the
 * client.
 */
public class ServerGateTest {
	/**
	 * A configuration with an allow list that names this mod in the given version.
	 *
	 * @param version the version the mod pack wants
	 * @return the configuration
	 */
	private static ScConfig.Data config(String version) {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Secure Client Additions",
				"secureclientadditions", "", "", version, "", "", "", "modpack", false);

		return new ScConfig.Data(
				"localhost", 25565, "Secure Client",
				true, true, true, true, true, true, true,
				15, 300,
				false, "", "permanent", false,
				List.of(entry), List.of(), List.of(), List.of(),
				List.of(), true,
				List.of(), List.of(), List.of(), List.of(),
				true, true, null);
	}

	@Test
	public void einSaubererReportIstErlaubt() {
		ServerGate.Result result = ServerGate.statusOf("checks-ok");

		assertTrue(result.isAllowed(), "ein sauberer Report muss erlaubt sein");
		assertEquals("", result.message());
	}

	@Test
	public void einReportMitVerstoessenIstVomGateErlaubt() {
		// Der neue Status des Clients: die Pruefung hat etwas gefunden. Ob der
		// Spieler bleibt, entscheidet die Pruefung des Reports auf dem Server -
		// nicht das Gate.
		ServerGate.Result result = ServerGate.statusOf("checks-violated");

		assertTrue(result.isAllowed(), "das Gate entscheidet nicht ueber Verstoesse");
	}

	@Test
	public void einAlterReportMitGesperrtenDateienIstErlaubt() {
		// Der alte Status eines Clients, der die Datei noch umbenannt hat. Er
		// wird noch angenommen - ob der Spieler bleibt, entscheidet der Audit.
		ServerGate.Result result = ServerGate.statusOf("checks-blocked");

		assertTrue(result.isAllowed(), "ein alter Report ist kein Grund fuer das Gate");
	}

	@Test
	public void einAlterClientDerDasSpielGestopptHatWirdEntfernt() {
		// Ein aelterer Client hat sein Spiel gestoppt, weil er eine nicht
		// erlaubte Datei gefunden hat. Das Spiel muss erst repariert werden -
		// der Spieler darf nicht weiterspielen.
		ServerGate.Result result = ServerGate.statusOf("checks-failed");

		assertFalse(result.isAllowed(), "der Spieler muss entfernt werden");
		assertEquals(ServerGate.Decision.NOT_ALLOWED, result.decision());
	}

	@Test
	public void einFehlenderReportIstNichtErlaubt() {
		ServerGate.Result result = ServerGate.statusOf("");

		assertFalse(result.isAllowed(), "ohne Report darf der Spieler nicht spielen");
		assertEquals(ServerGate.Decision.NO_REPORT, result.decision());
	}

	@Test
	public void dieRichtigeVersionIstErlaubt() {
		ServerGate.Result result = ServerGate.versionOf(config("1.1.9"), "1.1.9");

		assertTrue(result.isAllowed(), "die richtige Version muss erlaubt sein");
	}

	@Test
	public void eineFalscheVersionIstNichtErlaubt() {
		ServerGate.Result result = ServerGate.versionOf(config("1.1.9"), "1.1.8");

		assertFalse(result.isAllowed(), "die falsche Version muss verboten sein");
		assertEquals(ServerGate.Decision.WRONG_VERSION, result.decision());
	}

	@Test
	public void ohneVersionInDerAllowlistIstAllesErlaubt() {
		ServerGate.Result result = ServerGate.versionOf(config(""), "1.1.8");

		assertTrue(result.isAllowed(), "ohne genannte Version gibt es keine Regel");
	}

	@Test
	public void ohneAllowlistIstAllesErlaubt() {
		// Ohne Allowlist darf niemand herausgeworfen werden - das Repository kann
		// nicht erreichbar sein.
		ScConfig.Data ohne = new ScConfig.Data(
				"localhost", 25565, "Secure Client",
				true, true, true, true, true, true, true,
				15, 300,
				false, "", "permanent", false,
				List.of(), List.of(), List.of(), List.of(),
				List.of(), true,
				List.of(), List.of(), List.of(), List.of(),
				false, true, null);

		ServerGate.Result result = ServerGate.versionOf(ohne, "1.1.8");

		assertTrue(result.isAllowed(), "ohne Allowlist wird niemand herausgeworfen");
	}

	@Test
	public void einFehlenderReportNachDerFristIstNichtErlaubt() {
		// Der Spieler ist vor 60 Sekunden beigetreten, der Server wartet 15 Sekunden.
		ServerGate.Result result = ServerGate.missingReport("no-report", 0, 60_000, 0, 15);

		assertFalse(result.isAllowed(), "nach der Frist muss der Spieler entfernt werden");
		assertEquals(ServerGate.Decision.NO_REPORT, result.decision());
	}

	@Test
	public void einFehlenderReportVorDerFristIstErlaubt() {
		// Der Spieler ist vor einer Sekunde beigetreten: der Server wartet noch.
		ServerGate.Result result = ServerGate.missingReport("no-report", 0, 1_000, 0, 15);

		assertTrue(result.isAllowed(), "vor der Frist wartet der Server");
	}

	@Test
	public void einFehlenderReportWartetSeitDemBeitreten() {
		// Die Frist laeuft seit dem Beitreten, nicht seit dem Epoch: ein Spieler,
		// der gerade beigetreten ist, wird nicht sofort entfernt, auch wenn die
		// Uhr des Servers schon laenger laeuft.
		long now = 1_700_000_000_000L;

		ServerGate.Result result = ServerGate.missingReport("no-report", 0, now, now - 1_000L, 15);

		assertTrue(result.isAllowed(), "der Server wartet noch auf den ersten Report");
	}

	@Test
	public void einAngekommenerReportIstErlaubt() {
		ServerGate.Result result = ServerGate.missingReport("checks-ok", 500, 60_000, 0, 15);

		assertTrue(result.isAllowed(), "ein angekommener Report zaehlt");
	}

	@Test
	public void einAngekommenerReportDerNichtAngenommenWurdeZaehltNicht() {
		// Ein Report, der nicht angenommen wurde - ein Beweis, der nicht passt,
		// eine Wiederholung - ist kein Report. Er darf den Spieler nicht
		// weiterkommen lassen.
		ServerGate.Result result = ServerGate.missingReport("proof-unfit", 500, 60_000, 0, 15);

		assertFalse(result.isAllowed(), "ein Report, der nicht angenommen wurde, zaehlt nicht");
	}
}
