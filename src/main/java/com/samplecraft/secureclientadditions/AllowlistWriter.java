package com.samplecraft.secureclientadditions;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Builds the entries of an allow list from the mods that are loaded in the game.
 *
 * <p>The administrator of a mod pack has to name every mod that the players may use. The
 * official pack is known - its mods have an address in the repository of the launcher. The
 * own mods of the administrator are not known: they are in the instance of the
 * administrator and nowhere else. This class turns the mods of a running game into the
 * entries of an allow list, so that the administrator does not have to type them.</p>
 *
 * <p>Two rules matter:</p>
 *
 * <ul>
 *   <li><strong>A mod that is already named keeps its entry.</strong> The hash of an entry
 *       is the proof that the file was not exchanged. An entry that is built anew from a
 *       running game would accept a file that somebody has exchanged - the proof would be
 *       built from the cheat itself. So the entries of the allow list are never
 *       overwritten, only the unknown mods get a new entry.</li>
 *   <li><strong>A mod of the launcher gets no hash and no version.</strong> The launcher
 *       delivers them in a different build for every loader and every version of the game.
 *       A hash from one build would be a complaint at every player - and a version from
 *       the jar of the launcher is a build number that the client would compare with a
 *       different one. The address of such a mod has to come from the official pack.</li>
 * </ul>
 *
 * <p>The class is pure: it builds the entries and the text of the file, and can therefore
 * be tested without a running game.</p>
 */
public final class AllowlistWriter {
	/** The owner of a file that the launcher of the player delivers. */
	private static final String OWNER_LAUNCHER = "launcher";

	/**
	 * One entry of an allow list.
	 *
	 * @param id the id of the mod
	 * @param name the display name of the mod
	 * @param version the version of the mod
	 * @param sha256 the hash of the file
	 * @param target the name of the file in the game directory
	 * @param url the address the mod is downloaded from
	 * @param owner who is in charge of the file
	 * @param modId the fabric id, when it is different from the id of the pack
	 * @param versionFromJar whether the version was read from the jar of the mod
	 * @param complete whether the entry can be used as it is
	 */
	public record Entry(String id, String name, String version, String sha256, String target,
			String url, String owner, String modId, boolean versionFromJar, boolean complete) {
		/** What the administrator has to do with this entry. */
		public String hint() {
			if (complete) {
				return "";
			}

			return "Diese Mod kommt aus dem Cache des Launchers. Ihre Adresse fehlt - bitte aus "
					+ "dem offiziellen Pack uebernehmen und in der Prompt.md eintragen.";
		}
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

		for (ModPackCompare.LoadedMod mod : mods == null ? List.<ModPackCompare.LoadedMod>of() : mods) {
			ScConfig.AllowedEntry known = ArtefactRules.findEntry(allowList, mod.id(), mod.name(),
					mod.fileName());

			if (known != null) {
				// Die Mod steht schon in der Allowlist - ihr Eintrag bleibt unveraendert.
				continue;
			}

			entries.add(fromLoadedMod(mod));
		}

		return List.copyOf(entries);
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

		return new Entry(
				id,
				known.name(),
				version,
				known.sha256() == null ? "" : known.sha256(),
				known.target() == null ? "" : known.target(),
				known.url() == null ? "" : known.url(),
				known.owner() == null || known.owner().isBlank() ? OWNER_LAUNCHER : known.owner(),
				known.modId() == null ? "" : known.modId(),
				// The checker only accepts a version that was read from the jar. The
				// version of the official pack is empty, the own mods carry their
				// version from the jar.
				!version.isBlank(),
				true);
	}

	/**
	 * Builds a new entry for a mod that the allow list does not name yet.
	 *
	 * <p>A mod of the player - one that lies in the mods folder of the instance - is pinned
	 * with its hash and its version: it is the mod of the administrator and it should only
	 * exist in this one version.</p>
	 *
	 * <p>A mod of the launcher gets neither a hash nor a version. Its address is not known
	 * here, and the launcher delivers it in a different build for every player.</p>
	 */
	private static Entry fromLoadedMod(ModPackCompare.LoadedMod mod) {
		String id = mod.id() == null || mod.id().isBlank() ? mod.name() : mod.id();
		String target = mod.fileName() == null ? "" : mod.fileName();

		if (mod.launcherOwned()) {
			return new Entry(id, mod.name(), "", "", target, "", OWNER_LAUNCHER, "", false, false);
		}

		String version = mod.version() == null ? "" : mod.version();

		return new Entry(id, mod.name(), version,
				mod.sha256() == null ? "" : mod.sha256(),
				target, "", OWNER_LAUNCHER, "", !version.isBlank(), true);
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
