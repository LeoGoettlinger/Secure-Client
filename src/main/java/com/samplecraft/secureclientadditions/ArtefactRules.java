package com.samplecraft.secureclientadditions;

import java.util.List;
import java.util.Locale;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * The rules that decide whether an installed file belongs to the mod pack.
 *
 * <p>These rules are pure: they take the names of an installed file and the allow list and
 * say what follows from them. Nothing here touches the file system or the game, so every rule
 * can be checked on its own.</p>
 *
 * <p>The client uses them in {@code ArtefactChecker}; the rules live here so that they can be
 * tested without a running game.</p>
 */
public final class ArtefactRules {
	/** The ids of the mods that belong to the mod pack itself and are always allowed. */
	private static final List<String> ALWAYS_ALLOWED =
			List.of("secureclientadditions", "fabric-api", "fabricloader");

	/**
	 * The ids of the mods that belong to the game or to the loader.
	 *
	 * <p>They are never removed if they lie outside of the mods folder - they belong to the
	 * installation and removing them would destroy it. A file of the same name inside the mods
	 * folder belongs to the player and is checked like every other mod.</p>
	 */
	private static final List<String> OWNED_BY_THE_INSTALLATION =
			List.of("minecraft", "mixinextras", "java");

	/**
	 * The extensions of the files that the client checks.
	 *
	 * <p>They are removed from the name of a file, so that {@code sodium.jar} and
	 * {@code sodium.jar.disabled} - a file that the client has blocked itself - are
	 * recognized as the same file.</p>
	 */
	private static final List<String> FILE_EXTENSIONS =
			List.of(".jar", ".zip", ".disabled");

	/**
	 * The length of a build id of Modrinth.
	 *
	 * <p>The official pack names its files after the build of Modrinth - eight
	 * characters out of letters and digits. The length is what tells a build apart
	 * from a word of the name of a mod.</p>
	 */
	private static final int BUILD_ID_LENGTH = 8;

	private ArtefactRules() {
	}

	/**
	 * Whether the mod belongs to the game, to the loader or to the java runtime.
	 *
	 * <p>Those are never named in the allow list of the mod pack: they are not mods of
	 * the player. In contrast to {@link #isAlwaysAllowed(String)} this list is short
	 * and exact - it does not let a name pass just because it begins with "fabric-".
	 * The server uses this list: there a name must not be enough to get a mod past the
	 * check.</p>
	 *
	 * @param id the id of the mod
	 * @return whether the mod belongs to the installation
	 */
	public static boolean isPartOfTheInstallation(String id) {
		if (id == null) {
			return false;
		}

		String lower = id.toLowerCase(Locale.ROOT);

		if (lower.equals("secureclientadditions") || lower.equals("fabricloader")) {
			return true;
		}

		return OWNED_BY_THE_INSTALLATION.contains(lower);
	}

	/**
	 * Whether the mods are checked against the allow list.
	 *
	 * <p>The list of the mods is a positive list as well, but an empty list means
	 * "nothing is checked" here and not "nothing is allowed": the mods of the mod pack
	 * itself would be taken away as well, and the player could not play at all. A check
	 * that breaks the game finds no cheat - it only destroys the installation.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @return whether the mods are checked
	 */
	public static boolean checksMods(ScConfig.Data config) {
		return config.modCheckEnabled() && !config.allowedMods().isEmpty();
	}

	/**
	 * Whether the resource packs are checked against the allow list.
	 *
	 * <p>Here an empty list means "no resource pack is allowed": the administrator
	 * decides which packs the players get, and a pack that is not named is a pack the
	 * player was not allowed to add. That is only true when the allow list was really
	 * read - a repository that cannot be reached must not take the resource packs of
	 * the player away.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @return whether the resource packs are checked
	 */
	public static boolean checksResourcePacks(ScConfig.Data config) {
		return config.resourcePackCheckEnabled() && config.allowlistLoaded();
	}

	/**
	 * Whether the shaders are checked against the allow list.
	 *
	 * <p>The rule is the same as the one for the resource packs: an allow list that was
	 * read is a positive list, and an allow list that could not be read checks
	 * nothing.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @return whether the shaders are checked
	 */
	public static boolean checksShaders(ScConfig.Data config) {
		return config.shaderCheckEnabled() && config.allowlistLoaded();
	}

