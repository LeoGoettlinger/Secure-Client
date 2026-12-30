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
 *       names - they keep their entry. A mod that the allow list does not name yet
 *       gets a new entry: a mod of the official pack the finished entry with its
 *       address (see {@link OfficialPack}), every other mod pinned with the hash and
 *       the version of this instance. The draft must not silently drop a mod that is
 *       running in his game.</li>
 *   <li><strong>Every other mod of the instance is pinned.</strong> Where its file
 *       lies and who put it there does not matter - an entry allows exactly the file
 *       it names, nothing more. The entry gets the hash and the version of the jar -
 *       and it must not name a file in the repository of the mod pack: a mod file is
 *       never installed from the repository, the client only compares.</li>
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
 * </ul>
 *
 * <p>The class is pure: it builds the entries and the text of the file, and can therefore
 * be tested without a running game.</p>
 */
public final class AllowlistWriter {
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
	 * @param modId the fabric id, when it is different from the id of the pack
	 * @param versionFromJar whether the version was read from the jar of the mod
	 * @param complete whether the entry can be used as it is
	 * @param loaded whether the mod is loaded in the game right now - a jar of the
	 *     instance that the loader did not load gets its entry as well, and the hint
	 *     says so, because the administrator has to decide whether it may be used
	 * @param optional whether the file may be missing
	 */
	public record Entry(String id, String name, String version, String sha256, String target,
			String file, String url, String modId, boolean versionFromJar,
			boolean complete, boolean loaded, boolean optional) {
		/** An entry that is required - the form the builders use without the optionality. */
		public Entry(String id, String name, String version, String sha256, String target,
				String file, String url, String modId, boolean versionFromJar,
				boolean complete, boolean loaded) {
			this(id, name, version, sha256, target, file, url, modId, versionFromJar,
					complete, loaded, false);
		}

		/** What the administrator has to do with this entry. */
		public String hint() {
			String hint = hintOfEntry();

			if (loaded) {
				return hint;
			}

			// Die JAR liegt in der Instanz, laeuft aber nicht im Spiel. Der
			// Eintrag erlaubt sie trotzdem - also muss der Administrator sie
			// sehen und entscheiden, ob das so sein soll.
			String warning = "Diese Datei wird im Spiel gerade nicht geladen - sie liegt in der "
					+ "Instanz und steht deshalb im Entwurf, damit die Allowlist die "
					+ "ganze Instanz nennt. Bitte pruefen, ob sie erlaubt sein soll.";

			return hint.isEmpty() ? warning : warning + " " + hint;
		}

		/** The hint that belongs to the entry. */
		private String hintOfEntry() {
			if (file != null && !file.isBlank()) {
				return "Diese Datei gehoert dem ModPack: " + file + " - sie muss im Repository "
						+ "des ModPacks liegen.";
			}

			if ((sha256 == null || sha256.isBlank()) && (url == null || url.isBlank())) {
				// Ohne Hash und ohne Adresse erlaubt der Eintrag jede Datei
				// dieses Namens - das muss der Administrator sehen.
				return "Dieser Eintrag hat weder SHA-256 noch Adresse - er erlaubt jede "
						+ "Datei dieses Namens. Bitte pruefen, ob das so sein soll.";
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
		return entries(mods, allowList, List.of());
	}

	/**
	 * Builds the entries for the new allow list, with the resolved official pack.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the entries of the new allow list
	 */
	public static List<Entry> entries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, List<OfficialPack.Entry> officialPack) {
		List<Entry> entries = new ArrayList<>();

		for (ScConfig.AllowedEntry known : allowList == null
				? List.<ScConfig.AllowedEntry>of() : allowList) {
			if (known != null) {
				entries.add(fromAllowList(known));
			}
		}

		entries.addAll(newEntries(mods, allowList, officialPack));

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
		return newEntries(mods, allowList, List.of());
	}

	/**
	 * The entries that the draft adds, with the resolved official pack.
	 *
	 * <p>The new entries are sorted by name and written down only once: the loader can
	 * hand out the same mod twice (loaded from a jar that also lies in the mods folder
	 * of the instance), and a draft that changes its order from run to run cannot be
	 * reviewed - the administrator would see a different file every time.</p>
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the new entries
	 */
	public static List<Entry> newEntries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, List<OfficialPack.Entry> officialPack) {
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

			Entry entry = fromLoadedMod(mod, officialPack);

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
	 * (the game, the loader, the java runtime). Everything else gets an entry - a jar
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
		return skipped(mods, allowList, List.of());
	}

