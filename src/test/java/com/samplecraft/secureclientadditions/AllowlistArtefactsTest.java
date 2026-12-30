package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the entries of the resource packs, of the shaders and of the injections for the
 * allow list.
 */
public class AllowlistArtefactsTest {
	/** A file of the player. */
	private static AllowlistArtefacts.File datei(String name, String hash) {
		return new AllowlistArtefacts.File(name, hash, name);
	}

	/** An entry of the allow list. */
	private static ScConfig.AllowedEntry eintrag(String name, String target, String hash) {
		// name, id, modId, sha256, version, file, target, url, versionFromJar
		return new ScConfig.AllowedEntry(name, name, "", hash, "", "", target, "", false);
	}

	@Test
	public void eineDateiDieNichtInDerAllowlistIstKommtRein() {
		// Ein neuer Resource Pack wird eine Datei des ModPacks: der Eintrag nennt
		// die Datei im Repository, und der Client liefert sie jedem Spieler aus.
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.resourcePacks(
				List.of(datei("evil-pack.zip", "abc")), List.of());

		assertEquals(1, entries.size());
		assertEquals("evil-pack.zip", entries.get(0).name());
		assertEquals("abc", entries.get(0).sha256());
		assertEquals("files/resourcepacks/evil-pack.zip", entries.get(0).file());
	}

	@Test
	public void einShaderWirdEineDateiDesModPacks() {
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.shaders(
				List.of(datei("Complementary.zip", "def")), List.of());

		assertEquals(1, entries.size());
		assertEquals("files/shaders/Complementary.zip", entries.get(0).file());
	}

	@Test
	public void eineDateiOhneHashOderOhneDateinamenKommtNichtRein() {
		// Ohne SHA-256 wuerde der Eintrag jede Datei dieses Namens erlauben.
		// Bei einer Injection waere das die Injection selbst.
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.agents(
				List.of(new AllowlistArtefacts.File("agent.jar", "", "agent.jar"),
						new AllowlistArtefacts.File("agent2.jar", "abc", "")),
				List.of());

		assertEquals(0, entries.size(), "ohne Hash oder ohne Dateinamen kein Eintrag");

		List<AllowlistArtefacts.Skipped> skipped = AllowlistArtefacts.skipped(
				List.of(new AllowlistArtefacts.File("agent.jar", "", "agent.jar"),
						new AllowlistArtefacts.File("agent2.jar", "abc", "")),
				List.of());

		assertEquals(2, skipped.size(), "beide Dateien werden als nicht eingetragen gemeldet");
	}

	@Test
	public void eineEintragbareDateiWirdNichtAlsFehlendGemeldet() {
		// Eine Datei mit Hash und Dateiname bekommt einen Eintrag - sie fehlt
		// nicht im Entwurf und darf nicht in der Liste der Fehlenden stehen.
		List<AllowlistArtefacts.Skipped> skipped = AllowlistArtefacts.skipped(
				List.of(datei("gut.zip", "abc")), List.of());

		assertEquals(0, skipped.size());
	}

	@Test
	public void eineDateiDieSchonInDerAllowlistIstKommtNichtDoppeltRein() {
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.resourcePacks(
				List.of(datei("gut.zip", "abc")),
				List.of(eintrag("gut.zip", "gut.zip", "abc")));

		assertEquals(1, entries.size());
	}

	@Test
	public void dieVorhandenenEintraegeBleibenStehen() {
		// Der Eintrag, der nicht geladen ist, muss stehen bleiben - sonst verliert
		// die Allowlist ihren Inhalt.
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.shaders(
				List.of(),
				List.of(eintrag("nicht-geladen.zip", "nicht-geladen.zip", "abc")));

		assertEquals(1, entries.size());
		assertEquals("nicht-geladen.zip", entries.get(0).name());
	}

	@Test
	public void eineInjectionWirdNurVerglichen() {
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.agents(
				List.of(datei("evil-agent.jar", "abc")), List.of());

		assertEquals(1, entries.size());
		assertEquals("abc", entries.get(0).sha256());
		assertEquals("", entries.get(0).file(),
				"eine Injection nennt keine Datei im Repository");
	}

