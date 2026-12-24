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
		return new ModReportPayload.ArtefactInfo(kind, name, "", hash, "player", file);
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
		// die erlaubte Datei.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(artefakt("Resource Pack", "evil.zip", "abc", "evil.zip")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(1, result.violations().size());
	}

	@Test
	public void einLeererReportIstKeinVerstoss() {
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(List.of(),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertTrue(result.isClean(), "ohne Dateien gibt es nichts zu melden");
	}

	@Test
	public void einReportOhneHashIstEinVerstoss() {
		// Die Allowlist nennt einen SHA-256. Wenn der Report keinen nennt, kann
		// der Server die Datei nicht pruefen - und was er nicht pruefen kann,
		// darf er nicht freigeben.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "",
						"player", "gut.zip")),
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
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "abc",
						"player", "")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(1, result.violations().size(), "ohne Dateinamen darf kein Pack freigegeben werden");
	}

	@Test
	public void eineAbweichendeVersionIstEinVerstoss() {
		ScConfig.AllowedEntry mitVersion = new ScConfig.AllowedEntry("gut.zip", "gut.zip", "", "abc",
				"1.2.3", "", "gut.zip", "", "modpack", false);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "1.0.0", "abc",
						"player", "gut.zip")),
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
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "abc",
						"player", "gut.zip")),
				List.of(mitVersion));

		assertTrue(result.isClean(), "ohne Version im Report gibt es nichts zu vergleichen");
	}

	@Test
	public void dieRichtigeVersionIstKeinVerstoss() {
		ScConfig.AllowedEntry mitVersion = new ScConfig.AllowedEntry("gut.zip", "gut.zip", "", "abc",
				"1.2.3", "", "gut.zip", "", "modpack", false);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "1.2.3", "abc",
						"player", "gut.zip")),
				List.of(mitVersion));

		assertTrue(result.isClean(), "die erlaubte Version darf kein Verstoss sein");
	}

	@Test
	public void eineAllowlistOhneHashErlaubtAuchOhneHash() {
		// Wenn die Allowlist keinen Hash nennt, gibt es keinen zu pruefen.
		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "", "",
						"player", "gut.zip")),
				List.of(eintrag("gut.zip", "gut.zip", "", "modpack")));

		assertTrue(result.isClean(), "ohne Hash in der Allowlist gibt es nichts zu pruefen");
	}

	@Test
	public void einKaputterReportIstKeinVerstoss() {
		// Eine Liste mit einem kaputten Eintrag - der Server darf daran nicht
		// sterben.
		java.util.List<ModReportPayload.ArtefactInfo> kaputt =
				new java.util.ArrayList<ModReportPayload.ArtefactInfo>();
		kaputt.add(null);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(kaputt,
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertTrue(result.isClean(), "ein kaputter Eintrag darf keinen Verstoss machen");
	}
}
