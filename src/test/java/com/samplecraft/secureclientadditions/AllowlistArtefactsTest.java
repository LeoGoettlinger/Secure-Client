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
	private static ScConfig.AllowedEntry eintrag(String name, String target, String hash,
			String owner) {
		// name, id, modId, sha256, version, file, target, url, owner, versionFromJar
		return new ScConfig.AllowedEntry(name, name, "", hash, "", "", target, "", owner, false);
	}

	@Test
	public void eineDateiDieNichtInDerAllowlistIstKommtRein() {
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.resourcePacks(
				List.of(datei("evil-pack.zip", "abc")), List.of());

		assertEquals(1, entries.size());
		assertEquals("evil-pack.zip", entries.get(0).name());
		assertEquals("abc", entries.get(0).sha256());
		assertEquals("player", entries.get(0).owner());
	}

	@Test
	public void eineDateiDieSchonInDerAllowlistIstKommtNichtDoppeltRein() {
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.resourcePacks(
				List.of(datei("gut.zip", "abc")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(1, entries.size());
		assertEquals("modpack", entries.get(0).owner());
	}

	@Test
	public void dieVorhandenenEintraegeBleibenStehen() {
		// Der Eintrag, der nicht geladen ist, muss stehen bleiben - sonst verliert
		// die Allowlist ihren Inhalt.
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.shaders(
				List.of(),
				List.of(eintrag("nicht-geladen.zip", "nicht-geladen.zip", "abc", "modpack")));

		assertEquals(1, entries.size());
		assertEquals("nicht-geladen.zip", entries.get(0).name());
	}

	@Test
	public void eineInjectionGehoertDemSpieler() {
		List<AllowlistArtefacts.Entry> entries = AllowlistArtefacts.agents(
				List.of(datei("evil-agent.jar", "abc")), List.of());

		assertEquals(1, entries.size());
		assertEquals("player", entries.get(0).owner());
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

	@Test
	public void eineDateiDieNichtGenanntWirdWirdGemeldet() {
		List<AllowlistArtefacts.Skipped> skipped = AllowlistArtefacts.skipped(
				List.of(datei("evil.zip", "abc")), List.of());

		assertEquals(1, skipped.size());
		assertEquals("evil.zip", skipped.get(0).name());
	}

	@Test
	public void eineGenannteDateiWirdNichtGemeldet() {
		List<AllowlistArtefacts.Skipped> skipped = AllowlistArtefacts.skipped(
				List.of(datei("gut.zip", "abc")),
				List.of(eintrag("gut.zip", "gut.zip", "abc", "modpack")));

		assertEquals(0, skipped.size());
	}
}
