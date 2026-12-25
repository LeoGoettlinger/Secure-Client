package com.samplecraft.secureclientadditions;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.SelfUpdate;

/**
 * Builds the entries of an allow list from the mods that are loaded in the game.
 *
 * <p>The administrator of a mod pack has to name every mod that the players may use. The
 * official pack is known - its mods have an address in the repository of the launcher. The
 * own mods of the administrator are not known: they are in the instance of the
 * administrator and nowhere else. This class turns the mods of a running game into the
 * entries of an allow list, so that the administrator does not have to type them.</p>
 *
 * <p>Three rules matter:</p>
 *
 * <ul>
 *   <li><strong>A mod that is already named keeps its entry.</strong> The hash of an entry
 *       is the proof that the file was not exchanged. An entry that is built anew from a
 *       running game would accept a file that somebody has exchanged - the proof would be
 *       built from the cheat itself. So the entries of the allow list are never
 *       overwritten, only the unknown mods get a new entry.</li>
 *   <li><strong>A mod of the official pack gets no hash and no version.</strong> The
 *       launcher delivers them in a different build for every loader and every version of
 *       the game. A hash from one build would be a complaint at every player - and a
 *       version from the jar of the launcher is a build number that the client would
 *       compare with a different one. The address of such a mod has to come from the
 *       official pack. That is the rule for the entries that the allow list already
 *       names - they keep their entry. A mod of the launcher cache that the allow list
 *       does <em>not</em> name yet is pinned with the hash and the version of this
 *       instance and marked as not finished: the administrator has to decide whether it
 *       is an official mod (then the address replaces hash and version) or his own mod
 *       - and the draft must not silently drop a mod that is running in his game. When
 *       the official pack was resolved (see {@link OfficialPack}), that decision is
 *       already made for its mods: a mod of the official pack becomes a finished
 *       launcher entry with its address and without hash and version - exactly the
 *       entry the script writes for it.</li>
 *   <li><strong>An own mod of the administrator is pinned.</strong> It comes out of the
 *       {@code .noriskpack} and the launcher delivers it, so the client must not install
 *       it a second time. The entry gets the hash and the version of the jar - and it
 *       must not name a file in the repository of the mod pack. <strong>The owner is
 *       not guessed.</strong> The path cannot tell the own mods of the administrator
 *       from the mods of the players - and an owner of the launcher is a protection that
 *       never blocks and never reports. The entry therefore names the player as the
 *       owner and the hint says what the administrator has to check - unless the
 *       {@code .noriskpack} lies in the game directory: then its {@code overrides/mods/}
 *       prove the owner, and the entry is a finished launcher entry, the same proof
 *       {@code scripts/generate_allowlist.py --noriskpack} uses.</li>
 *   <li><strong>Every mod of the instance is written down - loaded or not.</strong>
 *       The draft is made in the instance of the administrator, and it is meant to turn
 *       that instance into the allow list. A jar that lies in the mods folders of the
 *       instance but is not loaded right now (another Minecraft version, another loader,
 *       a mod that was switched off) belongs to the instance just the same. It gets its
 *       entry, and the hint says that it is not loaded - the administrator decides
 *       whether it may be used. What cannot be pinned at all - no file, no hash, no id -
 *       is not written down and is named in the skipped list instead. An entry without
 *       a hash would allow every file of that name; a skipped mod at least stays
 *       visible.</li>
 *   <li><strong>The {@code .noriskpack} in the game directory is the proof.</strong>
 *       If the administrator puts the export of his profile into the game directory,
 *       the draft reads the file names of {@code overrides/mods/} from it - the same
 *       proof the script {@code generate_allowlist.py --noriskpack} uses. A mod whose
 *       file the pack names is delivered by the launcher and gets the owner
 *       {@code launcher} right away. Without the pack the path alone cannot tell the
 *       own mods of the administrator from the mods of a player, and the owner stays
 *       {@code player} with the hint to check.</li>
 * </ul>
 *
 * <p>The class is pure: it builds the entries and the text of the file, and can therefore
 * be tested without a running game.</p>
 */
