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
 * <p>The administrator of a mod pack uses them to name the own mods of his players. Three
 * things must not go wrong: an entry that is named already keeps its hash - the hash is
 * the proof that the file was not exchanged - a mod of the launcher gets no hash, because
 * the launcher delivers it in a different build for every player, and a mod that the
 * launcher only fetched does not get an entry at all, because the allow list is the
 * permission list of the mod pack.</p>
 */
class AllowlistWriterTest {
	/**
	 * A mod of the instance of the administrator.
	 *
	 * <p>She lies in the mods folder of the instance - that is where the launcher unpacks
	 * the {@code .noriskpack}. The launcher delivers her, so the client must not install
	 * her a second time.</p>
	 */
	private static ModPackCompare.LoadedMod instanceMod(String id, String name, String version,
			String hash, String fileName) {
		return new ModPackCompare.LoadedMod(id, name, version, hash, fileName, false, true,
				ArtefactOwner.PLAYER);
	}

	/**
	 * A mod out of the mod cache of the launcher.
	 *
	 * <p>The official launcher keeps the mods of the official pack in that cache - and the
	 * mods that a player installs with the built-in mod downloader in the very same
	 * cache.</p>
	 */
	private static ModPackCompare.LoadedMod launcherCacheMod(String id, String name, String version,
			String hash, String fileName) {
		return new ModPackCompare.LoadedMod(id, name, version, hash, fileName, false, false,
				ArtefactOwner.LAUNCHER);
	}

	@Test
	void anOwnModIsPinnedWithItsHash() {
		ModPackCompare.LoadedMod waypoints = instanceMod("waypoints", "Waypoints", "1.2.3",
				"a".repeat(64), "waypoints-1.2.3.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(waypoints), List.of());

		assertEquals(1, entries.size());

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("waypoints", entry.id());
		assertEquals("Waypoints", entry.name());
		assertEquals("1.2.3", entry.version());
		assertEquals("a".repeat(64), entry.sha256());
		assertEquals("waypoints-1.2.3.jar", entry.target());
		assertEquals("", entry.url(), "eine eigene Mod hat keine Adresse");
		// Der Pfad kann nicht unterscheiden, ob das die eigene Mod des
		// Administrators aus der .noriskpack ist oder eine Mod des Spielers. Der
		// Besitz des Launchers ist ein Schutz, der nie blockiert und nie meldet -
		// ihn zu raten waere der gefaehrliche Rat.
		assertEquals("player", entry.owner(), "der Pfad beweist den Besitz des Launchers nicht");
		assertEquals("", entry.file(), "die JAR gehoert nicht ins ModPack-Repository - der Client "
				+ "installiert sie nicht, sonst laeuft die Mod zweimal im Spiel");
		assertTrue(entry.versionFromJar(), "die Version kommt aus dem JAR");
		assertTrue(entry.complete(), "der Eintrag kann so uebernommen werden");
	}

	/**
	 * A mod that the launcher only fetched is not a mod of the mod pack.
	 *
	 * <p>The official launcher puts the mods of the official pack into its mod cache - and
	 * the mods that the player installs with the built-in mod downloader into the very same
	 * cache. Only the allow list tells the two apart: a mod that it does not name is not an
	 * official mod and must not be written down as one.</p>
	 *
	 * <p>It must not be written down at all: an entry in the allow list is a permission.
	 * A cheat mod of the administrator would be allowed for every player.</p>
	 */
	@Test
	void aModOfTheLauncherThatIsNotNamedIsNotWrittenDown() {
		// Die Mod liegt im Cache des Launchers, die Allowlist nennt sie aber nicht:
		// der Spieler hat sie ueber den eingebauten Mod-Downloader installiert.
		ModPackCompare.LoadedMod cheat = launcherCacheMod("hackclient", "Hack Client", "1.0.0",
				"f".repeat(64), "hackclient-1.0.0.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(cheat), List.of());

		assertTrue(entries.isEmpty(), "sie ist keine Mod des ModPacks und wird nicht eingetragen");

		List<AllowlistWriter.Skipped> skipped = AllowlistWriter.skipped(List.of(cheat), List.of());

		assertEquals(1, skipped.size(), "der Administrator sieht, dass sie fehlt");
		assertEquals("hackclient", skipped.get(0).id());
		assertFalse(skipped.get(0).reason().isEmpty());
	}

	/**
	 * A mod of the official pack that the allow list does not name yet.
	 *
	 * <p>The official launcher delivers it in a different build for every loader and every
	 * version of the game. A hash or a version from this one build would be a complaint at
	 * every player. Its address comes from the official pack - until then the entry is not
	 * finished.</p>
	 */
	@Test
	void aModOfTheOfficialPackIsNotPinned() {
		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0+mc26.3", "b".repeat(64), "sodium-WpLMZKBh.jar", false, false,
				ArtefactOwner.LAUNCHER);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium), List.of());

