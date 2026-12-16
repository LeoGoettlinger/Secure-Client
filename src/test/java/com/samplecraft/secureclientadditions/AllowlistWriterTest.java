package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the entries of an allow list that are built from the loaded mods.
 *
 * <p>The administrator of a mod pack uses them to name the own mods of his players. Two
 * things must not go wrong: an entry that is named already keeps its hash - the hash is
 * the proof that the file was not exchanged - and a mod of the launcher gets no hash,
 * because the launcher delivers it in a different build for every player.</p>
 */
class AllowlistWriterTest {
	@Test
	void aModOfThePlayerIsPinnedWithItsHash() {
		ModPackCompare.LoadedMod waypoints = new ModPackCompare.LoadedMod("waypoints", "Waypoints",
				"1.2.3", "a".repeat(64), "waypoints-1.2.3.jar", false, true);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(waypoints), List.of());

		assertEquals(1, entries.size());

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("waypoints", entry.id());
		assertEquals("Waypoints", entry.name());
		assertEquals("1.2.3", entry.version());
		assertEquals("a".repeat(64), entry.sha256());
		assertEquals("waypoints-1.2.3.jar", entry.target());
		assertEquals("", entry.url(), "eine eigene Mod hat keine Adresse");
		assertEquals("launcher", entry.owner());
		assertTrue(entry.versionFromJar(), "die Version kommt aus dem JAR");
		assertTrue(entry.complete(), "der Eintrag kann so uebernommen werden");
	}

	@Test
	void theEntriesThatAreNotLoadedStayInTheAllowList() {
		// Bei norisk-prod werden nrc-mini und nrc-standalone nie geladen. Sie aus
		// der Allowlist zu streichen waere ein Fehler - wer den Entwurf einfuegt,
		// verliert die beiden Nightly-Packs.
		ScConfig.AllowedEntry mini = new ScConfig.AllowedEntry("nrc-mini", "nrc-mini", null, null,
				"", null, "nrc-mini.jar", "https://example.invalid/nrc-mini.jar", "launcher");

		ScConfig.AllowedEntry standalone = new ScConfig.AllowedEntry("nrc-standalone",
				"nrc-standalone", null, null, "", null, "nrc-standalone.jar",
				"https://example.invalid/nrc-standalone.jar", "launcher");

		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0", "b".repeat(64), "sodium.jar", true, false);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium),
				List.of(mini, standalone));

		assertEquals(3, entries.size(), "die beiden Nightly-Packs bleiben und die Mod des "
				+ "Launchers kommt dazu");

		assertEquals("nrc-mini", entries.get(0).id());
		assertEquals("nrc-standalone", entries.get(1).id());
		assertEquals("sodium", entries.get(2).id());
		assertEquals("https://example.invalid/nrc-mini.jar", entries.get(0).url(),
				"die Adresse der Nightly-Packs bleibt stehen");
	}

	@Test
	void aModThatIsNamedAlreadyIsNotWrittenTwice() {
		ScConfig.AllowedEntry sodium = new ScConfig.AllowedEntry("Sodium", "sodium", null, null,
				"", null, "sodium.jar", "https://example.invalid/sodium.jar", "launcher");

		ModPackCompare.LoadedMod loaded = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0", "c".repeat(64), "sodium.jar", true, false);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(loaded),
				List.of(sodium));

		assertEquals(1, entries.size(), "eine Mod kommt nicht doppelt vor");
		assertEquals("https://example.invalid/sodium.jar", entries.get(0).url());
	}

	@Test
	void aModOfTheLauncherGetsNoHashAndNoVersion() {
		// Der Launcher liefert die Mods des offiziellen Packs in einer anderen
		// Baustufe fuer jeden Spieler: ein Hash wuerde bei jedem Spieler eine
		// Meldung erzeugen.
		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0+mc26.3", "b".repeat(64), "sodium-WpLMZKBh.jar", true, false);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium), List.of());

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("", entry.sha256(), "eine Mod des Launchers wird nicht festgenagelt");
		assertEquals("", entry.version(), "eine Mod des Launchers bekommt keine Version");
		assertEquals("", entry.url(), "die Adresse ist hier nicht bekannt");
		assertEquals("launcher", entry.owner());
		assertFalse(entry.complete(), "die Adresse fehlt - der Eintrag ist nicht fertig");
		assertFalse(entry.hint().isEmpty(), "der Administrator wird auf die fehlende Adresse "
				+ "aufmerksam gemacht");
	}

	@Test
	void aModThatIsNamedAlreadyKeepsItsEntry() {
		// Der Hash ist der Beweis, dass die Datei nicht ausgetauscht wurde. Er darf
		// nicht durch den Hash der gerade laufenden Datei ersetzt werden.
		ScConfig.AllowedEntry known = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"c".repeat(64), "0.6.0", null, "sodium-0.6.0.jar", null, "launcher");

		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0", "d".repeat(64), "sodium-0.6.0.jar", true, false);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium),
				List.of(known));

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("c".repeat(64), entry.sha256(), "der Hash der Allowlist bleibt stehen");
		assertEquals("0.6.0", entry.version());
		assertTrue(entry.complete());
	}

	@Test
	void theAddressOfAModOfThePackIsKept() {
		ScConfig.AllowedEntry known = new ScConfig.AllowedEntry("Sodium", "sodium", null, null,
				"", null, "sodium-WpLMZKBh.jar",
				"https://example.invalid/sodium.jar", "launcher");

		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0", "e".repeat(64), "sodium-WpLMZKBh.jar", true, false);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium),
				List.of(known));

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("https://example.invalid/sodium.jar", entry.url());
		assertEquals("", entry.sha256());
		assertEquals("", entry.version());
		assertTrue(entry.complete());
	}

	@Test
	void theTextIsAJsonArray() {
		ModPackCompare.LoadedMod waypoints = new ModPackCompare.LoadedMod("waypoints", "Waypoints",
				"1.2.3", "a".repeat(64), "waypoints-1.2.3.jar", false, true);

		String text = AllowlistWriter.toJson(AllowlistWriter.entries(List.of(waypoints), List.of()));

		assertTrue(text.stripLeading().startsWith("["), "der Entwurf ist eine Liste");
		assertTrue(text.contains("\"id\": \"waypoints\""), "die Mod steht in dem Entwurf");
		assertTrue(text.contains("\"sha256\": \"" + "a".repeat(64) + "\""), "der Hash steht drin");
		assertTrue(text.contains("\"owner\": \"launcher\""), "der Besitzer steht drin");
		assertTrue(text.contains("\"versionFromJar\": true"), "die Version kommt aus dem JAR");
		assertFalse(text.contains("\"url\""), "eine eigene Mod hat keine Adresse");
	}

	@Test
	void anEmptyListGivesAnEmptyArray() {
		String text = AllowlistWriter.toJson(AllowlistWriter.entries(List.of(), List.of()));

		assertTrue(text.stripLeading().startsWith("["), "der Entwurf ist eine Liste");
		assertTrue(text.contains("]"), "der Entwurf ist zu Ende");
		assertFalse(text.contains("\"id\""), "ohne Mods gibt es keine Eintraege");
	}
}