	/**
	 * Removes the file extension from a name, for example {@code sodium.jar} becomes
	 * {@code sodium}.
	 *
	 * @param name the name
	 * @return the name without its extension
	 */
	public static String stripFileName(String name) {
		if (name == null) {
			return "";
		}

		String result = name;
		int dot = result.lastIndexOf('.');

		if (dot > 0) {
			result = result.substring(0, dot);
		}

		return result;
	}

	/**
	 * Removes a trailing version suffix from a name, for example {@code sodium-0.6.0} becomes
	 * {@code sodium}.
	 *
	 * @param name the name
	 * @return the name without its version suffix
	 */
	public static String stripVersion(String name) {
		if (name == null) {
			return "";
		}

		int dash = name.lastIndexOf('-');

		if (dash <= 0 || dash == name.length() - 1) {
			return name;
		}

		String suffix = name.substring(dash + 1);

		// A version starts with a digit and consists of digits, dots and dashes.
		if (!Character.isDigit(suffix.charAt(0))) {
			return name;
		}

		for (int i = 0; i < suffix.length(); i++) {
			char c = suffix.charAt(i);

			if (!Character.isDigit(c) && c != '.' && c != '-' && c != '+' && c != '_') {
				return name;
			}
		}

		return name.substring(0, dash);
	}

	/**
	 * Removes the last dash-separated part of a name.
	 *
	 * <p>The official pack delivers a different build of every mod for every Minecraft
	 * version, and the build ends the name of the file: {@code sodium-WpLMZKBh.jar} for
	 * 26.3 and {@code sodium-Q5eO2uNw.jar} for 26.4. The build is the last part of the
	 * name, separated by a dash.</p>
	 *
	 * <p><strong>The part is only removed when it really is a build.</strong> Otherwise
	 * the rule would cut off any word: {@code nrc-client} would become {@code nrc}, and
	 * a file that only calls itself {@code nrc-something} would be the same file as
	 * {@code nrc-client}. That would hand the protection of the launcher to every file
	 * whose name ends in a word - and the protection of the launcher means that a file
	 * is never blocked and never reported.</p>
	 *
	 * @param name the name
	 * @return the name without its last part
	 */
	public static String stripLastPart(String name) {
		if (name == null) {
			return "";
		}

		int dash = name.lastIndexOf('-');

		if (dash <= 0 || dash == name.length() - 1) {
			return name;
		}

		return name.substring(0, dash);
	}

	/**
	 * Whether a part of a name is the build of a file.
	 *
	 * <p>The builds of the official pack are the build ids of Modrinth: exactly eight
	 * characters out of letters and digits, and they mix upper and lower case -
	 * {@code WpLMZKBh}, {@code Q5eO2uNw}, {@code kyy7dbrZ}. A word of the name of a mod
	 * is not a build: {@code client} in {@code nrc-client} is a word, and so is
	 * {@code evil} in {@code sodium-evil}.</p>
	 *
	 * <p>The rule is deliberately strict. A build that is not recognized means that the
	 * client reports a file of the launcher that it does not know - a complaint, not a
	 * loss. The other way round a file would slip through the check of the allow list
	 * and would never be blocked and never be reported.</p>
	 *
	 * @param part the part of the name
	 * @return whether the part is a build
	 */
	public static boolean isBuildPart(String part) {
		if (part == null) {
			return false;
		}

		if (part.length() != BUILD_ID_LENGTH) {
			return false;
		}

		boolean upper = false;

		for (int i = 0; i < part.length(); i++) {
			char c = part.charAt(i);

			if (!Character.isLetterOrDigit(c)) {
				return false;
			}

			if (Character.isUpperCase(c)) {
				upper = true;
			}
		}

		return upper;
	}

	/**
	 * Replaces every sequence of digits with a placeholder.
	 *
	 * <p>The mods of the official pack carry their build number in the middle of the
	 * name: {@code nrc-client-26.4.6297484-working+fabric.26.3.jar}. A new build of the
	 * same mod has another number in the same place - {@code 26.4.6351046} - and the
	 * number of the game version behind it depends on the version the player plays.
	 * Both are the same file.</p>
	 *
	 * @param name the name
	 * @return the name with all digits replaced
	 */
	public static String maskDigits(String name) {
		if (name == null) {
			return "";
		}

		StringBuilder result = new StringBuilder(name.length());

		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);

