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

	private ArtefactRules() {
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
	 * Finds the allow list entry that belongs to an installed file.
	 *
	 * <p>The name of the mod, its id and the name of the file it was loaded from are compared.
	 * The file name is also compared without its extension and without its version suffix,
	 * because a file can be called {@code sodium-0.6.0.jar}.</p>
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
			if (entry.matchesName(name) || entry.matchesName(id)) {
				return entry;
			}

			// A file name may carry an extension and a version suffix, for example
			// "sodium-0.6.0.jar".
			if (entry.matchesName(stripFileName(name))
					|| entry.matchesName(stripVersion(stripFileName(name)))) {
				return entry;
			}

			// The name of the file the artefact was loaded from is used as well, because the
			// display name of a mod does not always match its file name.
			if (fileName != null && !fileName.isEmpty()
					&& (entry.matchesName(fileName)
					|| entry.matchesName(stripFileName(fileName))
					|| entry.matchesName(stripVersion(stripFileName(fileName))))) {
				return entry;
			}
		}

		return null;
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
	 * even when its hash would fit. And the hash is compared before the version: a file
	 * with the wrong content is a worse problem than a file with the wrong version.</p>
	 *
	 * @param blockedKeywords the keywords of the mod pack
	 * @param entry the entry of the allow list, or {@code null} if the file is not named
	 * @param id the id of the file
	 * @param name the display name of the file
	 * @param version the version of the file
	 * @param sha256 the hash of the file
	 * @return what the check found
	 */
	public static Verdict check(List<String> blockedKeywords, ScConfig.AllowedEntry entry,
			String id, String name, String version, String sha256) {
		if (isBlocked(blockedKeywords, id, name)) {
			return Verdict.BLOCKED;
		}

		if (entry == null) {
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

	/**
	 * Whether the mod belongs to the game or to the loader and is therefore not removed when
	 * it lies outside of the mods folder.
	 *
	 * @param id the id of the mod
	 * @return whether the mod belongs to the installation
	 */
	public static boolean isOwnedByTheInstallation(String id) {
		if (id == null) {
			return false;
		}

		return OWNED_BY_THE_INSTALLATION.contains(id.toLowerCase(Locale.ROOT));
	}
}
