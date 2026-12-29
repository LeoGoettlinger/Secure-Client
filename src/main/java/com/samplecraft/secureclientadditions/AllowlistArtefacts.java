package com.samplecraft.secureclientadditions;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Builds the entries of the resource packs, of the shaders and of the injections for the
 * allow list.
 *
 * <p>The allow list of the mod pack has four lists: {@code mods}, {@code resourcePacks},
 * {@code shaders} and {@code agents}. The draft of the admin menu wrote only the mods -
 * the other three lists had to be written by hand. This class builds them the same way the
 * entries of the mods are built: the files of the player that are not in the allow list
 * yet are added, the files that are already named keep their entry.</p>
 *
 * <p>The rules of the lists are not the same:</p>
 *
 * <ul>
 * <li>The {@code resourcePacks} and the {@code shaders} are <b>positive lists</b>. An empty
 * list means that nothing of that kind is allowed at all. The draft therefore has to name
 * every pack and every shader of the player, or the client would block them.</li>
 * <li>The {@code agents} are the opposite: an empty list means that <b>no</b> injection is
 * allowed. An injection that is already running cannot be stopped - the game has to be
 * ended. The draft therefore names every injection, so that the administrator can decide
 * which of them may be used.</li>
 * </ul>
 *
 * <p>New resource packs and shaders become files of the mod pack: the entry names
 * {@code files/resourcepacks/<name>} or {@code files/shaders/<name>} and the client
 * delivers the file to every player - the administrator copies the file into the
 * repository, exactly as {@code scripts/generate_allowlist.py} does with an installed
 * instance. An injection cannot be delivered that way: its entry only allows the
 * file.</p>
 *
 * <p><strong>A file without a hash or without a file name gets no entry.</strong> Such
 * an entry would allow every file of that name - for an injection that means the
 * injection itself. Files that cannot be pinned are named in the skipped list instead
 * and stay forbidden.</p>
 *
 * <p>Nothing of the player is lost: the draft is only a proposal. The administrator copies
 * it into the mod pack repository.</p>
 *
 * <p><b>The draft must not lose anything either.</b> An entry that is already in the allow
 * list keeps every field it has - especially the {@code file} and the {@code url}. Without
 * them the client could not fetch the file of the mod pack any more, and a draft that
 * drops them would break the mod pack for every player.</p>
 */
public final class AllowlistArtefacts {
	/**
	 * The four lists of the allow list, with the name that the administrator knows.
	 *
	 * <p>Every list has two names: the key in the file and the name in the text of the
	 * warning. The administrator reads the second one, the file uses the first one.</p>
	 */
	private static final List<String[]> LISTS = List.of(
			new String[] { "mods", "Mods" },
			new String[] { "resourcePacks", "Resource Packs" },
			new String[] { "shaders", "Shader" },
			new String[] { "agents", "Injectionen" });

	/**
	 * One entry for a file that is not a mod.
	 *
	 * <p>The entry carries every field of an entry of the allow list, so that a known
	 * entry can be written back without losing anything.</p>
	 *
	 * @param name the name of the file
	 * @param id the id of the file
	 * @param modId the mod id, when the file belongs to a mod
	 * @param sha256 the hash of the file
	 * @param version the version of the file, when it is known
	 * @param target the name of the file in the game directory
	 * @param file the path of the file in the mod pack repository
	 * @param url the address of the file
	 * @param versionFromJar whether the version was read from the file itself
	 * @param optional whether the file may be missing
	 */
	public record Entry(String name, String id, String modId, String sha256, String version,
			String target, String file, String url, boolean versionFromJar,
			boolean optional) {
		/**
		 * An entry whose optionality is not named - the form the builders use for the
		 * required files.
		 */
		public Entry(String name, String id, String modId, String sha256, String version,
				String target, String file, String url,
				boolean versionFromJar) {
			this(name, id, modId, sha256, version, target, file, url, versionFromJar,
					false);
		}

		/** What the administrator has to do with this entry. */
		public String hint() {
			if (file != null && !file.isBlank()) {
				return "Diese Datei gehoert dem ModPack: " + file + " - sie muss im Repository "
						+ "des ModPacks liegen.";
			}

			return "Diese Datei wird nur verglichen - installiert ist sie erlaubt und muss "
					+ "passen, fehlt sie, ist das in Ordnung.";
		}
	}

