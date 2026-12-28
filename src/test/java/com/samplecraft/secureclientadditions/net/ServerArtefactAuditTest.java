package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the check of the server for the resource packs, the shaders and the injections.
 */
public class ServerArtefactAuditTest {
	/** A file that the client reported. */
	private static ModReportPayload.ArtefactInfo artefakt(String kind, String name, String hash,
			String file) {
		return new ModReportPayload.ArtefactInfo(kind, name, "", hash, file);
	}

	/** An entry of the allow list. */
	private static ScConfig.AllowedEntry eintrag(String name, String target, String hash,
			String owner) {
		return new ScConfig.AllowedEntry(name, name, "", hash, "", "", target, "", owner, false);
	}

	@Test
	public void einResourcePackDerNichtErlaubtIstIstEinVerstoss() {
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(artefakt("Resource Pack", "evil-pack.zip", "abc", "evil-pack.zip")),
				List.of());

		assertEquals(1, result.violations().size());
		assertEquals("evil-pack.zip", result.violations().get(0).name());
	}

	@Test
	public void einErlaubterResourcePackIstKeinVerstoss() {
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(artefakt("Resource Pack", "gut.zip", "abc", "gut.zip")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertTrue(result.isClean(), "der erlaubte Pack darf kein Verstoss sein");
	}

	@Test
	public void eineLeereListeErlaubtKeinenResourcePack() {
		// Die Resource Packs sind eine Positivliste: leer heisst, nichts ist erlaubt.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(artefakt("Resource Pack", "irgendwas.zip", "abc", "irgendwas.zip")),
				List.of());

		assertEquals(1, result.violations().size());
	}

	@Test
	public void eineLeereListeErlaubtKeineInjection() {
		// Die Injectionen sind das Gegenteil: leer heisst, keine ist erlaubt.
		ServerArtefactAudit.Result result = ServerArtefactAudit.agents(
				List.of(artefakt("Injection", "evil-agent.jar", "abc", "evil-agent.jar")),
				List.of());

		assertEquals(1, result.violations().size());
		assertEquals(ServerArtefactAudit.Kind.AGENT, result.violations().get(0).kind());
	}

	@Test
	public void eineErlaubteInjectionIstKeinVerstoss() {
		ServerArtefactAudit.Result result = ServerArtefactAudit.agents(
				List.of(artefakt("Injection", "gut-agent.jar", "abc", "gut-agent.jar")),
				List.of(eintrag("gut-agent.jar", "gut-agent.jar", "abc", "modpack")));

		assertTrue(result.isClean(), "die erlaubte Injection darf kein Verstoss sein");
	}

	@Test
	public void einAbweichenderHashIstEinVerstoss() {
		ServerArtefactAudit.Result result = ServerArtefactAudit.shaders(
				List.of(artefakt("Shader", "shader.zip", "falscher-hash", "shader.zip")),
				List.of(eintrag("shader.zip", "shader.zip", "richtiger-hash", "modpack")));

		assertEquals(1, result.violations().size());
		assertTrue(result.violations().get(0).reason().contains("SHA-256"),
				"der Grund muss den Hash nennen");
	}

	@Test
	public void eineAllowlistDieDieDateiNichtNenntIstEinVerstoss() {
		// Die Allowlist nennt eine andere Datei - der Pack des Spielers ist nicht
		// die erlaubte Datei. Und der erlaubte Pack selbst fehlt im Report.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(artefakt("Resource Pack", "evil.zip", "abc", "evil.zip")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(2, result.violations().size());
		assertEquals("evil.zip", result.violations().get(0).name());
		assertEquals("gut.zip", result.violations().get(1).name());
		assertTrue(result.violations().get(1).reason().contains("fehlt"),
				result.violations().get(1).reason());
	}

	@Test
	public void einFehlenderErlaubterPackIstEinVerstoss() {
		// Die Allowlist verlangt den Pack - fehlt er im Report, fehlt er im Spiel.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(List.of(),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(1, result.violations().size());
		assertEquals("gut.zip", result.violations().get(0).name());
		assertTrue(result.violations().get(0).reason().contains("fehlt"),
				result.violations().get(0).reason());
	}

	@Test
	public void einFehlenderOptionalerPackIstKeinVerstoss() {
		// Ein optionaler Eintrag darf fehlen.
		ScConfig.AllowedEntry optional = new ScConfig.AllowedEntry("gut.zip", "gut.zip", "",
				"abc", "", "", "gut.zip", "", "modpack", false, true);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(List.of(),
				List.of(optional));

		assertTrue(result.isClean(), "ein optionaler Pack darf fehlen");
	}

	@Test
	public void einReportOhneHashIstEinVerstoss() {
		// Die Allowlist nennt einen SHA-256. Wenn der Report keinen nennt, kann
		// der Server die Datei nicht pruefen - und was er nicht pruefen kann,
		// darf er nicht freigeben.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "", "gut.zip")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(1, result.violations().size(), "ohne Hash darf kein Pack freigegeben werden");
		assertTrue(result.violations().get(0).reason().contains("SHA-256"),
				"der Grund muss den Hash nennen");
	}

	@Test
	public void einReportOhneDateinamenIstEinVerstoss() {
		// Die Allowlist nennt eine Datei. Ohne den Namen des Files im Report kann
		// der Server nicht sagen, ob die Datei die erlaubte ist.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "abc", "")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(1, result.violations().size(), "ohne Dateinamen darf kein Pack freigegeben werden");
	}

	@Test
	public void eineAbweichendeVersionIstEinVerstoss() {
		ScConfig.AllowedEntry mitVersion = new ScConfig.AllowedEntry("gut.zip", "gut.zip", "", "abc",
				"1.2.3", "", "gut.zip", "", "modpack", false);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "1.0.0", "abc", "gut.zip")),
				List.of(mitVersion));

		assertEquals(1, result.violations().size(), "eine andere Version ist ein Verstoss");
		assertTrue(result.violations().get(0).reason().contains("Version"),
				"der Grund muss die Version nennen");
	}

	@Test
	public void eineAllowlistMitVersionOhneVersionImReportIstKeinVerstoss() {
		// Eine Resource Pack ist ein Zip - der Client kann ihre Version nicht
		// lesen. Der SHA-256 ist das, was zaehlt. Ohne Version im Report darf der
		// Spieler nicht gesperrt werden.
		ScConfig.AllowedEntry mitVersion = new ScConfig.AllowedEntry("gut.zip", "gut.zip", "", "abc",
				"1.2.3", "", "gut.zip", "", "modpack", false);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "abc", "gut.zip")),
				List.of(mitVersion));

		assertTrue(result.isClean(), "ohne Version im Report gibt es nichts zu vergleichen");
	}

	@Test
	public void dieRichtigeVersionIstKeinVerstoss() {
		ScConfig.AllowedEntry mitVersion = new ScConfig.AllowedEntry("gut.zip", "gut.zip", "", "abc",
				"1.2.3", "", "gut.zip", "", "modpack", false);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "1.2.3", "abc", "gut.zip")),
				List.of(mitVersion));

		assertTrue(result.isClean(), "die erlaubte Version darf kein Verstoss sein");
	}

	@Test
	public void eineAllowlistOhneHashErlaubtAuchOhneHash() {
		// Wenn die Allowlist keinen Hash nennt, gibt es keinen zu pruefen.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "", "gut.zip")),
				List.of(eintrag("gut.zip", "gut.zip", "", "modpack")));

		assertTrue(result.isClean(), "ohne Hash in der Allowlist gibt es nichts zu pruefen");
	}

	/**
	 * A configuration with the given switches.
	 *
	 * @param mods whether the mods are checked
	 * @param packs whether the resource packs are checked
	 * @param shaders whether the shaders are checked
	 * @param injections whether the injections are checked
	 * @param allowlistLoaded whether the allow list was really read
	 * @param allowedMods the entries of the mods
	 * @param allowedPacks the entries of the resource packs
	 * @param allowedShaders the entries of the shaders
	 * @param allowedAgents the entries of the injections
	 * @return the configuration
	 */
	private static ScConfig.Data config(boolean mods, boolean packs, boolean shaders,
			boolean injections, boolean allowlistLoaded, List<ScConfig.AllowedEntry> allowedMods,
			List<ScConfig.AllowedEntry> allowedPacks, List<ScConfig.AllowedEntry> allowedShaders,
			List<ScConfig.AllowedEntry> allowedAgents) {
		// Die Reihenfolge der Felder: Adresse, Port, Name, die Schalter, die
		// Fristen, die Sperren, die vier Allowlisten, die Blockliste, das
		// Wiederherstellen, die Namen, die gesperrten Funktionen, die Sperren, die
		// erzwungenen Dateien, dann "allowlistLoaded" und "kickOnNotAllowedMod".
		return new ScConfig.Data(
				"localhost", 25565, "Secure Client",
				mods, packs, shaders, injections, true, true, true,
				15, 300,
				false, "", "permanent", false,
				allowedMods, allowedPacks, allowedShaders, allowedAgents,
				List.of(), true,
				List.of(), List.of(), List.of(), List.of(),
				allowlistLoaded, true, null);
	}

	@Test
	public void abgeschaltetePruefungenFindenNichts() {
		// Der Administrator hat die Pruefung der Resource Packs abgeschaltet.
		// Der Server darf den Spieler dafuer nicht entfernen.
		ScConfig.Data config = config(true, false, false, false, true,
				List.of(), List.of(), List.of(), List.of());

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				List.of(artefakt("Resource Pack", "evil-pack.zip", "abc", "evil-pack.zip")),
				List.of(artefakt("Shader", "evil.zip", "abc", "evil.zip")),
				List.of(artefakt("Injection", "evil-agent.jar", "abc", "evil-agent.jar")));

		assertTrue(result.isClean(), "abgeschaltete Pruefungen duerfen nichts melden");
	}

	@Test
	public void dieInjectionenWerdenAuchOhneAllowlistGeprueft() {
		// Der Client prueft die Injectionen auch dann, wenn er die Allowlist nicht
		// lesen konnte - eine Injection laeuft bereits, wenn der Client startet.
		ScConfig.Data config = config(true, true, true, true, false,
				List.of(), List.of(), List.of(), List.of());

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				List.of(), List.of(),
				List.of(artefakt("Injection", "evil-agent.jar", "abc", "evil-agent.jar")));

		assertEquals(1, result.violations().size(),
				"eine Injection muss auch ohne Allowlist gefunden werden");
		assertEquals(ServerArtefactAudit.Kind.AGENT, result.violations().get(0).kind());
	}

	@Test
	public void ohneAllowlistWerdenDiePacksNichtGeprueft() {
		// Ohne Allowlist ist eine leere Liste keine Positivliste - der Client
		// sperrt dann nichts, und der Server auch nicht.
		ScConfig.Data config = config(true, true, true, true, false,
				List.of(), List.of(), List.of(), List.of());

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				List.of(artefakt("Resource Pack", "pack.zip", "abc", "pack.zip")),
				List.of(), List.of());

		assertTrue(result.isClean(), "ohne Allowlist wird kein Pack gemeldet");
	}

	@Test
	public void mitAllowlistWerdenDiePacksGeprueft() {
		ScConfig.Data config = config(true, true, true, true, true,
				List.of(), List.of(), List.of(), List.of());

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				List.of(artefakt("Resource Pack", "pack.zip", "abc", "pack.zip")),
				List.of(), List.of());

		assertEquals(1, result.violations().size(),
				"mit Allowlist muss der Pack gefunden werden");
	}

	@Test
	public void einKaputterEintragIstKeinAbsturz() {
		// Eine Liste mit einem kaputten Eintrag - der Server darf daran nicht
		// sterben. Der erlaubte Pack fehlt in diesem Report, also wird er
		// gemeldet - der kaputte Eintrag aendert daran nichts.
		java.util.List<ModReportPayload.ArtefactInfo> kaputt =
				new java.util.ArrayList<ModReportPayload.ArtefactInfo>();
		kaputt.add(null);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(kaputt,
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(1, result.violations().size());
		assertTrue(result.violations().get(0).reason().contains("fehlt"),
				result.violations().get(0).reason());
	}
}