public final class AllowlistWriter {
	/** The owner of a file that the launcher of the player delivers. */
	private static final String OWNER_LAUNCHER = "launcher";

	/** The owner of a file that the player himself put there. */
	private static final String OWNER_PLAYER = "player";

	/**
	 * One entry of an allow list.
	 *
	 * @param id the id of the mod
	 * @param name the display name of the mod
	 * @param version the version of the mod
	 * @param sha256 the hash of the file
	 * @param target the name of the file in the game directory
	 * @param file the path of the file in the mod pack repository
	 * @param url the address the mod is downloaded from
	 * @param owner who is in charge of the file
	 * @param modId the fabric id, when it is different from the id of the pack
	 * @param versionFromJar whether the version was read from the jar of the mod
	 * @param complete whether the entry can be used as it is
	 * @param loaded whether the mod is loaded in the game right now - a jar of the
	 *     instance that the loader did not load gets its entry as well, and the hint
	 *     says so, because the administrator has to decide whether it may be used
	 */
	public record Entry(String id, String name, String version, String sha256, String target,
			String file, String url, String owner, String modId, boolean versionFromJar,
			boolean complete, boolean loaded) {
		/** What the administrator has to do with this entry. */
		public String hint() {
			String hint = hintOfEntry();

			if (hint.isEmpty() || loaded) {
				return hint;
			}

			// Die JAR liegt in der Instanz, laeuft aber nicht im Spiel. Der
			// Eintrag erlaubt sie trotzdem - also muss der Administrator sie
			// sehen und entscheiden, ob das so sein soll.
			return "Diese Datei wird im Spiel gerade nicht geladen - sie liegt in der "
					+ "Instanz und steht deshalb im Entwurf, damit die Allowlist die "
					+ "ganze Instanz nennt. Bitte pruefen, ob sie erlaubt sein soll. "
					+ hint;
		}

		/** The hint that belongs to the owner of the entry. */
		private String hintOfEntry() {
			if (OWNER_LAUNCHER.equals(owner)) {
				if (url != null && !url.isBlank()) {
					// Die Adresse ist bekannt - die Mod kommt aus dem offiziellen Pack.
					return "";
				}

				if (sha256 != null && !sha256.isBlank()) {
					if (!complete) {
						// Die Mod kommt aus dem Cache des Launchers und steht noch
						// nicht in der Allowlist. Sie ist mit dem Hash dieser
						// Instanz festgenagelt - das ist der Zustand genau dieser
						// Instanz, nicht der aller Spieler.
						return "Diese Mod kommt aus dem Cache des Launchers und steht noch "
								+ "nicht in der Allowlist. Sie ist mit SHA-256 und Version "
								+ "aus dieser Instanz festgenagelt und damit fuer alle "
								+ "Spieler erlaubt. Bitte pruefen: Ist es eine eigene Mod "
								+ "aus der .noriskpack, bleibt der Eintrag so - die JAR "
								+ "gehoert nicht ins ModPack-Repository. Ist es eine Mod "
								+ "des offiziellen Packs, traegt hier die Adresse aus dem "
								+ "offiziellen Pack ein und entferne SHA-256 und Version - "
								+ "sonst meldet jede andere Baustufe einen Verstoss. Ist "
								+ "es eine Mod, die nur der Spieler geholt hat, loesche "
								+ "den Eintrag.";
					}

					// Die eigene Mod des Administrators. Sie kommt aus der .noriskpack
					// und wird vom Launcher geliefert - ihre JAR gehoert nicht in das
					// Repository des ModPacks, der Client installiert sie nicht.
					return "Diese Mod liefert der Launcher aus der .noriskpack des "
							+ "Administrators. Sie ist mit SHA-256 und Version festgenagelt. "
							+ "Ihre JAR gehoert nicht ins ModPack-Repository - der Client "
							+ "installiert sie nicht, sonst laeuft die Mod zweimal im Spiel.";
				}

				return "Diese Mod kommt aus dem offiziellen Pack. Ihre Adresse fehlt - bitte aus "
						+ "dem offiziellen Pack uebernehmen und in der Prompt.md eintragen.";
			}

			if (file != null && !file.isBlank()) {
				return "Diese Datei gehoert dem ModPack: " + file + " - sie muss im Repository "
						+ "des ModPacks liegen.";
			}

			if (OWNER_PLAYER.equals(owner) && sha256 != null && !sha256.isBlank()) {
				// Die Mod liegt im Mods-Ordner der Instanz. Der Pfad kann nicht
				// unterscheiden, ob das die eigene Mod des Administrators aus der
				// .noriskpack ist oder eine Mod des Spielers. Liegt die .noriskpack
				// im Spielverzeichnis, hat der Generator es schon getan - dann
				// stuende dieser Eintrag gar nicht hier. Sonst kann es der
				// Generator (scripts/generate_allowlist.py --noriskpack).
				return "Diese Mod liegt im Mods-Ordner der Instanz. Ist es deine eigene Mod "
						+ "aus der .noriskpack, setze den Besitzer auf 'launcher' - dann "
						+ "liefert der Launcher sie und der Client fasst sie nicht an. Der "
						+ "Pfad kann das nicht unterscheiden; der Generator "
						+ "(scripts/generate_allowlist.py --noriskpack) kann es, und der "
						+ "Entwurf auch, wenn die .noriskpack im Spielverzeichnis liegt. "
						+ "Die JAR gehoert nicht ins ModPack-Repository - der Client "
						+ "installiert sie nicht, sonst laeuft die Mod zweimal im Spiel.";
			}

			return "";
		}
	}