	/** A file that was not written down, with the reason. */
	public record Skipped(String name, String reason) {
	}

	private AllowlistArtefacts() {
	}

	/**
	 * Builds the entries of the resource packs.
	 *
	 * @param packs the packs of the player, with their hash and their file name
	 * @param allowList the entries of the mod pack
	 * @return the entries of the new list
	 */
	public static List<Entry> resourcePacks(List<File> packs, List<ScConfig.AllowedEntry> allowList) {
		return entries(packs, allowList, "Resource Pack", "files/resourcepacks");
	}

	/**
	 * Builds the entries of the shaders.
	 *
	 * @param shaders the shaders of the player, with their hash and their file name
	 * @param allowList the entries of the mod pack
	 * @return the entries of the new list
	 */
	public static List<Entry> shaders(List<File> shaders, List<ScConfig.AllowedEntry> allowList) {
		return entries(shaders, allowList, "Shader", "files/shaders");
	}

	/**
	 * Builds the entries of the injections.
	 *
	 * @param agents the injections of the player, with their hash and their file name
	 * @param allowList the entries of the mod pack
	 * @return the entries of the new list
	 */
	public static List<Entry> agents(List<File> agents, List<ScConfig.AllowedEntry> allowList) {
		// Eine Injection liefert der Client nicht aus - sie laeuft bereits, wenn
		// das Spiel startet. Ihr Eintrag erlaubt sie nur.
		return entries(agents, allowList, "Injection", "");
	}

	/**
	 * Builds the entries of one list.
	 *
	 * <p>The entries that are already in the allow list stay as they are - they carry the
	 * path in the repository of the mod pack, and that path cannot be guessed from the
	 * game of the player. Only the files that are not named yet are added.</p>
	 *
	 * <p>A new file of a list with a repository folder ({@code files/resourcepacks} or
	 * {@code files/shaders}) becomes a file of the mod pack: the entry also names the
	 * file in the repository. A file without a repository folder (the injections)
	 * gets an entry that only allows the file.</p>
	 *
	 * <p>A file without a hash or without a file name gets no entry - see
	 * {@link #skipped(List, List)}. The one exception is the logging
	 * configuration option of the launcher: it has no file and gets an entry
	 * that names only the option. The new entries are sorted by name and written down
	 * once, so that the draft is the same at every run.</p>
	 *
	 * @param files the files of the player
	 * @param allowList the entries of the mod pack
	 * @param kind what the files are, for the message
	 * @return the entries of the new list
	 */
	public static List<Entry> entries(List<File> files, List<ScConfig.AllowedEntry> allowList,
			String kind) {
		return entries(files, allowList, kind, "");
	}