	/**
	 * The logging configuration option of the launcher has no file - its entry
	 * names only the option. Every other injection without a file stays out.
	 */
	@Test
	public void dieLog4jKonfigurationBekommtEinenNamenEintrag() {
		List<AllowlistArtefacts.File> files = List.of(
				new AllowlistArtefacts.File("log4j", "", ""));

		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.agents(files, List.of());

		assertEquals(1, entries.size());
		assertEquals("log4j", entries.get(0).name());
		assertEquals("", entries.get(0).sha256(),
				"die Option hat keine Datei - nichts zu nageln");
		assertTrue(AllowlistArtefacts.skipped(files, List.of()).isEmpty(),
				"die Option steht im Entwurf und wird nicht als uebersprungen gemeldet");

		// Eine andere Injection ohne Datei bleibt nicht erlaubt.
		List<AllowlistArtefacts.File> onerror = List.of(
				new AllowlistArtefacts.File("-xx:onerror", "", ""));

		assertTrue(AllowlistArtefacts.agents(onerror, List.of()).isEmpty());
		assertEquals(1, AllowlistArtefacts.skipped(onerror, List.of()).size());
	}

	@Test
	public void derEntwurfHatAlleVierListen() {
		String text = AllowlistArtefacts.toDraft(
				"[{\"id\":\"sodium\"}]",
				"[{\"name\":\"pack.zip\"}]",
				"[{\"name\":\"shader.zip\"}]",
				"[{\"name\":\"agent.jar\"}]");

		assertTrue(text.contains("\"mods\""), "der Entwurf braucht die Mods");
		assertTrue(text.contains("\"resourcePacks\""), "der Entwurf braucht die Resource Packs");
		assertTrue(text.contains("\"shaders\""), "der Entwurf braucht die Shader");
		assertTrue(text.contains("\"agents\""), "der Entwurf braucht die Injectionen");
		assertTrue(text.contains("sodium"), "die Mod muss im Entwurf stehen");
		assertTrue(text.contains("agent.jar"), "die Injection muss im Entwurf stehen");
	}

	@Test
	public void einKaputterTeilMachtDenEntwurfNichtKaputt() {
		String text = AllowlistArtefacts.toDraft("kein json", "[]", "[]", "[]");

		assertTrue(text.contains("\"mods\""), "der Entwurf muss trotzdem entstehen");
		assertTrue(text.contains("\"agents\""), "der Entwurf muss trotzdem entstehen");
	}

	/**
	 * A list of the allow list that is not a list stays as it is.
	 *
	 * <p>The list in the repository is broken. The draft must not replace it with an
	 * empty list - the administrator would not see that something was left out, and
	 * the paste would take the mod pack apart.</p>
	 */
	@Test
	public void eineKaputteListeBleibtImEntwurfStehen() {
		String allowlist = "{\"mods\": \"kaputt\", \"shaders\": [], \"resourcePacks\": [], "
				+ "\"agents\": [], \"blockedKeywords\": [\"wurst\"]}";

		String text = AllowlistArtefacts.toDraft(allowlist, "[{\"id\": \"sodium\"}]",
				"[]", "[]", "[]");

		assertTrue(text.contains("\"mods\": \"kaputt\""),
				"die kaputte Liste bleibt stehen: " + text);
		assertTrue(text.contains("\"blockedKeywords\""),
				"der Rest der Allowlist bleibt stehen: " + text);
		assertTrue(text.contains("\"wurst\""), "die Blockliste bleibt stehen: " + text);

		List<String> problems = AllowlistArtefacts.sourceProblems(allowlist);

		assertEquals(1, problems.size(), "es gibt genau ein Problem: " + problems);
		assertTrue(problems.get(0).contains("Mods"), "das Problem nennt die Liste: " + problems);
	}

	/**
	 * An allow list that can be read has no problems.
	 */
	@Test
	public void eineGanzeAllowlistHatKeineProbleme() {
		String allowlist = "{\"mods\": [], \"shaders\": [], \"resourcePacks\": [], "
				+ "\"agents\": []}";

		assertTrue(AllowlistArtefacts.sourceProblems(allowlist).isEmpty(),
				"eine ganze Allowlist hat keine Probleme");
		assertTrue(AllowlistArtefacts.warnings(allowlist, "[]", "[]", "[]", "[]").isEmpty(),
				"der Entwurf einer ganzen Allowlist hat keine Probleme");
	}

	/**
	 * An allow list that cannot be read is reported.
	 */
	@Test
	public void eineKaputteAllowlistWirdGemeldet() {
		List<String> problems = AllowlistArtefacts.sourceProblems("kein json");

		assertEquals(1, problems.size(), "es gibt genau ein Problem: " + problems);
		assertTrue(problems.get(0).contains("Allowlist"),
				"das Problem nennt die Allowlist: " + problems);
	}

	/**
	 * A list that cannot be built is reported and stays empty.
	 */
	@Test
	public void eineKaputteListeImEntwurfWirdGemeldet() {
		List<String> warnings = AllowlistArtefacts.warnings(
				"{\"mods\": [], \"shaders\": [], \"resourcePacks\": [], \"agents\": []}",
				"kein json", "[]", "[]", "[]");

		assertEquals(1, warnings.size(), "es gibt genau eine Warnung: " + warnings);
		assertTrue(warnings.get(0).contains("Mods"), "die Warnung nennt die Liste: " + warnings);
	}