	/**
	 * A mod that is loaded, but that does not belong into the allow list.
	 *
	 * @param id the id of the mod
	 * @param name the display name of the mod
	 * @param reason why the mod was not written down
	 */
	public record Skipped(String id, String name, String reason) {
	}

	private AllowlistWriter() {
	}

	/**
	 * Builds the entries for the new allow list.
	 *
	 * <p>Der Entwurf ist die Allowlist, wie sie ist, plus die Mods der Instanz, die
	 * die Allowlist noch nicht nennt - die geladenen und die, deren JAR in der
	 * Instanz liegt. Die Reihenfolge der Allowlist bleibt erhalten, damit der
	 * Unterschied beim Einfuegen klein bleibt; die neuen Eintraege kommen sortiert
	 * dahinter, damit der Entwurf bei jedem Lauf gleich aussieht.</p>
	 *
	 * <p>Die Eintraege, die **nicht geladen** sind, bleiben auch stehen. Sie zu
	 * streichen waere ein Fehler: `nrc-mini` und `nrc-standalone` sind Alternativen zum
	 * Produktionspack und werden bei `norisk-prod` nie geladen. Wer den Entwurf einfuegt,
	 * wuerde sie sonst aus der Allowlist verlieren - und damit die Nightly-Packs.</p>
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @return the entries of the new allow list
	 */
	public static List<Entry> entries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList) {
		return entries(mods, allowList, java.util.Set.of());
	}

	/**
	 * Builds the entries for the new allow list, with the {@code .noriskpack} of the
	 * administrator as the proof for the owner of the own mods.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param noriskpackFiles the file names that the {@code .noriskpack} of the
	 *     administrator names under {@code overrides/mods/} - the mods the launcher
	 *     delivers. Empty when the pack is not known.
	 * @return the entries of the new allow list
	 */
	public static List<Entry> entries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, java.util.Set<String> noriskpackFiles) {
		return entries(mods, allowList, noriskpackFiles, List.of());
	}

	/**
	 * Builds the entries for the new allow list, with the {@code .noriskpack} of the
	 * administrator and the resolved official pack as the proofs for the owner.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param noriskpackFiles the file names that the {@code .noriskpack} names
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the entries of the new allow list
	 */
	public static List<Entry> entries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, java.util.Set<String> noriskpackFiles,
			List<OfficialPack.Entry> officialPack) {
		List<Entry> entries = new ArrayList<>();

		for (ScConfig.AllowedEntry known : allowList == null
				? List.<ScConfig.AllowedEntry>of() : allowList) {
			if (known != null) {
				entries.add(fromAllowList(known));
			}
		}

		entries.addAll(newEntries(mods, allowList, noriskpackFiles, officialPack));

		return List.copyOf(entries);
	}

	/**
	 * The entries that the draft adds for the mods that the allow list does not name yet.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @return the new entries
	 */
	public static List<Entry> newEntries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList) {
		return newEntries(mods, allowList, java.util.Set.of());
	}

	/**
	 * The entries that the draft adds for the mods that the allow list does not name yet,
	 * with the {@code .noriskpack} of the administrator as the proof for the owner.
	 *
	 * <p>The new entries are sorted by name and written down only once: the loader can
	 * hand out the same mod twice (loaded from a jar that also lies in the mods folder
	 * of the instance), and a draft that changes its order from run to run cannot be
	 * reviewed - the administrator would see a different file every time.</p>
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param noriskpackFiles the file names that the {@code .noriskpack} names
	 * @return the new entries
	 */
	public static List<Entry> newEntries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, java.util.Set<String> noriskpackFiles) {
		return newEntries(mods, allowList, noriskpackFiles, List.of());
	}

	/**
	 * The entries that the draft adds, with the resolved official pack as a proof for
	 * the owner of a mod of the launcher cache.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param noriskpackFiles the file names that the {@code .noriskpack} names
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the new entries
	 */
	public static List<Entry> newEntries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, java.util.Set<String> noriskpackFiles,
			List<OfficialPack.Entry> officialPack) {
		List<Entry> entries = new ArrayList<>();

		for (ModPackCompare.LoadedMod mod : mods == null
				? List.<ModPackCompare.LoadedMod>of() : mods) {
			if (mod == null) {
				continue;
			}

			if (ArtefactRules.findEntry(allowList, mod.id(), mod.name(), mod.fileName()) != null) {
				// Die Mod steht schon in der Allowlist - ihr Eintrag bleibt unveraendert.
				continue;
			}

			Entry entry = fromLoadedMod(mod, noriskpackFiles, officialPack);

			if (entry != null) {
				entries.add(entry);
			}
		}

		entries.sort(java.util.Comparator
				.comparing((Entry entry) -> entry.name() == null ? "" : entry.name()
						.toLowerCase(java.util.Locale.ROOT))
				.thenComparing(entry -> entry.id() == null ? "" : entry.id()
						.toLowerCase(java.util.Locale.ROOT))
				.thenComparing(entry -> entry.target() == null ? "" : entry.target()
						.toLowerCase(java.util.Locale.ROOT)));

		List<Entry> once = new ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();

		for (Entry entry : entries) {
			String key = (entry.id() == null ? "" : entry.id().toLowerCase(java.util.Locale.ROOT))
					+ "\n" + (entry.target() == null ? "" : entry.target()
						.toLowerCase(java.util.Locale.ROOT));

			if (seen.add(key)) {
				once.add(entry);
			}
		}

		return List.copyOf(once);
	}

	/**
	 * The mods of the instance that the draft does not write into the allow list.
	 *
	 * <p>Those are the mods that cannot be pinned: the mod itself, a mod without a
	 * file or without a hash, a mod without an id, and the mods of the installation
	 * (the game, the loader, the java runtime). Everything else gets an entry - a mod
	 * of the launcher cache as a pinned launcher entry that is not finished yet, a jar
	 * that is not loaded as an entry with the hint that it does not run. The skipped
	 * list is what is <em>not</em> in the draft, so that the administrator sees the
	 * whole instance and nothing silently disappears.</p>
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @return the mods that were not written down
	 */
	public static List<Skipped> skipped(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList) {
		return skipped(mods, allowList, java.util.Set.of());
	}

	/**
	 * The mods of the instance that the draft does not write into the allow list, with
	 * the {@code .noriskpack} of the administrator as the proof for the owner.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param noriskpackFiles the file names that the {@code .noriskpack} names
	 * @return the mods that were not written down
	 */
	public static List<Skipped> skipped(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, java.util.Set<String> noriskpackFiles) {
		return skipped(mods, allowList, noriskpackFiles, List.of());
	}

	/**
	 * The mods of the instance that the draft does not write into the allow list, with
	 * the resolved official pack as a proof for the owner.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param noriskpackFiles the file names that the {@code .noriskpack} names
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the mods that were not written down
	 */
	public static List<Skipped> skipped(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, java.util.Set<String> noriskpackFiles,
			List<OfficialPack.Entry> officialPack) {
		List<Skipped> skipped = new ArrayList<>();

		for (ModPackCompare.LoadedMod mod : mods == null
				? List.<ModPackCompare.LoadedMod>of() : mods) {
			if (mod == null) {
				continue;
			}

			if (ArtefactRules.findEntry(allowList, mod.id(), mod.name(), mod.fileName()) != null) {
				continue;
			}

			if (fromLoadedMod(mod, noriskpackFiles, officialPack) != null) {
				continue;
			}

			skipped.add(new Skipped(mod.id(), mod.name(), reasonOf(mod)));
		}

		return List.copyOf(skipped);
	}

	/**
	 * Takes the entry of the allow list as it is.
	 *
	 * <p>The hash of the entry is the proof that the file was not exchanged. It must not be
	 * replaced by the hash of the file that happens to be installed right now.</p>
	 */
	private static Entry fromAllowList(ScConfig.AllowedEntry known) {
		String version = known.version() == null ? "" : known.version();
		String id = known.id() == null || known.id().isBlank() ? known.name() : known.id();
		String sha256 = known.sha256() == null ? "" : known.sha256();
		String url = known.url() == null ? "" : known.url();

		// Der Besitz bleibt, wie er dasteht. Ein Eintrag ohne Besitzer gehoert dem
		// ModPack - so liest der Client ihn. Wuerde der Entwurf hier den Launcher
		// eintragen, wuerde der Client die Datei nicht mehr installieren, nicht
		// mehr pruefen und nicht mehr sperren - der Entwurf wuerde die Rechte des
		// Eintrags aendern.
		String owner = known.owner() == null ? "" : known.owner();

		Entry entry = new Entry(
				id,
				known.name(),
				version,
				sha256,
				known.target() == null ? "" : known.target(),
				known.file() == null ? "" : known.file(),
				url,
				owner,
				known.modId() == null ? "" : known.modId(),
				// The marker is taken as it is written in the allow list. The checker only
				// accepts a version that was read from the jar - but the administrator
				// decides what his file says, not the draft.
				known.versionFromJar(),
				true,
				// Ein Eintrag, der schon steht, ist nicht "die nicht geladene JAR
				// aus der Instanz" - der Hinweis auf das Nicht-Geladensein gehoert
				// nur zu den neuen Eintraegen.
				true);

		return withCompleteness(entry);
	}

	/**
	 * Builds a new entry for a mod that the allow list does not name yet.
	 *
	 * <p><strong>Every mod of the instance gets an entry that can be pinned</strong> -
	 * the loaded ones and the jars that lie in the instance without being loaded. What
	 * decides the owner:</p>
	 *
	 * <ul>
	 *   <li>A file that the {@code .noriskpack} of the administrator names
	 *       ({@code overrides/mods/}) is delivered by the launcher - the owner is
	 *       {@code launcher}, proven by the pack, the same proof
	 *       {@code scripts/generate_allowlist.py --noriskpack} uses.</li>
	 *   <li>A mod that the resolved official pack names is an official mod: its entry
	 *       carries the address and the file name of the pack, no hash and no version -
	 *       the entry the script writes for it, finished. The match runs over the file
	 *       name first (the launcher delivers exactly that file), then over the id of
	 *       the pack, then over the display name.</li>
	 *   <li>A file of the launcher cache that neither the {@code .noriskpack} nor the
	 *       official pack names is pinned with the hash and the version of this instance
	 *       and marked as not finished. It is running in the game of the administrator -
	 *       leaving it out would make the draft incomplete, and the hint says what has
	 *       to be checked before the entry may stay.</li>
	 *   <li>A file in the mods folder of the instance belongs to the player as far as
	 *       the path can say - the owner is {@code player}, with the hint to check the
	 *       {@code .noriskpack}. Guessing {@code launcher} here would hand the
	 *       protection of the launcher (never blocked, never reported again) to every
	 *       file of the mods folder.</li>
	 *   <li>A file of the installation (the game, the loader, the java runtime) and a
	 *       file of the cache of this mod get no entry - they are not mods of the
	 *       instance. They are always allowed without being named.</li>
	 * </ul>
	 *
	 * <p><strong>An entry needs a file, a hash and an id.</strong> Without the hash the
	 * entry would allow every file of that name; without the target it could not name
	 * the file it allows. Such a mod gets no entry and stands in the skipped list with
	 * the reason - visible, instead of silently allowed.</p>
	 *
	 * <p><strong>The entry must not name a file in the mod pack repository.</strong> The
	 * client does not install a file of the launcher - it would end up twice in the
	 * game, and the game refuses to start with two copies of the same mod.</p>
	 *
	 * @param mod the mod of the instance
	 * @param noriskpackFiles the file names that the {@code .noriskpack} names
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the new entry, or {@code null} if the mod does not belong into the allow list
	 *     or cannot be pinned
	 */
	private static Entry fromLoadedMod(ModPackCompare.LoadedMod mod,
			java.util.Set<String> noriskpackFiles, List<OfficialPack.Entry> officialPack) {
		if (SelfUpdate.namesThisMod(mod.id(), mod.name())) {
			// Die Mod selbst schreibt keinen Eintrag fuer sich: sie aktualisiert
			// sich aus dem Eintrag, den der Administrator selbst pflegt.
			return null;
		}

		// Die ID ist die Fabric-ID der JAR. Ein Name aus dem Loader ist eine
		// Anzeigebezeichnung - eine JAR ohne fabric.mod.json hat gar keine ID,
		// und der Dateiname ist keine: ein Eintrag mit dem Dateinamen als ID
		// wuerde eine Bibliothek erlauben, die keine Mod ist.
		String id = mod.id() == null ? "" : mod.id();
		String target = mod.fileName() == null ? "" : mod.fileName();

		if (id.isBlank() || target.isBlank()) {
			return null;
		}

		boolean proven = noriskpackFiles != null && noriskpackFiles.contains(target);

		if (proven) {
			if (mod.sha256() == null || mod.sha256().isBlank()) {
				return null;
			}

			// Die .noriskpack nennt die Datei - der Launcher liefert sie. Der
			// Eintrag ist fertig, wie ihn auch das Skript schreibt.
			String version = mod.version() == null ? "" : mod.version();

			return new Entry(id, mod.name(), version, mod.sha256(), target, "", "",
					OWNER_LAUNCHER, "", !version.isBlank(), true, mod.loaded());
		}

		OfficialPack.Entry official = findOfficial(officialPack, mod);

		if (official != null && mod.pathOwner() == ArtefactOwner.LAUNCHER) {
			// Eine Mod des offiziellen Packs aus dem Cache des Launchers: die
			// Adresse kennt das Pack, der Hash dieser einen Baustufe wuerde bei
			// jedem anderen Spieler eine Meldung erzeugen. Der Eintrag ist fertig -
			// er braucht keine Datei und keinen Hash, der Launcher liefert die Mod
			// selbst.
			//
			// Eine Datei im Mods-Ordner des Spielers bleibt eine Spielerdatei,
			// auch wenn das Pack die Mod nennt - der Besitzer kommt vom Pfad.
			String name = mod.name() == null || mod.name().isBlank() ? official.name()
					: mod.name();
			String modId = official.id() == null || official.id().isBlank()
					|| official.id().equalsIgnoreCase(id) ? "" : id;

			return new Entry(official.id(), name, "", "", official.target(), "", official.url(),
					OWNER_LAUNCHER, modId, false, true, mod.loaded());
		}

		if (mod.sha256() == null || mod.sha256().isBlank()) {
			// Ohne Dateiname und Hash ist der Eintrag kein Beweis, sondern eine
			// Erlaubnis fuer jeden gleichnamigen File. Die Mod bleibt in der
			// Liste der nicht eingetragenen - sichtbar statt still erlaubt.
			return null;
		}

		String owner;
		boolean complete;

		if (mod.pathOwner() == ArtefactOwner.LAUNCHER) {
			// Aus dem Cache des Launchers, aber weder die .noriskpack noch das
			// offizielle Pack nennt die Mod. Festgenagelt aus dieser Instanz -
			// und als nicht fertig markiert, bis der Administrator sagt, was
			// sie ist.
			owner = OWNER_LAUNCHER;
			complete = false;
		} else if (mod.pathOwner() == ArtefactOwner.PLAYER) {
			owner = OWNER_PLAYER;
			complete = true;
		} else {
			// Installation (Spiel, Loader, Java-Laufzeit) und der Cache dieser
			// Mod selbst sind keine Mods der Instanz.
			return null;
		}

		String version = mod.version() == null ? "" : mod.version();

		return new Entry(id, mod.name(), version, mod.sha256(), target, "", "", owner, "",
				!version.isBlank(), complete, mod.loaded());
	}

	/**
	 * The entry of the resolved official pack that belongs to this mod.
	 *
	 * <p>The file name decides first: the launcher delivers the file of the pack
	 * exactly as the pack names it, for this Minecraft version and this loader. Then
	 * the id of the pack against the fabric id of the mod, then the display name -
	 * the pack and the mod do not always call a mod by the same name.</p>
	 *
	 * @param officialPack the resolved mods of the official pack
	 * @param mod the mod of the instance
	 * @return the entry of the pack, or {@code null} when the pack does not name the mod
	 */
	private static OfficialPack.Entry findOfficial(List<OfficialPack.Entry> officialPack,
			ModPackCompare.LoadedMod mod) {
		if (officialPack == null || officialPack.isEmpty()
				|| (mod.pathOwner() != null && mod.pathOwner() != ArtefactOwner.LAUNCHER
						&& mod.pathOwner() != ArtefactOwner.PLAYER)) {
			// Die Installation (Spiel, Loader, Java-Laufzeit) und der Cache dieser
			// Mod selbst sind keine Moduln der Instanz - ein Gleichname aus dem
			// offiziellen Pack macht sie nicht zu einem.
			return null;
		}

		for (OfficialPack.Entry entry : officialPack) {
			if (entry.target() != null && mod.fileName() != null
					&& entry.target().equalsIgnoreCase(mod.fileName())) {
				return entry;
			}
		}

		for (OfficialPack.Entry entry : officialPack) {
			if (entry.id() != null && mod.id() != null && entry.id().equalsIgnoreCase(mod.id())) {
				return entry;
			}
		}

		String wanted = ScConfig.normalize(mod.name() == null ? "" : mod.name());

		if (!wanted.isEmpty()) {
			for (OfficialPack.Entry entry : officialPack) {
				if (wanted.equals(ScConfig.normalize(entry.name() == null ? "" : entry.name()))) {
					return entry;
				}
			}
		}

		return null;
	}
	/**
	 * Why a mod of the instance does not get an entry in the allow list.
	 *
	 * @param mod the mod of the instance
	 * @return the reason
	 */
	private static String reasonOf(ModPackCompare.LoadedMod mod) {
		if (SelfUpdate.namesThisMod(mod.id(), mod.name())) {
			return "Das ist die Mod selbst - sie aktualisiert sich aus ihrem eigenen Eintrag.";
		}

		if (mod.id() == null || mod.id().isBlank()) {
			return "Sie hat keine Mod-ID - in ihrer JAR steht kein fabric.mod.json oder "
					+ "dort keine ID. Sie wird nicht eingetragen.";
		}

		if (mod.fileName() == null || mod.fileName().isBlank()
				|| mod.sha256() == null || mod.sha256().isBlank()) {
			return "Ihre Datei konnte nicht gelesen werden - ohne Dateiname und SHA-256 "
					+ "kann sie nicht eingetragen werden. Sie wird nicht eingetragen.";
		}

		if (mod.pathOwner() == ArtefactOwner.SECURE_CLIENT) {
			return "Sie liegt im Cache dieser Mod und ist keine Mod der Instanz. "
					+ "Sie wird nicht eingetragen.";
		}

		return "Sie gehoert zur Installation (Spiel, Loader oder Java-Laufzeit) und muss "
				+ "nicht in der Allowlist stehen. Sie wird nicht eingetragen.";
	}

	/**
	 * Says whether the entry can be used as it is.
	 *
	 * <p>A mod of the launcher that is neither pinned nor has an address is not finished:
	 * the address of a mod of the official pack comes from the official pack.</p>
	 *
	 * @param entry the entry
	 * @return the entry with the right value of {@code complete}
	 */
	private static Entry withCompleteness(Entry entry) {
		boolean complete = true;

		if (OWNER_LAUNCHER.equals(entry.owner())
				&& (entry.sha256() == null || entry.sha256().isBlank())
				&& (entry.url() == null || entry.url().isBlank())) {
			complete = false;
		}

		return new Entry(entry.id(), entry.name(), entry.version(), entry.sha256(), entry.target(),
				entry.file(), entry.url(), entry.owner(), entry.modId(), entry.versionFromJar(),
				complete && entry.complete(), entry.loaded());
	}

	/**
	 * The entries as the text of a JSON file.
	 *
	 * <p>The text is an array that can be pasted into the {@code mods} list of the allow
	 * list of the mod pack.</p>
	 *
	 * @param entries the entries
	 * @return the text
	 */
	public static String toJson(List<Entry> entries) {
		JsonArray array = new JsonArray();

		for (Entry entry : entries == null ? List.<Entry>of() : entries) {
			array.add(toJson(entry));
		}

		return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
				.toJson(array);
	}

	/** One entry as a JSON object. */
	private static JsonObject toJson(Entry entry) {
		JsonObject object = new JsonObject();

		put(object, "id", entry.id());
		put(object, "name", entry.name());
		put(object, "version", entry.version());
		put(object, "sha256", entry.sha256());
		put(object, "target", entry.target());
		put(object, "url", entry.url());
		put(object, "owner", entry.owner());
		put(object, "modId", entry.modId());

		// Der Client laedt eine Datei des Launchers und eine Datei des Spielers nicht.
		// Ein Eintrag, der trotzdem eine Datei im ModPack nennt, waere ein Fehler des
		// Administrators - der Entwurf schreibt sie nicht mit.
		if (!OWNER_LAUNCHER.equals(entry.owner()) && !OWNER_PLAYER.equals(entry.owner())) {
			put(object, "file", entry.file());
		}

		if (entry.versionFromJar() && entry.version() != null && !entry.version().isBlank()) {
			object.addProperty("versionFromJar", true);
		}

		return object;
	}

	/** Puts a value into a JSON object, if it is not empty. */
	private static void put(JsonObject object, String key, String value) {
		if (value == null || value.isBlank()) {
			return;
		}

		object.addProperty(key, value);
	}
}