	/**
	 * Builds the entries of one list, with the folder of the mod pack repository for
	 * the new entries.
	 *
	 * @param files the files of the player
	 * @param allowList the entries of the mod pack
	 * @param kind what the files are, for the message
	 * @param repoFolder the folder in the repository of the mod pack, or an empty
	 *     text when the file cannot be delivered (the injections)
	 * @return the entries of the new list
	 */
	public static List<Entry> entries(List<File> files, List<ScConfig.AllowedEntry> allowList,
			String kind, String repoFolder) {
		List<Entry> entries = new ArrayList<>();

		for (ScConfig.AllowedEntry known : allowList == null ? List.<ScConfig.AllowedEntry>of() : allowList) {
			if (known != null) {
				entries.add(fromAllowList(known));
			}
		}

		List<Entry> added = new ArrayList<>();

		for (File file : files == null ? List.<File>of() : files) {
			if (file == null || file.name() == null || file.name().isBlank()) {
				continue;
			}

			if (isNamed(allowList, file)) {
				// Die Datei steht schon in der Allowlist - ihr Eintrag bleibt
				// unveraendert. Sonst gaebe es sie zweimal.
				continue;
			}

			if (file.sha256() == null || file.sha256().isBlank()
					|| file.target() == null || file.target().isBlank()) {
				if (isLog4jConfiguration(file)) {
					// Die Konfigurationsoption des Launchers
					// (-Dlog4j2.configurationFile=...) hat keine Datei, die man
					// festnageln koennte. Ihr Eintrag nennt nur den Namen - er
					// erlaubt genau diese Option und nichts sonst.
					added.add(new Entry(file.name(), "", "", "", "", "", "", "", false));
				}

				// Sonst gilt: ohne Hash und Dateinamen wuerde der Eintrag jede
				// Datei dieses Namens erlauben - bei einer Injection die
				// Injection selbst. Die Datei steht in der Liste der nicht
				// eingetragenen.
				continue;
			}

			boolean deliverable = repoFolder != null && !repoFolder.isBlank();
			String path = deliverable ? repoFolder + "/" + file.target() : "";

			added.add(new Entry(file.name(), "", "", file.sha256(), "", file.target(), path, "",
					false));
		}

		added.sort(java.util.Comparator
				.comparing((Entry entry) -> entry.name() == null ? "" : entry.name()
						.toLowerCase(java.util.Locale.ROOT))
				.thenComparing(entry -> entry.target() == null ? "" : entry.target()
						.toLowerCase(java.util.Locale.ROOT)));

		java.util.Set<String> seen = new java.util.HashSet<>();

		for (Entry entry : added) {
			String key = (entry.name() == null ? "" : entry.name().toLowerCase(java.util.Locale.ROOT))
					+ "\n" + (entry.target() == null ? "" : entry.target()
						.toLowerCase(java.util.Locale.ROOT));

			if (seen.add(key)) {
				entries.add(entry);
			}
		}

		return entries;
	}

	/**
	 * The files that are present but are not written down, with the reason.
	 *
	 * <p>Those are the files that cannot be pinned: without a SHA-256 or without a
	 * file name an entry would allow every file of that name. A named file is never
	 * skipped - its entry stands in the allow list already, whatever it says. A file
	 * that gets an entry is not skipped either: this list is what the draft does
	 * <em>not</em> contain, so that the administrator sees the whole instance.</p>
	 *
	 * @param files the files of the player
	 * @param allowList the entries of the mod pack
	 * @return the files that were not written down
	 */
	public static List<Skipped> skipped(List<File> files, List<ScConfig.AllowedEntry> allowList) {
		List<Skipped> skipped = new ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();

		for (File file : files == null ? List.<File>of() : files) {
			if (file == null) {
				continue;
			}

			if (isNamed(allowList, file)) {
				continue;
			}

			boolean hash = file.sha256() != null && !file.sha256().isBlank();
			boolean target = file.target() != null && !file.target().isBlank();

			if (hash && target) {
				// Die Datei bekommt einen Eintrag - sie fehlt nicht im Entwurf.
				continue;
			}

			if (isLog4jConfiguration(file)) {
				// Bekommt einen Namens-Eintrag (siehe entries) - nicht uebersprungen.
				continue;
			}

			String name = file.name() != null && !file.name().isBlank() ? file.name()
					: (file.target() == null ? "?" : file.target());

			if (seen.add(name.toLowerCase(java.util.Locale.ROOT))) {
				skipped.add(new Skipped(name,
						"kein SHA-256 oder kein Dateiname - die Datei kann nicht eingetragen "
								+ "werden und bleibt nicht erlaubt"));
			}
		}

		return skipped;
	}

	/**
	 * The entries of one list as the text of a JSON file.
	 *
	 * @param entries the entries
	 * @return the text
	 */
	public static String toJson(List<Entry> entries) {
		JsonArray array = new JsonArray();

		for (Entry entry : entries == null ? List.<Entry>of() : entries) {
			array.add(toJson(entry));
		}

		return new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
				.toJson(array);
	}