			if (Character.isDigit(c)) {
				if (result.length() == 0 || result.charAt(result.length() - 1) != '#') {
					result.append('#');
				}

				continue;
			}

			result.append(c);
		}

		return result.toString();
	}

	/**
	 * Removes the extensions of the files that the client checks.
	 *
	 * <p>Only the extensions that are really used are removed: {@code .jar} for the mods,
	 * {@code .zip} for the resource packs and {@code .disabled} for a file that the client
	 * has blocked itself. A name like {@code sodium.1.2} keeps its last part - that is a
	 * part of the name and not an extension.</p>
	 *
	 * @param name the name of the file
	 * @return the name without its extensions
	 */
	public static String baseName(String name) {
		if (name == null) {
			return "";
		}

		String result = name.trim();
		boolean changed = true;

		while (changed) {
			changed = false;

			String lower = result.toLowerCase(Locale.ROOT);

			for (String extension : FILE_EXTENSIONS) {
				if (lower.endsWith(extension) && result.length() > extension.length()) {
					result = result.substring(0, result.length() - extension.length());
					changed = true;
					break;
				}
			}
		}

		return result;
	}

	/**
	 * Whether two names stand for the same file.
	 *
	 * <p>This is the question the allow list has to answer: the entry names the file
	 * {@code sodium-WpLMZKBh.jar}, and the file on the disk is called
	 * {@code sodium-Q5eO2uNw.jar} - the same mod, but the build for another Minecraft
	 * version. Both names stand for the same mod, and the launcher may deliver either of
	 * them.</p>
	 *
	 * <p>Two names are the same when they are equal, or when they only differ in the
	 * build of the file. A file that is called {@code evil.jar} is <strong>not</strong>
	 * the file {@code sodium-WpLMZKBh.jar} - and a mod that only calls itself
	 * {@code sodium} does not become the file of the allow list by that.</p>
	 *
	 * <p>The comparison knows three kinds of difference:</p>
	 *
	 * <ul>
	 *   <li><strong>The version.</strong> {@code sodium-0.6.0.jar} and
	 *       {@code sodium-0.7.0.jar} are the same file - the version tells the
	 *       administrator that the two differ, and the file that is wrong is
	 *       reported by the check of the version.</li>
	 *   <li><strong>The build at the end of the name.</strong> The builds of the official
	 *       pack are the build ids of Modrinth - eight characters, mixed case. Only if
	 *       <em>both</em> names end in such a build do they stand for the same file: a
	 *       word like {@code client} in {@code nrc-client} is a word and not a build.</li>
	 *   <li><strong>The build number in the middle of the name.</strong> The mods of the
	 *       official pack carry it there:
	 *       {@code nrc-client-26.4.6297484-working+fabric.26.3.jar}. Two names whose
	 *       digits are at the same places are the same file - the number of the build
	 *       changes with every update, and so does the number of the game version
	 *       behind it.</li>
	 *   <li><strong>Version and build mixed.</strong> A name that carries its version
	 *       (with the game version and the loader) where the official pack carries
	 *       the build id of Modrinth: {@code sodium-mc26.3-0.9.4-fabric.jar} and
	 *       {@code sodium-WpLMZKBh.jar} are the same file. Both names say which
	 *       build they are - only the stem in front of it must be the same.</li>
	 * </ul>
	 *
	 * <p><strong>The two names must be of the same kind.</strong> A name without any
	 * build ({@code sodium.jar}) is not the name of the file {@code sodium-WpLMZKBh.jar}
	 * - otherwise a cheat could take the simplest possible name and would be the
	 * allowed file. The rule is strict on purpose: a file that is not recognized is
	 * reported, and that is a complaint - the other way round the file would slip
	 * through the check and would never be blocked and never be reported.</p>
	 *
	 * <p>The comparison is the same on both sides: the version and the build are cut off
	 * from each name, and the parts that are left are compared without the difference
	 * between a dash, an underscore and a space.</p>
	 *
	 * @param first the name of the first file
	 * @param second the name of the second file
	 * @return whether both names stand for the same file
	 */
	public static boolean sameFile(String first, String second) {
		if (first == null || second == null) {
			return false;
		}

		String a = first.trim();
		String b = second.trim();

		if (a.isEmpty() || b.isEmpty()) {
			return false;
		}

		if (a.equalsIgnoreCase(b)) {
			return true;
		}

		String baseA = baseName(a);
		String baseB = baseName(b);

		if (baseA.equalsIgnoreCase(baseB)) {
			return true;
		}

		NameForm formA = formOf(baseA);
		NameForm formB = formOf(baseB);

		if (formA == formB
				&& ScConfig.normalize(reduceOf(baseA, formA))
						.equals(ScConfig.normalize(reduceOf(baseB, formB)))) {
			return true;
		}

		// Die Build-Nummer in der Mitte des Namens: "nrc-client-26.4.6297484-..."
		// und "nrc-client-26.4.6351046-..." sind dieselbe Datei. Die Buchstaben
		// bleiben an ihrer Stelle - nur die Ziffern sind frei. Der Vergleich ist
		// deshalb direkt: das Zeichen der Maske darf nicht wegfallen, sonst waere
		// "sodium" auch "sodium-0.6.0".
		if (maskDigits(baseA).equalsIgnoreCase(maskDigits(baseB))) {
			return true;
		}

		// Der Dateiname von Modrinth gegen die Build-ID des offiziellen Packs:
		// "sodium-mc26.3-0.9.4-fabric.jar" und "sodium-WpLMZKBh.jar" sind
		// dieselbe Datei. Beide Namen tragen ihre Build-Angabe - Version,
		// mc-Version, Loader oder Build-ID - der Stamm davor ist der Name
		// der Mod. Ein Name ohne jede Build-Angabe ("sodium.jar",
		// "sodium-evil.jar") bleibt ein anderer: der Stamm allein schuetzt
		// nicht, die Angabe dahinter muss eine echte sein.
		String stemA = buildStem(baseA);
		String stemB = buildStem(baseB);

		if (stemA != null && stemB != null
				&& ScConfig.normalize(stemA).equals(ScConfig.normalize(stemB))) {
			return true;
		}

		return false;
	}

	/**
	 * The stem of a file name: the name of the mod without the parts at the end
	 * that say which build it is.
	 *
	 * <p>The parts that are cut off are a loader ({@code fabric}, {@code forge},
	 * ...), a version ({@code 0.9.4}), also with a suffix behind a plus sign
	 * ({@code 1.14.4+kotlin.2.5.0}), a game version ({@code mc26.3}) or the
	 * build id of Modrinth ({@code WpLMZKBh}). At least one of them must really
	 * say which build the file is - a name that only ends in a word
	 * ({@code sodium-evil}) or in a loader ({@code sodium-fabric}) has no stem
	 * here and stays a different file.</p>
	 *
	 * @param base the name without its extension
	 * @return the stem, or {@code null} when the name says nothing about its build
	 */
	private static String buildStem(String base) {
		if (base == null || base.isBlank()) {
			return null;
		}

		String[] parts = base.split("-", -1);
		int end = parts.length;
		boolean build = false;

		while (end > 1) {
			String part = parts[end - 1];

			if (isLoaderPart(part)) {
				end--;
				continue;
			}

			if (isVersionPart(part) || isBuildPart(part) || isMcVersionPart(part)
					|| isVersionWithSuffix(part)) {
				build = true;
				end--;
				continue;
			}

			break;
		}

		if (!build || end == 0) {
			return null;
		}

		return String.join("-", java.util.Arrays.copyOf(parts, end));
	}

	/** Whether a part of a name is the loader a build was made for. */
	private static boolean isLoaderPart(String part) {
		return part != null && (part.equalsIgnoreCase("fabric")
				|| part.equalsIgnoreCase("forge")
				|| part.equalsIgnoreCase("neoforge")
				|| part.equalsIgnoreCase("quilt"));
	}

	/** Whether a part of a name is a game version: {@code mc26.3}. */
	private static boolean isMcVersionPart(String part) {
		return part != null && part.length() > 2
				&& (part.charAt(0) == 'm' || part.charAt(0) == 'M')
				&& (part.charAt(1) == 'c' || part.charAt(1) == 'C')
				&& Character.isDigit(part.charAt(2));
	}

	/**
	 * Whether a part of a name is a version with a suffix behind a plus sign:
	 * {@code 1.14.4+kotlin.2.5.0} - the version of Fabric Language Kotlin, whose
	 * file in the loader libraries carries the Kotlin version in its name. The part
	 * before the plus is a version; what follows may contain letters, but no second
	 * plus sign. Without this rule the entry of the official pack (the build id of
	 * Modrinth) and the file of the player were two different files - on the server
	 * a finding on every report, because there a mod must not pass on its name
	 * alone.
	 */
	private static boolean isVersionWithSuffix(String part) {
		if (part == null) {
			return false;
		}

		int plus = part.indexOf('+');

		if (plus <= 0 || plus == part.length() - 1
				|| !isVersionPart(part.substring(0, plus))) {
			return false;
		}

		for (int i = plus + 1; i < part.length(); i++) {
			char c = part.charAt(i);

			if (!Character.isLetterOrDigit(c) && c != '.' && c != '-' && c != '_') {
				return false;
			}
		}

		return true;
	}

	/**
	 * The kind of a name.
	 *
	 * <p>The name of a file of the official pack carries the build of its content: the
	 * version of the mod, the build of Modrinth or the build number of the launcher.
	 * What the name says at the end decides how the names are compared - and two names
	 * must say the same thing there.</p>
	 */
	private enum NameForm {
		/** The name ends in a version - a part that begins with a digit. */
		VERSION,

		/** The name ends in a build - the build id of Modrinth. */
		BUILD,

		/** The name says nothing about the build at its end. */
		PLAIN
	}

	/**
	 * The kind of a name without its extension.
	 *
	 * @param base the name without its extension
	 * @return the kind of the name
	 */
	private static NameForm formOf(String base) {
		int dash = base.lastIndexOf('-');

		if (dash <= 0 || dash == base.length() - 1) {
			return NameForm.PLAIN;
		}

		String last = base.substring(dash + 1);

		if (isVersionPart(last)) {
			return NameForm.VERSION;
		}

		if (isBuildPart(last)) {
			return NameForm.BUILD;
		}

		return NameForm.PLAIN;
	}

	/**
	 * Whether a part of a name is a version.
	 *
	 * <p>A version begins with a digit and consists of digits, dots, dashes, plus signs
	 * and underscores: {@code 0.6.0}, {@code 26.3}.</p>
	 *
	 * @param part the part of the name
	 * @return whether the part is a version
	 */
	public static boolean isVersionPart(String part) {
		if (part == null || part.isEmpty() || !Character.isDigit(part.charAt(0))) {
			return false;
		}

		for (int i = 0; i < part.length(); i++) {
			char c = part.charAt(i);

			if (!Character.isDigit(c) && c != '.' && c != '-' && c != '+' && c != '_') {
				return false;
			}
		}

		return true;
	}

	/**
	 * The name without the part that says the build.
	 *
	 * @param base the name without its extension
	 * @param form the kind of the name
	 * @return the name of the mod
	 */
	private static String reduceOf(String base, NameForm form) {
		if (form == NameForm.VERSION) {
			return stripVersion(base);
		}

		if (form == NameForm.BUILD) {
			return stripLastPart(base);
		}

		return base;
	}

	/**
	 * Whether the entry allows this file.
	 *
	 * <p><strong>The name of a mod and the name of a file are two different things.</strong>
	 * An entry may name only the mod - then every file of that mod is allowed. An entry
	 * that also names the file allows exactly that file: a file that only calls itself
	 * like the mod is a different file and is not allowed.</p>
	 *
	 * <p>The protection belongs to the file the entry names - not to every file that
	 * claims to be the same mod. Without this rule a cheat client that calls itself
	 * {@code sodium} would pass as the allowed sodium file.</p>
	 *
	 * <p>An entry without a file name allows the mod. An entry with a file name allows
	 * only that file - but the comparison is generous: the same mod in another build
	 * (see {@link #sameFile(String, String)}) is still the same file.</p>
	 *
	 * @param entry the entry of the allow list, or {@code null} if the file is not named
	 * @param fileName the name of the file, or an empty string if it is not known
	 * @return whether the entry allows the file
	 */
	public static boolean allowsArtefact(ScConfig.AllowedEntry entry, String fileName) {
		if (entry == null) {
			return false;
		}

		if (!entry.hasTarget()) {
			// The entry names only the mod - every file of that mod is allowed.
			return true;
		}

		if (fileName == null || fileName.isBlank()) {
			// The name of the file is not known - there is nothing to contradict.
			return true;
		}

		return sameFile(entry.targetName(), fileName);
	}

	/**
	 * Finds the allow list entry that belongs to an installed file.
	 *
	 * @param allowList the entries of the allow list
	 * @param id the id of the mod
	 * @param name the display name of the mod
	 * @param fileName the name of the file the mod was loaded from
	 * @return the entry that belongs to the file, or {@code null} if there is none
	 */
	public static ScConfig.AllowedEntry findEntry(List<ScConfig.AllowedEntry> allowList,
		String id, String name, String fileName) {
		if (allowList == null) {
			return null;
		}

		for (ScConfig.AllowedEntry entry : allowList) {
			if (matches(entry, id, name, fileName)) {
				return entry;
			}
		}

		return null;
	}

	/**
	 * Whether an allow list entry belongs to a file with this id, name and file name.
	 *
	 * <p>The name of the mod, its id and the name of the file it was loaded from are compared.
	 * The file name is also compared without its extension and without its version suffix,
	 * because a file can be called {@code sodium-0.6.0.jar}.</p>
	 *
	 * <p>The comparison also ignores the difference between a dash, an underscore and a
	 * space. The official pack names a mod by the slug of its project
	 * ({@code wavey-capes}), while the mod itself announces another id in its
	 * {@code fabric.mod.json} ({@code waveycapes} or {@code wavey_capes}). Without this
	 * rule such a mod would look like an unknown mod and the player would be reported
	 * for a mod of the official pack.</p>
	 *
	 * <p>Which folder the file lies in does not matter here - an entry carries no origin.</p>
	 *
	 * @param entry the entry of the allow list
	 * @param id the id of the mod
	 * @param name the display name of the mod
	 * @param fileName the name of the file the mod was loaded from
	 * @return whether the entry belongs to the file
	 */
	public static boolean matches(ScConfig.AllowedEntry entry, String id, String name, String fileName) {
		if (entry == null) {
			return false;
		}

		if (entry.matchesName(name) || entry.matchesName(id)) {
			return true;
		}

		// A file name may carry an extension and a version suffix, for example
		// "sodium-0.6.0.jar".
		if (entry.matchesName(stripFileName(name))
				|| entry.matchesName(stripVersion(stripFileName(name)))) {
			return true;
		}

		// The name of the file the artefact was loaded from is used as well, because the
		// display name of a mod does not always match its file name.
		if (fileName != null && !fileName.isEmpty()
				&& (entry.matchesName(fileName)
					|| entry.matchesName(stripFileName(fileName))
					|| entry.matchesName(stripVersion(stripFileName(fileName))))) {
			return true;
		}

		// The pack names a mod by the slug of its project, the mod itself announces
		// another id. The difference between a dash, an underscore and a space is
		// not a difference.
		return matchesLoosely(entry, name) || matchesLoosely(entry, id)
				|| matchesLoosely(entry, fileName)
				|| matchesLoosely(entry, stripFileName(fileName))
				|| matchesLoosely(entry, stripVersion(stripFileName(fileName)));
	}

	/**
	 * Whether the entry belongs to a name, ignoring the difference between a dash, an
	 * underscore and a space.
	 *
	 * @param entry the entry of the allow list
	 * @param other the name that is compared
	 * @return whether both names mean the same mod
	 */
	public static boolean matchesLoosely(ScConfig.AllowedEntry entry, String other) {
		if (entry == null || other == null || other.isBlank()) {
			return false;
		}

		String wanted = ScConfig.normalize(other);

		if (wanted.isEmpty()) {
			return false;
		}

		return wanted.equals(ScConfig.normalize(entry.name()))
				|| wanted.equals(ScConfig.normalize(entry.id()))
				|| wanted.equals(ScConfig.normalize(entry.modId()));
	}

	/**
	 * Whether the name of a mod is on the block list of the mod pack. A blocked mod is always
	 * a violation, even when it is on the allow list.
	 *
	 * @param blockedKeywords the keywords of the mod pack
	 * @param id the id of the mod
	 * @param name the display name of the mod
	 * @return whether the mod is blocked
	 */
	public static boolean isBlocked(List<String> blockedKeywords, String id, String name) {
		if (blockedKeywords == null) {
			return false;
		}

		String lowerId = id == null ? "" : id.toLowerCase(Locale.ROOT);
		String lowerName = name == null ? "" : name.toLowerCase(Locale.ROOT);
		String normalizedId = ScConfig.normalize(lowerId);
		String normalizedName = ScConfig.normalize(lowerName);

		for (String keyword : blockedKeywords) {
			if (keyword == null || keyword.isBlank()) {
				continue;
			}

			String needle = keyword.toLowerCase(Locale.ROOT);

			if (needle.isEmpty()) {
				continue;
			}

			if (lowerId.contains(needle) || lowerName.contains(needle)) {
				return true;
			}

			// "Kill Aura" has to block a mod that is called "KillAura" as well.
			String normalizedNeedle = ScConfig.normalize(needle);

			if (!normalizedNeedle.isEmpty()
					&& (normalizedId.contains(normalizedNeedle)
					|| normalizedName.contains(normalizedNeedle))) {
				return true;
			}
		}

		return false;
	}

	/**
	 * The result of the check of one installed file.
	 */
	public enum Verdict {
		/** The file is allowed. */
		ALLOWED,

		/** The name of the file is on the block list of the mod pack. */
		BLOCKED,

		/** The file is not named in the allow list. */
		NOT_ALLOWED,

		/** The hash of the file does not match the hash of the allow list. */
		HASH_MISMATCH,

		/** The version of the file does not match the version of the allow list. */
		VERSION_MISMATCH
	}

	/**
	 * Checks one installed file against the allow list of the mod pack.
	 *
	 * <p>The order of the steps matters. A file on the block list is always a violation,
	 * even when the allow list names it. A file that is not named at all is a violation
	 * even when its hash would fit. A file that the entry does not allow - because the
	 * entry names another file of that mod - is a violation as well. And the hash is
	 * compared before the version: a file with the wrong content is a worse problem than
	 * a file with the wrong version.</p>
	 *
	 * @param blockedKeywords the keywords of the mod pack
	 * @param entry the entry of the allow list, or {@code null} if the file is not named
	 * @param id the id of the file
	 * @param name the display name of the file
	 * @param version the version of the file
	 * @param sha256 the hash of the file
	 * @param fileName the name of the file the artefact was loaded from
	 * @return what the check found
	 */
	public static Verdict check(List<String> blockedKeywords, ScConfig.AllowedEntry entry,
			String id, String name, String version, String sha256, String fileName) {
		if (isBlocked(blockedKeywords, id, name)) {
			return Verdict.BLOCKED;
		}

		if (entry == null) {
			return Verdict.NOT_ALLOWED;
		}

		if (!allowsArtefact(entry, fileName)) {
			// Die Allowlist nennt diese Mod, aber nicht diese Datei. Sie ist ein
			// anderes File - auch wenn sie sich so nennt.
			return Verdict.NOT_ALLOWED;
		}

		if (!entry.matchesHash(sha256)) {
			return Verdict.HASH_MISMATCH;
		}

		if (!entry.matchesVersion(version)) {
			return Verdict.VERSION_MISMATCH;
		}

		return Verdict.ALLOWED;
	}

	/**
	 * Whether an entry names anything at all.
	 *
	 * <p>An entry without a name, an id and a file name cannot be found in the game - and
	 * it cannot be required either. Such an entry is ignored by the missing check on both
	 * sides.</p>
	 *
	 * @param entry the entry of the allow list
	 * @return whether the entry names an artefact
	 */
	public static boolean isNamed(ScConfig.AllowedEntry entry) {
		if (entry == null) {
			return false;
		}

		return isSet(entry.name()) || isSet(entry.id()) || isSet(entry.modId())
				|| !entry.targetName().isEmpty();
	}

	/** Whether a text is there. */
	private static boolean isSet(String value) {
		return value != null && !value.isBlank();
	}

	/**
	 * Whether the mod belongs to the mod pack itself and is therefore allowed without being
	 * named in the allow list.
	 *
	 * @param id the id of the mod
	 * @return whether the mod is always allowed
	 */
	public static boolean isAlwaysAllowed(String id) {
		if (id == null) {
			return false;
		}

		String lower = id.toLowerCase(Locale.ROOT);

		if (ALWAYS_ALLOWED.contains(lower)) {
			return true;
		}

		// The mods of Fabric itself - for example "fabric-language-kotlin" - belong to the
		// loader and to the client. They are named in the allow list of the mod pack, but a
		// player who has an older one must not lose it.
		return lower.startsWith("fabric-");
	}

}