	@Test
	public void einVorhandenerEintragBehaeltSeineDateiImRepo() {
		// Das ist der wichtigste Fall: der Eintrag eines Resource Packs des
		// ModPacks nennt die Datei im Repository. Faellt sie im Entwurf weg,
		// kann der Client die Datei nicht mehr holen - und der ModPack ist fuer
		// alle kaputt.
		ScConfig.AllowedEntry mitDatei = new ScConfig.AllowedEntry("gut.zip", "", "", "abc", "",
				"files/resourcepacks/gut.zip", "gut.zip", "", false);

		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.resourcePacks(
				List.of(datei("gut.zip", "abc")), List.of(mitDatei));

		assertEquals(1, entries.size());
		assertEquals("files/resourcepacks/gut.zip", entries.get(0).file(),
				"der Eintrag muss die Datei im Repository behalten");

		String json = AllowlistArtefacts.toJson(entries);

		assertTrue(json.contains("files/resourcepacks/gut.zip"),
				"die Datei muss im Entwurf stehen: " + json);
	}

	@Test
	public void einVorhandenerEintragBehaeltSeineAdresse() {
		ScConfig.AllowedEntry mitUrl = new ScConfig.AllowedEntry("gut.zip", "", "", "abc", "",
				"", "gut.zip", "https://example.org/gut.zip", false);

		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.resourcePacks(
				List.of(datei("gut.zip", "abc")), List.of(mitUrl));

		String json = AllowlistArtefacts.toJson(entries);

		assertTrue(json.contains("https://example.org/gut.zip"),
				"die Adresse muss im Entwurf stehen: " + json);
	}

	@Test
	public void einVorhandenerEintragBehaeltSeineIdUndVersion() {
		ScConfig.AllowedEntry voll = new ScConfig.AllowedEntry("Sodium", "sodium", "sodium",
				"abc", "0.6.0", "", "sodium.jar", "", true);

		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.shaders(
				List.of(), List.of(voll));

		String json = AllowlistArtefacts.toJson(entries);

		assertTrue(json.contains("\"id\""), "die Id muss im Entwurf stehen: " + json);
		assertTrue(json.contains("0.6.0"), "die Version muss im Entwurf stehen: " + json);
		assertTrue(json.contains("versionFromJar"), "die Marke muss im Entwurf stehen: " + json);
	}

	@Test
	public void einEintragDesSpielersNenntKeineDateiImRepo() {
		// Der Client laedt eine Datei des Spielers nicht - ein Eintrag, der eine
		// Datei im Repository nennt, waere ein Fehler. Injectionen bleiben beim
		// Spieler: sie laufen schon und koennen nicht ausgeliefert werden.
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.agents(
				List.of(datei("evil-agent.jar", "abc")), List.of());

		String json = AllowlistArtefacts.toJson(entries);

		assertTrue(!json.contains("\"file\""), "der Eintrag des Spielers nennt keine Datei: " + json);
	}

	@Test
	public void einEintragMitDerVersionOhneDateiWirdGefunden() {
		// Die Allowlist nennt "sodium-0.6.0.jar", die Datei heisst
		// "sodium-0.6.0.jar" - aber der Name ohne Endung passt auch.
		ScConfig.AllowedEntry eintrag = new ScConfig.AllowedEntry("sodium", "sodium", "", "abc",
				"", "", "sodium-0.6.0.jar", "", false);

		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.resourcePacks(
				List.of(datei("sodium-0.6.0.jar", "abc")), List.of(eintrag));

		assertEquals(1, entries.size(), "die Datei darf nicht doppelt in die Allowlist kommen");
	}

	@Test
	public void eineDateiDieNichtGenanntWirdWirdGemeldet() {
		// Eine Datei ohne Hash bekommt keinen Eintrag - sie wird gemeldet, damit
		// der Administrator sie sieht, statt dass sie still erlaubt waere.
		List<AllowlistArtefacts.Skipped> skipped = AllowlistArtefacts.skipped(
				List.of(new AllowlistArtefacts.File("evil.zip", "", "evil.zip")), List.of());

		assertEquals(1, skipped.size());
		assertEquals("evil.zip", skipped.get(0).name());
	}

	@Test
	public void eineGenannteDateiWirdNichtGemeldet() {
		List<AllowlistArtefacts.Skipped> skipped = AllowlistArtefacts.skipped(
				List.of(datei("gut.zip", "abc")),
				List.of(eintrag("gut.zip", "gut.zip", "abc")));

		assertEquals(0, skipped.size());
	}
}
