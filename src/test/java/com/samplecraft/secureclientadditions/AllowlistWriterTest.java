package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the entries of an allow list that are built from the loaded mods.
 *
 * <p>The administrator of a mod pack uses them to turn the whole instance of his game
 * into the allow list. Four things must not go wrong: an entry that is named already
 * keeps its hash - the hash is the proof that the file was not exchanged - a mod of the
 * launcher that the allow list already names gets no new hash, because the launcher
 * delivers it in a different build for every player, a mod of the launcher cache that
 * the allow list does not name yet is pinned from this instance and marked as not
 * finished, and a mod that cannot be pinned at all (no file, no hash, no id) is not
 * written down but named in the skipped list.</p>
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
		return new ModPackCompare.LoadedMod(id, name, version, hash, fileName);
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
		// Frueher entschied der Ordner, was mit der Mod geschieht. Jetzt zaehlt
		// nur, ob die Allowlist, die .noriskpack oder das offizielle Pack die
		// Mod nennt - der Ordner ist gleichgueltig. Der Helfer bleibt, damit
		// die Tests lesbar bleiben.
		return new ModPackCompare.LoadedMod(id, name, version, hash, fileName);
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
		// Die Mod wird mit dem Hash dieser Instanz festgenagelt. Der Besitzer
		// "player" dokumentiert nur diese Herkunft - die Pruefung liest ihn
		// nicht mehr.
		assertEquals("player", entry.owner());
		assertEquals("", entry.file(), "die JAR gehoert nicht ins ModPack-Repository - der Client "
				+ "installiert sie nicht, sonst laeuft die Mod zweimal im Spiel");
		assertTrue(entry.versionFromJar(), "die Version kommt aus dem JAR");
		assertTrue(entry.complete(), "der Eintrag kann so uebernommen werden");
	}

	/**
	 * A mod that the allow list does not name yet is pinned with the hash of this instance.
	 *
	 * <p>It runs in the game of the administrator - leaving it out would make the draft
	 * incomplete. So it is pinned with the hash and the version of this instance. Where
	 * its file lies does not matter any more: the pin is an entry like every other, and
	 * the hint tells the administrator what to check - his own mod from the
	 * {@code .noriskpack} (the pin is right then), a mod of the official pack (then the
	 * address belongs into the entry instead of the hash), or a mod that a player only
	 * fetched (then the entry has to go).</p>
	 */
	@Test
	void aModThatIsNotNamedIsPinnedFromThisInstance() {
		// Die Mod liegt irgendwo in der Instanz, die Allowlist nennt sie aber nicht.
		ModPackCompare.LoadedMod cheat = launcherCacheMod("hackclient", "Hack Client", "1.0.0",
				"f".repeat(64), "hackclient-1.0.0.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(cheat), List.of());

		assertEquals(1, entries.size(), "sie laeuft in der Instanz und wird eingetragen");

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("player", entry.owner());
		assertEquals("f".repeat(64), entry.sha256(), "festgenagelt aus dieser Instanz");
		assertEquals("1.0.0", entry.version());
		assertTrue(entry.versionFromJar(), "die Version kommt aus der JAR");
		assertEquals("", entry.file());
		assertTrue(entry.complete(), "der Eintrag ist fertig - Hash und Version stehen drin");

		String hint = entry.hint();
		assertTrue(hint.contains(".noriskpack"), "der Hinweis nennt die .noriskpack: " + hint);
		assertTrue(hint.contains("offiziellen Pack"), "der Hinweis nennt das offizielle Pack: " + hint);
		assertTrue(hint.contains("loesche"), "der Hinweis sagt, dass der Eintrag zu loeschen sein kann: " + hint);

		assertTrue(AllowlistWriter.skipped(List.of(cheat), List.of()).isEmpty(),
				"sie steht im Entwurf und wird nicht als fehlend gemeldet");
	}


	/**
	 * A mod that neither the {@code .noriskpack} nor the official pack names stays pinned.
	 *
	 * <p>Der Hash dieser einen Baustufe wuerde bei jedem Spieler mit einer anderen
	 * Baustufe eine Meldung erzeugen - der Hinweis des Eintrags sagt dem Administrator
	 * darum, was er hier pruefen muss. Weglassen duerfte der Entwurf die Mod nicht:
	 * sie laeuft im Spiel des Administrators.</p>
	 */
	@Test
	void aModWithoutAPackMatchIsPinned() {
		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0+mc26.3", "b".repeat(64), "sodium-WpLMZKBh.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium), List.of());

		assertEquals(1, entries.size(), "die laufende Mod wird eingetragen");

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("player", entry.owner());
		assertEquals("b".repeat(64), entry.sha256(), "aus dieser Instanz festgenagelt");
		assertEquals("", entry.url(), "die Adresse kennt der Entwurf nicht");
		assertEquals("", entry.file());
		assertTrue(entry.complete(), "Hash und Version stehen im Eintrag - er ist fertig");
	}

	/**
	 * A mod of the launcher cache that the official pack names, solved by its file name.
	 *
	 * <p>The launcher delivers the file of the pack exactly as the pack names it - the
	 * file name is the proof. The entry is finished: address and file name of the pack,
	 * no hash of this one instance and no version.</p>
	 */
	@Test
	void aPackModIsFinishedByItsFileName() {
		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0+mc26.3", "b".repeat(64), "sodium-WpLMZKBh.jar");
		List<OfficialPack.Entry> pack = List.of(new OfficialPack.Entry("sodium", "Sodium",
				"https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar",
				"sodium-WpLMZKBh.jar"));

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium), List.of(),
				Set.of(), pack);

		assertEquals(1, entries.size());

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("sodium", entry.id());
		assertEquals("", entry.sha256(), "der Hash dieser einen Baustufe gehoert nicht in die Allowlist");
		assertEquals("", entry.version());
		assertEquals("sodium-WpLMZKBh.jar", entry.target());
		assertEquals("https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar",
				entry.url());
		assertEquals("launcher", entry.owner());
		assertTrue(entry.complete(), "mit der Adresse des Packs ist der Eintrag fertig");
	}

	/**
	 * A pack mod whose file name differs is found by the id of the pack.
	 *
	 * <p>The mod in the cache can carry another file name than the pack. The id of
	 * the pack is the second proof - and the fabric id of the mod stays in the entry
	 * as the modId, because it does not match the id of the pack.</p>
	 */
	@Test
	void aPackModIsFoundByItsId() {
		ModPackCompare.LoadedMod voice = new ModPackCompare.LoadedMod("voicechat", "Simple Voice Chat",
				"2.6.0", "c".repeat(64), "voicechat-fabric-2.6.0.jar");
		List<OfficialPack.Entry> pack = List.of(new OfficialPack.Entry("simple-voice-chat",
				"Simple Voice Chat",
				"https://api.modrinth.com/maven/maven/modrinth/simple-voice-chat/OLnMVWXy/voicechat-OLnMVWXy.jar",
				"voicechat-OLnMVWXy.jar"));

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(voice), List.of(),
				Set.of(), pack);

		assertEquals(1, entries.size());

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("simple-voice-chat", entry.id(), "die ID des Packs");
		assertEquals("voicechat", entry.modId(), "die Fabric-ID der JAR bleibt benannt");
		assertEquals("voicechat-OLnMVWXy.jar", entry.target());
		assertTrue(entry.complete());
	}

	/**
	 * A pack mod is also found by its display name - the last proof.
	 */
	@Test
	void aPackModIsFoundByItsName() {
		ModPackCompare.LoadedMod kotlin = new ModPackCompare.LoadedMod("fabrickotlin",
				"Fabric Kotlin",
				"1.13.0", "d".repeat(64), "fabric-language-kotlin-1.13.0.jar");
		List<OfficialPack.Entry> pack = List.of(new OfficialPack.Entry("fabric-language-kotlin",
				"Fabric Kotlin",
				"https://maven.norisk.gg/repository/norisk-production/org/jetbrains/kotlin/fabric-language-kotlin/1.13.0/fabric-language-kotlin-1.13.0.jar",
				"fabric-language-kotlin-1.13.0.jar"));

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(kotlin), List.of(),
				Set.of(), pack);

		assertEquals(1, entries.size(), "ueber den Namen gefunden");
		assertTrue(entries.get(0).complete());
	}

	/**
	 * A mod that the official pack does not name stays pinned.
	 *
	 * <p>Report-and-continue: the administrator decides what it is. The pack must
	 * not swallow a mod that is not in it.</p>
	 */
	@Test
	void aModOutsideThePackStaysPinned() {
		ModPackCompare.LoadedMod own = new ModPackCompare.LoadedMod("myown", "My Own",
				"1.0.0", "e".repeat(64), "myown-1.0.0.jar");
		List<OfficialPack.Entry> pack = List.of(new OfficialPack.Entry("sodium", "Sodium",
				"https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar",
				"sodium-WpLMZKBh.jar"));

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(own), List.of(),
				Set.of(), pack);

		assertEquals(1, entries.size());
		assertEquals("e".repeat(64), entries.get(0).sha256());
		assertTrue(entries.get(0).complete(), "Hash und Version stehen im Eintrag");
	}

	/**
	 * A mod whose file the official pack names is lifted - wherever it lies.
	 *
	 * <p>Frueher entschied der Ordner: eine Datei im Mods-Ordner des Spielers wurde nie
	 * zu einem Pack-Eintrag. Jetzt zaehlt nur, ob das Pack die Mod nennt: die Datei
	 * {@code sodium-WpLMZKBh.jar} ist die Datei des Packs, also bekommt sie den
	 * Eintrag des Packs - mit Adresse und ohne Hash dieser Instanz. Die Pruefung
	 * vergleicht ohnehin jede Datei, egal in welchem Ordner sie liegt.</p>
	 */
	@Test
	void aModWithTheFileNameOfThePackIsLiftedWhereverItLies() {
		ModPackCompare.LoadedMod own = instanceMod("sodium", "Sodium", "0.6.1", "f".repeat(64),
				"sodium-WpLMZKBh.jar");
		List<OfficialPack.Entry> pack = List.of(new OfficialPack.Entry("sodium", "Sodium",
				"https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar",
				"sodium-WpLMZKBh.jar"));

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(own), List.of(), Set.of(),
				pack);

		assertEquals(1, entries.size());
		assertEquals("launcher", entries.get(0).owner(), "der Eintrag kommt aus dem offiziellen Pack");
		assertEquals("", entries.get(0).sha256(), "der Hash dieser Instanz gehoert nicht in den Eintrag");
		assertEquals("https://api.modrinth.com/maven/maven/modrinth/sodium/WpLMZKBh/sodium-WpLMZKBh.jar",
				entries.get(0).url());
		assertTrue(entries.get(0).complete());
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
	 * <p>It must say that the jar does not belong into the repository of the mod pack,
	 * and what the administrator has to check: whether it is his own mod from the
	 * {{@code .noriskpack}}, a mod of the official pack, or a mod that only a
	 * player fetched.</p>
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
		assertTrue(hint.contains("offiziellen Packs"),
				"der Hinweis nennt die Mod des offiziellen Packs: " + hint);
		assertTrue(hint.contains("loesche den Eintrag"),
				"der Hinweis sagt, dass der Eintrag zu loeschen sein kann: " + hint);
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
				"0.6.0", "b".repeat(64), "sodium.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(sodium),
				List.of(mini, standalone));

		assertEquals(3, entries.size(), "die beiden Nightly-Packs bleiben stehen - und die "
				+ "laufende Sodium aus dem Cache des Launchers kommt festgenagelt dazu, "
				+ "weil die Allowlist sie noch nicht nennt");

		assertEquals("nrc-mini", entries.get(0).id());
		assertEquals("nrc-standalone", entries.get(1).id());
		assertEquals("sodium", entries.get(2).id());
		// Die laufende Sodium wird aus dieser Instanz festgenagelt - der Ordner,
		// aus dem sie kommt, entscheidet nichts mehr. Der Eintrag ist fertig
		// (Hash und Version stehen drin); der Hinweis sagt dem Administrator,
		// was er zu pruefen hat.
		assertEquals("player", entries.get(2).owner());
		assertTrue(entries.get(2).complete(), "Hash und Version der Instanz stehen im Eintrag");
		assertEquals("https://example.invalid/nrc-mini.jar", entries.get(0).url(),
				"die Adresse der Nightly-Packs bleibt stehen");
	}

	@Test
	void aModThatIsNamedAlreadyIsNotWrittenTwice() {
		ScConfig.AllowedEntry sodium = new ScConfig.AllowedEntry("Sodium", "sodium", null, null,
				"", null, "sodium.jar", "https://example.invalid/sodium.jar", "launcher");

		ModPackCompare.LoadedMod loaded = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0", "c".repeat(64), "sodium.jar");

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
				"0.6.0", "d".repeat(64), "sodium-0.6.0.jar");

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
				"0.6.0", "e".repeat(64), "sodium-WpLMZKBh.jar");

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

	/**
	 * A jar of the instance that the loader did not load.
	 *
	 * <p>It lies in the mods folder and belongs to the instance, even though it does
	 * not run right now - the draft of the whole instance names it, and the hint says
	 * that it is not loaded, so that the administrator decides whether it may be used.</p>
	 */
	@Test
	void aJarThatIsNotLoadedGetsAnEntryWithAWarning() {
		ModPackCompare.LoadedMod asleep = new ModPackCompare.LoadedMod("waypoints2", "Waypoints 2",
				"2.0.0", "e".repeat(64), "waypoints2-2.0.0.jar", false);

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(asleep), List.of());

		assertEquals(1, entries.size(), "die JAR der Instanz wird eingetragen, auch ohne Laden");
		assertFalse(entries.get(0).loaded());
		assertTrue(entries.get(0).hint().contains("nicht geladen"),
				"der Hinweis sagt, dass sie nicht laeuft: " + entries.get(0).hint());
	}

	/**
	 * The {@code .noriskpack} of the administrator is the proof for the owner.
	 *
	 * <p>A mod whose file the pack names under {@code overrides/mods/} is delivered by
	 * the launcher - the entry is a finished launcher entry, pinned with hash and
	 * version, exactly as the script writes it. Without the pack the same file would
	 * stay a player entry.</p>
	 */
	@Test
	void aModOfTheNoriskpackIsALauncherMod() {
		ModPackCompare.LoadedMod own = instanceMod("waypoints", "Waypoints", "1.2.3",
				"a".repeat(64), "waypoints-1.2.3.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(List.of(own), List.of(),
				java.util.Set.of("waypoints-1.2.3.jar"));

		assertEquals(1, entries.size());

		AllowlistWriter.Entry entry = entries.get(0);

		assertEquals("launcher", entry.owner(), "die .noriskpack belegt den Launcher");
		assertEquals("a".repeat(64), entry.sha256());
		assertEquals("", entry.file());
		assertTrue(entry.complete(), "der Eintrag ist fertig - er braucht keine Adresse");
		assertTrue(entry.hint().contains(".noriskpack"), "der Hinweis nennt die .noriskpack");
	}

	/**
	 * A mod without a hash cannot be pinned.
	 *
	 * <p>An entry without a SHA-256 would allow every file of that name. The mod gets
	 * no entry and stands in the skipped list with the reason - visible instead of
	 * silently allowed.</p>
	 */
	@Test
	void aModWithoutAHashIsSkippedWithAReason() {
		ModPackCompare.LoadedMod unreadable = instanceMod("broken", "Broken", "1.0.0", "",
				"broken-1.0.0.jar");

		assertTrue(AllowlistWriter.entries(List.of(unreadable), List.of()).isEmpty(),
				"ohne Hash kein Eintrag");

		List<AllowlistWriter.Skipped> skipped = AllowlistWriter.skipped(List.of(unreadable),
				List.of());

		assertEquals(1, skipped.size());
		assertTrue(skipped.get(0).reason().contains("SHA-256"),
				"der Grund nennt den Hash: " + skipped.get(0).reason());
	}

	/**
	 * A jar without a mod id cannot be pinned either.
	 *
	 * <p>That is a jar without a {@code fabric.mod.json} (or without an id in it) -
	 * the instance scan hands it over with an empty id, and the draft must not invent
	 * an entry for it.</p>
	 */
	@Test
	void aJarWithoutAModIdIsSkippedWithAReason() {
		ModPackCompare.LoadedMod nameless = instanceMod("", "some-library.jar", "", "a".repeat(64),
				"some-library.jar");

		// Die Allowlist enthaelt einen Eintrag ohne modId: eine leere ID darf
		// darauf nicht als "schon benannt" passen - sonst faellt die JAR aus
		// der Liste der nicht eingetragenen heraus, ohne eingetragen zu sein.
		ScConfig.AllowedEntry sodium = new ScConfig.AllowedEntry("Sodium", "sodium", "", "",
				"", "", "sodium.jar", "https://example.invalid/sodium.jar", "launcher", false);

		List<AllowlistWriter.Skipped> skipped = AllowlistWriter.skipped(List.of(nameless),
				List.of(sodium));

		assertEquals(1, skipped.size());
		assertTrue(skipped.get(0).reason().contains("Mod-ID"),
				"der Grund nennt die fehlende ID: " + skipped.get(0).reason());
	}

	/**
	 * The new entries are sorted and written down once.
	 *
	 * <p>Der Entwurf muss bei jedem Lauf gleich aussehen - sonst kann der
	 * Administrator den Unterschied nicht pruefen. Und dieselbe Mod kommt nur
	 * einmal vor, auch wenn der Loader sie zweimal meldet.</p>
	 */
	@Test
	void theNewEntriesAreSortedAndNotDuplicated() {
		ModPackCompare.LoadedMod zeta = instanceMod("zeta", "Zeta", "1.0", "a".repeat(64),
				"zeta.jar");
		ModPackCompare.LoadedMod alpha = instanceMod("alpha", "Alpha", "1.0", "b".repeat(64),
				"alpha.jar");

		List<AllowlistWriter.Entry> entries = AllowlistWriter.entries(
				List.of(zeta, alpha, zeta), List.of());

		assertEquals(2, entries.size(), "dieselbe Mod kommt nicht doppelt vor");
		assertEquals("Alpha", entries.get(0).name());
		assertEquals("Zeta", entries.get(1).name());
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
	 * An entry that stands in the allow list stays in the draft exactly as written.
	 *
	 * <p>Also its {@code file}: the check does not fetch files any more, so a named
	 * file is documentation and harms no one. The draft must not change an entry
	 * behind the back of the administrator - what stands there was decided when the
	 * allow list was written.</p>
	 */
	@Test
	void anExistingEntryStaysInTheDraftAsWritten() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null,
				"c".repeat(64), "0.6.0", "files/mods/sodium.jar", "sodium.jar",
				"https://example.invalid/sodium.jar", "launcher");

		ScConfig.AllowedEntry player = new ScConfig.AllowedEntry("Hack", "hack", null,
				"d".repeat(64), "1.0.0", "files/mods/hack.jar", "hack.jar", null, "player");

		String text = AllowlistWriter.toJson(
				AllowlistWriter.entries(List.of(), List.of(launcher, player)));

		assertTrue(text.contains("\"file\": \"files/mods/sodium.jar\""),
				"die Datei der Sodium bleibt im Entwurf: " + text);
		assertTrue(text.contains("\"file\": \"files/mods/hack.jar\""),
				"die Datei der anderen Mod bleibt im Entwurf: " + text);
		assertTrue(text.contains("\"owner\": \"launcher\""),
				"der Besitzer der Sodium bleibt im Entwurf: " + text);
	}
}