	/**
	 * One entry as a JSON object.
	 *
	 * <p>Every field of the entry is written - der Entwurf darf nichts verlieren.</p>
	 *
	 * @param entry the entry
	 * @return the JSON object
	 */
	private static JsonObject toJson(Entry entry) {
		JsonObject object = new JsonObject();

		put(object, "id", entry.id());
		put(object, "name", entry.name());
		put(object, "modId", entry.modId());
		put(object, "sha256", entry.sha256());
		put(object, "version", entry.version());
		put(object, "target", entry.target());
		put(object, "url", entry.url());
		put(object, "file", entry.file());

		if (entry.optional()) {
			object.addProperty("optional", true);
		}

		if (entry.versionFromJar() && entry.version() != null && !entry.version().isBlank()) {
			object.addProperty("versionFromJar", true);
		}

		return object;
	}

	/**
	 * The whole draft of the allow list as the text of a JSON file.
	 *
	 * <p>The file has the shape of the allow list of the mod pack: the four lists
	 * {@code mods}, {@code resourcePacks}, {@code shaders} and {@code agents}. The
	 * administrator can paste it into the {@code allowlist.json} of the repository - the
	 * parts that are already there stay as they are, the draft only adds what is missing.</p>
	 *
	 * @param mods the entries of the mods
	 * @param resourcePacks the entries of the resource packs
	 * @param shaders the entries of the shaders
	 * @param agents the entries of the injections
	 * @return the text
	 */
	public static String toDraft(String mods, String resourcePacks, String shaders, String agents) {
		return toDraft(null, mods, resourcePacks, shaders, agents);
	}

	/**
	 * The whole draft of the allow list, based on the allow list that was read.
	 *
	 * <p>The draft is the allow list of the mod pack with the four lists replaced by
	 * the ones that the generator built. Everything else stays as it is: the comment of
	 * the file, the block list, the setting for the missing files and the setting for
	 * the players with a not allowed mod. Those are not lists of files - they are the
	 * rules of the mod pack, and the client cannot rebuild them.</p>
	 *
	 * <p>That is what makes the draft a complete {@code allowlist.json}: the
	 * administrator can paste it over the file in the repository without losing
	 * anything. Without the text of the allow list only the four lists can be built -
	 * and a paste would then throw away everything else.</p>
	 *
	 * @param allowlistText the allow list of the mod pack, as it was read
	 * @param mods the entries of the mods
	 * @param resourcePacks the entries of the resource packs
	 * @param shaders the entries of the shaders
	 * @param agents the entries of the injections
	 * @return the text
	 */
	public static String toDraft(String allowlistText, String mods, String resourcePacks,
			String shaders, String agents) {
		return build(allowlistText, mods, resourcePacks, shaders, agents).text();
	}

	/**
	 * The problems of the allow list of the mod pack.
	 *
	 * <p>Only the allow list itself is looked at - that is cheap, and the administrator
	 * can see the problems before he builds the draft.</p>
	 *
	 * @param allowlistText the allow list of the mod pack, as it was read
	 * @return the warnings, empty when the allow list is in order
	 */
	public static List<String> sourceProblems(String allowlistText) {
		JsonObject root = readObject(allowlistText);
		List<String> problems = new ArrayList<>();

		if (root == null) {
			problems.add("Die Allowlist des ModPacks konnte nicht gelesen werden - der Entwurf "
					+ "wuerde nur die vier Listen enthalten und alles andere verlieren. Bitte die "
					+ "Datei im Repository pruefen.");

			return problems;
		}

		problems.addAll(listProblems(root));

		return problems;
	}

