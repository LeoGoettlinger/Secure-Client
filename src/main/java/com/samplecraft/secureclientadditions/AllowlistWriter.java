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
 *       official pack.</li>
 *   <li><strong>An own mod of the administrator is pinned.</strong> It comes out of the
 *       {@code .noriskpack} and the launcher delivers it, so the client must not install
 *       it a second time. The entry gets the hash and the version of the jar - and it
 *       must not name a file in the repository of the mod pack. <strong>The owner is
 *       not guessed.</strong> The path cannot tell the own mods of the administrator
 *       from the mods of the players - and an owner of the launcher is a protection that
 *       never blocks and never reports. The entry therefore names the player as the
 *       owner and the hint says what the administrator has to check. The generator
 *       {@code scripts/generate_allowlist.py --noriskpack} has the
 *       {@code .noriskpack} and can write the owner that is proven.</li>
 *   <li><strong>A mod that the launcher only fetched is not written down at all.</strong>
 *       The official launcher keeps the mods of the official pack in its mod cache - and
 *       it keeps the mods that the player installs with the built-in mod downloader in the
 *       very same cache. A mod of the second kind is not a mod of the mod pack. Writing
 *       it into the allow list would allow it for every player - and the allow list is
 *       the permission list of the mod pack.</li>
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
	 */
	public record Entry(String id, String name, String version, String sha256, String target,
			String file, String url, String owner, String modId, boolean versionFromJar, boolean complete) {
		/** What the administrator has to do with this entry. */
		public String hint() {
			if (OWNER_LAUNCHER.equals(owner)) {
				if (url != null && !url.isBlank()) {
					// Die Adresse ist bekannt - die Mod kommt aus dem offiziellen Pack.
					return "";
				}

				if (sha256 != null && !sha256.isBlank()) {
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
			// .noriskpack ist oder eine Mod des Spielers. Der Generator mit
			// --noriskpack kann das - der Entwurf hier kann es nicht.
			return "Diese Mod liegt im Mods-Ordner der Instanz. Ist es deine eigene Mod "
					+ "aus der .noriskpack, setze den Besitzer auf 'launcher' - dann "
					+ "liefert der Launcher sie und der Client fasst sie nicht an. Der "
					+ "Pfad kann das nicht unterscheiden; der Generator "
					+ "(scripts/generate_allowlist.py --noriskpack) kann es. Die JAR "
					+ "gehoert nicht ins ModPack-Repository - der Client installiert "
					+ "sie nicht, sonst laeuft die Mod zweimal im Spiel.";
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
	 * <p>Der Entwurf ist die Allowlist, wie sie ist, plus die Mods, die gerade laufen
	 * und die Allowlist noch nicht nennt. Die Reihenfolge der Allowlist bleibt
	 * erhalten, damit der Unterschied beim Einfuegen klein bleibt.</p>
	 *
	 * <p>Die Eintraege, die **nicht geladen** sind, bleiben auch stehen. Sie zu
	 * streichen waere ein Fehler: `nrc-mini` und `nrc-standalone` sind Alternativen zum
	 * Produktionspack und werden bei `norisk-prod` nie geladen. Wer den Entwurf einfuegt,
	 * wuerde sie sonst aus der Allowlist verlieren - und damit die Nightly-Packs.</p>
	 *
	 * @param mods the mods that are loaded
	 * @param allowList the entries of the allow list of the mod pack
	 * @return the entries of the new allow list
	 */
	public static List<Entry> entries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList) {
		List<Entry> entries = new ArrayList<>();

		for (ScConfig.AllowedEntry known : allowList == null
				? List.<ScConfig.AllowedEntry>of() : allowList) {
			entries.add(fromAllowList(known));
		}

		entries.addAll(newEntries(mods, allowList));

		return List.copyOf(entries);
	}

	/**
	 * The entries that the draft adds for the mods that the allow list does not name yet.
	 *
	 * @param mods the mods that are loaded
	 * @param allowList the entries of the allow list of the mod pack
	 * @return the new entries
	 */
	public static List<Entry> newEntries(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList) {
		List<Entry> entries = new ArrayList<>();

		for (ModPackCompare.LoadedMod mod : mods == null
				? List.<ModPackCompare.LoadedMod>of() : mods) {
			if (ArtefactRules.findEntry(allowList, mod.id(), mod.name(), mod.fileName()) != null) {
				// Die Mod steht schon in der Allowlist - ihr Eintrag bleibt unveraendert.
				continue;
			}

			Entry entry = fromLoadedMod(mod);

			if (entry != null) {
				entries.add(entry);
			}
		}

		return List.copyOf(entries);
	}

	/**
	 * The loaded mods that the draft does not write into the allow list.
	 *
	 * <p>Those are the mods that the launcher only fetched: the official launcher keeps
	 * them in its mod cache, together with the mods of the official pack. They are not
	 * mods of the mod pack, and writing them down would allow them for every player.</p>
	 *
	 * @param mods the mods that are loaded
	 * @param allowList the entries of the allow list of the mod pack
	 * @return the mods that were not written down
	 */
	public static List<Skipped> skipped(List<ModPackCompare.LoadedMod> mods,
			List<ScConfig.AllowedEntry> allowList) {
		List<Skipped> skipped = new ArrayList<>();

		for (ModPackCompare.LoadedMod mod : mods == null
				? List.<ModPackCompare.LoadedMod>of() : mods) {
			if (ArtefactRules.findEntry(allowList, mod.id(), mod.name(), mod.fileName()) != null) {
				continue;
			}

			if (fromLoadedMod(mod) != null) {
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
				true);

		return withCompleteness(entry);
	}

	/**
	 * Builds a new entry for a mod that the allow list does not name yet.
	 *
	 * <p>The mod lies in the mods folder of the instance. There are two kinds of files
	 * there: the own mods of the administrator - they come out of the
	 * {@code .noriskpack} and the launcher delivers them - and the mods that a player
	 * put there by hand. <strong>The path cannot tell the two apart.</strong> Only the
	 * {@code .noriskpack} says which is which.</p>
	 *
	 * <p>This class does not have the {@code .noriskpack}. It therefore does not name
	 * the launcher as the owner: that would be a guess, and a guess in this direction is
	 * the dangerous one. A file that the launcher owns is never touched - it is not
	 * blocked, not replaced and not restored - and a guess would hand that protection to
	 * every file that lies in the mods folder of the instance, including the ones of the
	 * players. The entry therefore names the player as the owner, which is what the path
	 * says, and the hint says what the administrator has to check.</p>
	 *
	 * <p>The generator {@code scripts/generate_allowlist.py} has the
	 * {@code .noriskpack} and can therefore write the owner that is proven - see its
	 * option {@code --noriskpack}.</p>
	 *
	 * <p><strong>The entry must not name a file in the mod pack repository.</strong> The
	 * client does not install a file of the launcher - it would end up twice in the game,
	 * and the game refuses to start with two copies of the same mod. The jar belongs into
	 * the {@code .noriskpack} of the administrator, not into the repository.</p>
	 *
	 * <p>A mod that the launcher only fetched is not a mod of the mod pack and gets no
	 * entry at all: the allow list is the permission list of the mod pack, and an entry
	 * for such a mod would allow it for every player.</p>
	 *
	 * @param mod the mod that is loaded
	 * @return the new entry, or {@code null} if the mod does not belong into the allow list
	 */
	private static Entry fromLoadedMod(ModPackCompare.LoadedMod mod) {
		if (mod.pathOwner() != ArtefactOwner.PLAYER) {
			return null;
		}

		if (SelfUpdate.namesThisMod(mod.id(), mod.name())) {
			// Die Mod selbst schreibt keinen Eintrag fuer sich: sie aktualisiert
			// sich aus dem Eintrag, den der Administrator selbst pflegt.
			return null;
		}

		String id = mod.id() == null || mod.id().isBlank() ? mod.name() : mod.id();
		String target = mod.fileName() == null ? "" : mod.fileName();
		String version = mod.version() == null ? "" : mod.version();

		return withCompleteness(new Entry(id, mod.name(), version,
				mod.sha256() == null ? "" : mod.sha256(),
				target, "", "", OWNER_PLAYER, "", !version.isBlank(), true));
	}

	/**
	 * Why a loaded mod does not get an entry in the allow list.
	 *
	 * @param mod the mod that is loaded
	 * @return the reason
	 */
	private static String reasonOf(ModPackCompare.LoadedMod mod) {
		if (SelfUpdate.namesThisMod(mod.id(), mod.name())) {
			return "Das ist die Mod selbst - sie aktualisiert sich aus ihrem eigenen Eintrag.";
		}

		if (mod.fromLauncher()) {
			return "Sie kommt aus dem Cache des Launchers und ist keine Mod des ModPacks - "
					+ "der Launcher hat sie nur geholt. Sie wird nicht eingetragen.";
		}

		return "Sie liegt nicht im Mods-Ordner der Instanz und ist keine Mod des ModPacks. "
				+ "Sie wird nicht eingetragen.";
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
				complete);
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