		assertTrue(entries.isEmpty(), "eine offizielle Mod wird nicht eingetragen - sie steht "
				+ "nicht in der .noriskpack des Administrators");
	}

	/**
	 * The mod itself gets no entry.
	 *
	 * <p>It updates itself from the entry that the administrator maintains. An entry that
	 * the draft builds from the running game would pin the hash of the build that runs
	 * right now - and the update would compare the running file with that hash.</p>
	 */
	@Test
	void theModItselfGetsNoEntry() {
		ModPackCompare.LoadedMod self = instanceMod("secureclientadditions",
				"Secure Client Additions", "1.1.6", "b".repeat(64),
				"secure-client-additions-1.1.6.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(self), List.of());

		assertTrue(entries.isEmpty(), "die Mod selbst schreibt keinen Eintrag fuer sich");

		List<AllowlistWriter.Skipped> skipped = AllowlistWriter.skipped(List.of(self), List.of());

		assertEquals(1, skipped.size());
		assertTrue(skipped.get(0).reason().contains("Mod selbst"),
				"der Grund wird genannt: " + skipped.get(0).reason());
	}

	/**
	 * The hint of an own mod of the administrator.
	 *
	 * <p>It must say that the jar does not belong into the repository of the mod pack:
	 * the client does not install a file of the launcher, and two copies of a mod keep
	 * the game from starting.</p>
	 */
	@Test
	void theHintOfAnOwnModSaysThatTheJarDoesNotBelongIntoTheRepository() {
		ModPackCompare.LoadedMod waypoints = instanceMod("waypoints", "Waypoints", "1.2.3",
				"a".repeat(64), "waypoints-1.2.3.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(waypoints), List.of());

		String hint = entries.get(0).hint();

		assertFalse(hint.isEmpty(), "der Administrator bekommt einen Hinweis");
		assertTrue(hint.contains(".noriskpack"), "der Hinweis nennt die .noriskpack: " + hint);
		assertTrue(hint.contains("nicht ins ModPack-Repository"),
				"der Hinweis sagt, dass die JAR nicht ins Repository gehoert: " + hint);
		assertTrue(hint.contains("'launcher'"),
				"der Hinweis sagt, wie der Besitzer zu setzen ist: " + hint);
	}

	/**
	 * The marker {@code versionFromJar} is taken as it is written.
	 *
	 * <p>The draft must not change an entry behind the back of the administrator: the
	 * marker says that the version was read from the jar of the mod.</p>
	 */
	@Test
	void theMarkerOfTheVersionIsKept() {
		ScConfig.AllowedEntry known = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"c".repeat(64), "0.6.0", null, "sodium-0.6.0.jar", null, "launcher", false);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(), List.of(known));

		assertEquals(1, entries.size());
		assertFalse(entries.get(0).versionFromJar(), "der Marker bleibt, wie er geschrieben war");
		assertEquals("0.6.0", entries.get(0).version());

		String text = AllowlistWriter.toJson(entries);

		assertFalse(text.contains("versionFromJar"), "der Entwurf erfindet keinen Marker");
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
				"0.6.0", "b".repeat(64), "sodium.jar", true, false, ArtefactOwner.LAUNCHER);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium),
				List.of(mini, standalone));

		assertEquals(2, entries.size(), "die beiden Nightly-Packs bleiben stehen");

		assertEquals("nrc-mini", entries.get(0).id());
		assertEquals("nrc-standalone", entries.get(1).id());
		assertEquals("https://example.invalid/nrc-mini.jar", entries.get(0).url(),
				"die Adresse der Nightly-Packs bleibt stehen");
	}

	@Test
	void aModThatIsNamedAlreadyIsNotWrittenTwice() {
		ScConfig.AllowedEntry sodium = new ScConfig.AllowedEntry("Sodium", "sodium", null, null,
				"", null, "sodium.jar", "https://example.invalid/sodium.jar", "launcher");

		ModPackCompare.LoadedMod loaded = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0", "c".repeat(64), "sodium.jar", true, false, ArtefactOwner.LAUNCHER);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(loaded),
				List.of(sodium));

		assertEquals(1, entries.size(), "eine Mod kommt nicht doppelt vor");
		assertEquals("https://example.invalid/sodium.jar", entries.get(0).url());
	}

	@Test
	void aModOfTheLauncherWithoutAnAddressIsNotFinished() {
		// Ein Eintrag ohne Adresse und ohne Hash ist ein Eintrag aus einer Allowlist,
		// die es vor dem Besitzer-Feld gab: die Adresse muss aus dem offiziellen
		// Pack geholt werden.
		ScConfig.AllowedEntry known = new ScConfig.AllowedEntry("Sodium", "sodium", null, null,
				"", null, "sodium.jar", null, "launcher");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(), List.of(known));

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
				"0.6.0", "d".repeat(64), "sodium-0.6.0.jar", true, false, ArtefactOwner.LAUNCHER);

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
				"0.6.0", "e".repeat(64), "sodium-WpLMZKBh.jar", true, false, ArtefactOwner.LAUNCHER);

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
		ModPackCompare.LoadedMod waypoints = instanceMod("waypoints", "Waypoints", "1.2.3",
				"a".repeat(64), "waypoints-1.2.3.jar");

		String text = AllowlistWriter.toJson(AllowlistWriter.entries(List.of(waypoints), List.of()));

		assertTrue(text.stripLeading().startsWith("["), "der Entwurf ist eine Liste");
		assertTrue(text.contains("\"id\": \"waypoints\""), "die Mod steht in dem Entwurf");
		assertTrue(text.contains("\"sha256\": \"" + "a".repeat(64) + "\""), "der Hash steht drin");
		assertTrue(text.contains("\"owner\": \"player\""), "der Besitzer steht drin");
		assertFalse(text.contains("\"file\""), "der Entwurf nennt keine Datei im ModPack - der "
				+ "Client installiert die Mod des Launchers nicht");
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

	/**
	 * The file of a mod of the mod pack is kept.
	 *
	 * <p>A mod that the mod pack installs itself has its jar in the repository. The draft
	 * must not lose that path - the client would stop installing the file.</p>
	 */
	@Test
	void theFileOfAModOfTheModPackIsKept() {
		ScConfig.AllowedEntry known = new ScConfig.AllowedEntry("Waypoints", "waypoints", null,
				"a".repeat(64), "1.2.3", "files/mods/waypoints-1.2.3.jar", "waypoints-1.2.3.jar",
				null, "modpack");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(), List.of(known));

		assertEquals("files/mods/waypoints-1.2.3.jar", entries.get(0).file());

		String text = AllowlistWriter.toJson(entries);

		assertTrue(text.contains("\"file\": \"files/mods/waypoints-1.2.3.jar\""),
				"die Datei bleibt im Entwurf");
	}

	/**
	 * An entry without an owner stays without an owner.
	 *
	 * <p>An entry without a named owner belongs to the mod pack - that is how the
	 * client reads it. The draft must not turn it into a launcher entry: the client
	 * would then neither install the file nor check it, and the entry would lose
	 * its file in the repository.</p>
	 */
	@Test
	void anEintragOhneBesitzerBleibtOhneBesitzer() {
		ScConfig.AllowedEntry known = new ScConfig.AllowedEntry("Waypoints", "waypoints", null,
				"a".repeat(64), "1.2.3", "files/mods/waypoints-1.2.3.jar", "waypoints-1.2.3.jar",
				null, "");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(), List.of(known));

		assertEquals("", entries.get(0).owner(), "der Besitzer bleibt, wie er dasteht");

		String text = AllowlistWriter.toJson(entries);

		assertFalse(text.contains("\"owner\""), "der Entwurf erfindet keinen Besitzer");
		assertTrue(text.contains("\"file\": \"files/mods/waypoints-1.2.3.jar\""),
				"die Datei des ModPacks bleibt im Entwurf");
	}

	/**
	 * The draft never names a file for the launcher or for the player.
	 *
	 * <p>The client does not install such a file - a second copy of a mod keeps the game
	 * from starting. The checker of the mod pack rejects such an entry as well.</p>
	 */
	@Test
	void theDraftNeverNamesAFileForTheLauncherOrForThePlayer() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"c".repeat(64), "0.6.0", "files/mods/sodium.jar", "sodium.jar",
				"https://example.invalid/sodium.jar", "launcher");

		ScConfig.AllowedEntry player = new ScConfig.AllowedEntry("Hack", "hack", null,
				"d".repeat(64), "1.0.0", "files/mods/hack.jar", "hack.jar", null, "player");

		String text = AllowlistWriter.toJson(
				AllowlistWriter.entries(List.of(), List.of(launcher, player)));

		assertFalse(text.contains("\"file\""), "der Entwurf nennt keine Datei im ModPack");
	}
}