	/**
	 * The problems of the draft.
	 *
	 * <p>They are the problems of the allow list of the mod pack and the problems of
	 * the four lists that the client built. The administrator has to see them: a draft
	 * that silently leaves out a part of the mod pack would take the mod pack apart
	 * when it is pasted into the repository.</p>
	 *
	 * @param allowlistText the allow list of the mod pack, as it was read
	 * @param mods the entries of the mods
	 * @param resourcePacks the entries of the resource packs
	 * @param shaders the entries of the shaders
	 * @param agents the entries of the injections
	 * @return the warnings, empty when everything is in order
	 */
	public static List<String> warnings(String allowlistText, String mods, String resourcePacks,
			String shaders, String agents) {
		return build(allowlistText, mods, resourcePacks, shaders, agents).warnings();
	}

	/**
	 * Builds the draft and says what is wrong with it.
	 *
	 * <p>A list of the allow list that is not a list stays as it is. The draft would
	 * otherwise replace it with an empty list, and the administrator would not see
	 * that something was left out - the list in the repository is broken and has to be
	 * repaired there.</p>
	 *
	 * @param allowlistText the allow list of the mod pack, as it was read
	 * @param mods the entries of the mods
	 * @param resourcePacks the entries of the resource packs
	 * @param shaders the entries of the shaders
	 * @param agents the entries of the injections
	 * @return the draft and its warnings
	 */
	private static Built build(String allowlistText, String mods, String resourcePacks,
			String shaders, String agents) {
		JsonObject root = object(allowlistText);
		List<String> warnings = new ArrayList<>(sourceProblems(allowlistText));

		replace(root, "mods", mods, warnings, "Mods");
		replace(root, "resourcePacks", resourcePacks, warnings, "Resource Packs");
		replace(root, "shaders", shaders, warnings, "Shader");
		replace(root, "agents", agents, warnings, "Injectionen");

		String text = new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
				.create().toJson(root);

		return new Built(text, warnings);
	}

	/**
	 * Puts a list into the draft.
	 *
	 * @param root the draft
	 * @param key the name of the list in the file
	 * @param list the entries of the list
	 * @param warnings the warnings of the draft
	 * @param name the name of the list for the administrator
	 */
	private static void replace(JsonObject root, String key, String list, List<String> warnings,
			String name) {
		JsonElement existing = root.get(key);

		if (existing != null && !existing.isJsonArray()) {
			// Die Liste in der Datei ist kaputt. Sie bleibt stehen - die Warnung
			// steht schon in den Problemen der Allowlist.
			return;
		}

		JsonArray parsed = readArray(list);

		if (parsed == null) {
			warnings.add("Die Liste der " + name + " konnte nicht erzeugt werden - sie ist im "
					+ "Entwurf leer. Bitte den Entwurf pruefen, bevor er eingefuegt wird.");

			parsed = new JsonArray();
		}

		root.add(key, parsed);
	}

	/**
	 * The problems of the four lists of an allow list.
	 *
	 * @param root the allow list
	 * @return the warnings, empty when the four lists are lists
	 */
	private static List<String> listProblems(JsonObject root) {
		List<String> problems = new ArrayList<>();

		for (String[] list : LISTS) {
			JsonElement value = root.get(list[0]);

			if (value != null && !value.isJsonArray()) {
				problems.add("Die Liste '" + list[1] + "' der Allowlist des ModPacks ist kaputt - "
						+ "der Entwurf laesst sie unveraendert stehen, damit nichts verloren geht. "
						+ "Bitte die Liste im Repository reparieren.");
			}
		}

		return problems;
	}

	/**
	 * The draft of the allow list and the warnings that belong to it.
	 *
	 * @param text the text of the draft
	 * @param warnings the warnings of the draft
	 */
	private record Built(String text, List<String> warnings) {
	}

	/**
	 * Reads the allow list of the mod pack as a JSON object.
	 *
	 * @param text the text of the file, may be {@code null}
	 * @return the object - an empty one when the text could not be read
	 */
	private static JsonObject object(String text) {
		JsonObject object = readObject(text);

		return object == null ? new JsonObject() : object;
	}