	/**
	 * The mods of the instance that the draft does not write into the allow list, with
	 * the resolved official pack.
	 *
	 * @param mods the mods of the instance, loaded or not
	 * @param allowList the entries of the allow list of the mod pack
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the mods that were not written down
	 */
	public static List<Skipped> skipped(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList, List<OfficialPack.Entry> officialPack) {
		List<Skipped> skipped = new ArrayList<>();

		for (ModPackCompare.LoadedMod mod : mods == null
				? List.<ModPackCompare.LoadedMod>of() : mods) {
			if (mod == null) {
				continue;
			}

			if (ArtefactRules.findEntry(allowList, mod.id(), mod.name(), mod.fileName()) != null) {
				continue;
			}

			if (fromLoadedMod(mod, officialPack) != null) {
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

		Entry entry = new Entry(
				id,
				known.name(),
				version,
				sha256,
				known.target() == null ? "" : known.target(),
				known.file() == null ? "" : known.file(),
				url,
				known.modId() == null ? "" : known.modId(),
				// The marker is taken as it is written in the allow list. The checker only
				// accepts a version that was read from the jar - but the administrator
				// decides what his file says, not the draft.
				known.versionFromJar(),
				true,
				// Ein Eintrag, der schon steht, ist nicht "die nicht geladene JAR
				// aus der Instanz" - der Hinweis auf das Nicht-Geladensein gehoert
				// nur zu den neuen Eintraegen.
				true,
				known.optional());

		return withCompleteness(entry);
	}

	/**
	 * Builds a new entry for a mod that the allow list does not name yet.
	 *
	 * <p><strong>Every mod of the instance gets an entry</strong> - the loaded ones
	 * and the jars that lie in the instance without being loaded. Where the file lies
	 * and who put it there does not matter:</p>
	 *
	 * <ul>
	 *   <li>A mod that the resolved official pack names is an official mod: its entry
	 *       carries the address and the file name of the pack, no hash and no version -
	 *       the entry the script writes for it, finished. The match runs over the file
	 *       name first (the launcher delivers exactly that file), then over the id of
	 *       the pack, then over the display name.</li>
	 *   <li>Every other mod is pinned with the hash and the version of this instance.
	 *       It is running in the game of the administrator - leaving it out would
	 *       make the draft incomplete.</li>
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
	 * @param officialPack the resolved mods of the official pack for this game
	 * @return the new entry, or {@code null} if the mod does not belong into the allow list
	 *     or cannot be pinned
	 */
	private static Entry fromLoadedMod(ModPackCompare.LoadedMod mod,
			List<OfficialPack.Entry> officialPack) {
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

		if (ArtefactRules.isPartOfTheInstallation(id)) {
			// Das Spiel selbst, der Loader und die Java-Laufzeit stehen nie in
			// der Allowlist - sie sind keine Mod der Instanz.
			return null;
		}

		OfficialPack.Entry official = findOfficial(officialPack, mod);

		if (official != null) {
			// Die Mod gehoert zum offiziellen Pack: die Adresse kennt das Pack, der
			// Hash dieser einen Baustufe wuerde bei jedem anderen Spieler eine
			// Meldung erzeugen. Der Eintrag ist fertig - er braucht keine Datei und
			// keinen Hash, der Launcher liefert die Mod selbst. Wo die Datei der
			// Instanz liegt, entscheidet nichts mehr: das Pack nennt die Mod, also
			// bekommt sie den Eintrag des Packs.
			String name = mod.name() == null || mod.name().isBlank() ? official.name()
					: mod.name();
			String modId = official.id() == null || official.id().isBlank()
					|| official.id().equalsIgnoreCase(id) ? "" : id;

			return new Entry(official.id(), name, "", "", official.target(), "", official.url(),
					modId, false, true, mod.loaded());
		}

		if (mod.sha256() == null || mod.sha256().isBlank()) {
			// Ohne Dateiname und Hash ist der Eintrag kein Beweis, sondern eine
			// Erlaubnis fuer jeden gleichnamigen File. Die Mod bleibt in der
			// Liste der nicht eingetragenen - sichtbar statt still erlaubt.
			return null;
		}

		// Das offizielle Pack kennt die Mod nicht: sie wird mit dem Hash dieser
		// Instanz festgenagelt. Woher die Datei kommt, entscheidet nichts -
		// der Eintrag erlaubt genau diese Datei, fuer jeden Spieler.
		String version = mod.version() == null ? "" : mod.version();

		return new Entry(id, mod.name(), version, mod.sha256(), target, "", "", "",
				!version.isBlank(), true, mod.loaded());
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
		if (officialPack == null || officialPack.isEmpty()) {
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

		if (ArtefactRules.isPartOfTheInstallation(mod.id())) {
			return "Sie gehoert zur Installation (Spiel, Loader oder Java-Laufzeit) und muss "
					+ "nicht in der Allowlist stehen. Sie wird nicht eingetragen.";
		}

		return "Sie konnte nicht eingetragen werden. Sie wird nicht eingetragen.";
	}

	/**
	 * Says whether the entry can be used as it is.
	 *
	 * <p>An entry that has neither a hash nor an address nor a file is not finished:
	 * it would allow every file of that name.</p>
	 *
	 * @param entry the entry
	 * @return the entry with the right value of {@code complete}
	 */
	private static Entry withCompleteness(Entry entry) {
		boolean complete = true;

		if ((entry.sha256() == null || entry.sha256().isBlank())
				&& (entry.url() == null || entry.url().isBlank())
				&& (entry.file() == null || entry.file().isBlank())) {
			complete = false;
		}

		return new Entry(entry.id(), entry.name(), entry.version(), entry.sha256(), entry.target(),
				entry.file(), entry.url(), entry.modId(), entry.versionFromJar(),
				complete && entry.complete(), entry.loaded(), entry.optional());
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
		put(object, "modId", entry.modId());

		put(object, "file", entry.file());

		if (entry.optional()) {
			object.addProperty("optional", true);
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