	/**
	 * Reads the allow list of the mod pack as a JSON object.
	 *
	 * @param text the text of the file, may be {@code null}
	 * @return the object, or {@code null} when the text is not a JSON object
	 */
	private static JsonObject readObject(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}

		try {
			JsonElement root = com.google.gson.JsonParser.parseString(text);

			if (root instanceof JsonObject object) {
				return object;
			}
		} catch (Exception e) {
			// Eine kaputte Allowlist ist kein Grund fuer einen Absturz. Der Entwurf
			// enthaelt dann nur die vier Listen - der Administrator sieht das an
			// der Meldung, die der Bildschirm zeigt.
		}

		return null;
	}

	/**
	 * Reads a list of entries from its text.
	 *
	 * @param text the text of the list, may be {@code null}
	 * @return the list - an empty one for an empty text, {@code null} when the text is
	 *         not a list
	 */
	private static JsonArray readArray(String text) {
		if (text == null || text.isBlank()) {
			return new JsonArray();
		}

		try {
			JsonElement root = com.google.gson.JsonParser.parseString(text);

			if (root.isJsonArray()) {
				JsonArray array = new JsonArray();

				for (JsonElement item : root.getAsJsonArray()) {
					array.add(item);
				}

				return array;
			}
		} catch (Exception e) {
			// Ein kaputter Entwurf ist kein Grund fuer einen Absturz.
		}

		return null;
	}

	/** Puts a value into a JSON object, if it is not empty. */
	private static void put(JsonObject object, String key, String value) {
		if (value == null || value.isBlank()) {
			return;
		}

		object.addProperty(key, value);
	}

	/**
	 * Whether the allow list names the file.
	 *
	 * <p>The same rules as bei den Mods gelten: der Name der Datei, der Name ohne
	 * Endung und der Name ohne Versionsende werden verglichen, und ein Strich, ein
	 * Unterstrich und ein Leerzeichen sind dasselbe.</p>
	 *
	 * @param allowList the entries of the mod pack
	 * @param file the file of the player
	 * @return whether the file is named
	 */
	/**
	 * Whether the file is the logging configuration option of the launcher.
	 *
	 * <p>The official launcher starts every game with
	 * {@code -Dlog4j2.configurationFile=...} (or the older
	 * {@code -Dlog4j.configuration=...}). That is an option and not a file:
	 * there is no file name and no hash to pin. Its entry therefore names
	 * only the option - permitted is exactly that option, nothing else.
	 * Every other injection without a file stays not allowed.</p>
	 *
	 * @param file the file to test
	 * @return whether it is the logging configuration option
	 */
	private static boolean isLog4jConfiguration(File file) {
		return file != null && file.name() != null
				&& "log4j".equalsIgnoreCase(file.name().trim())
				&& (file.sha256() == null || file.sha256().isBlank())
				&& (file.target() == null || file.target().isBlank());
	}

	private static boolean isNamed(List<ScConfig.AllowedEntry> allowList, File file) {
		if (allowList == null || allowList.isEmpty()) {
			return false;
		}

		return ArtefactRules.findEntry(allowList, "", file.name(), file.target()) != null;
	}

	/**
	 * One entry of the allow list, with all its fields.
	 *
	 * @param known the entry of the allow list
	 * @return the entry of the draft
	 */
	private static Entry fromAllowList(ScConfig.AllowedEntry known) {
		return new Entry(
				known.name() == null ? "" : known.name(),
				known.id() == null ? "" : known.id(),
				known.modId() == null ? "" : known.modId(),
				known.sha256() == null ? "" : known.sha256(),
				known.version() == null ? "" : known.version(),
				known.target() == null ? "" : known.target(),
				known.file() == null ? "" : known.file(),
				known.url() == null ? "" : known.url(),
				known.versionFromJar(),
				known.optional());
	}

	/**
	 * One file of the player that is not a mod.
	 *
	 * @param name the name of the file
	 * @param sha256 the hash of the file
	 * @param target the name of the file in the game directory
	 */
	public record File(String name, String sha256, String target) {
	}
}
