package com.samplecraft.secureclientadditions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Compares the mods that are loaded in the game with the allow list of the mod pack.
 *
 * <p>The comparison answers the question the administrator of the mod pack has: <em>fits
 * the mod pack that is loaded right now to the allow list?</em> It is the same comparison
 * the client does when it checks the installed files, but it looks at all of them and it
 * does not change anything.</p>
 *
 * <p>Two things are different from the check of the client:</p>
 *
 * <ul>
 *   <li>the mods of the launcher are not skipped - they are compared as well, so that the
 *       administrator sees a mod of the official pack that his allow list does not name,</li>
 *   <li>the entries of the allow list that are not loaded are named too. That is not a
 *       mistake: the two nightly packs {@code nrc-mini} and {@code nrc-standalone} are
 *       alternatives to the production pack, and a player who uses the production pack
 *       never loads them.</li>
 * </ul>
 *
 * <p>The class is pure: it compares names, versions and hashes and can therefore be
 * tested without a running game.</p>
 */
public final class ModPackCompare {
	/**
	 * A mod that is loaded in the game.
	 *
	 * @param id the fabric id of the mod
	 * @param name the display name of the mod
	 * @param version the version from the {@code fabric.mod.json} of the mod
	 * @param sha256 the hash of the file the mod was loaded from
	 * @param fileName the name of the file the mod was loaded from
	 * @param launcherOwned whether the allow list names the mod as a mod of the launcher
	 * @param playerFile whether the file lies where the player could have put a mod
	 * @param pathOwner who owns the file according to its path
	 * @param loaded whether the loader loaded the mod - a jar of the instance that
	 *     the loader was handed, but did not load, is not loaded. The comparison only
	 *     judges the mods that run; the draft of the allow list writes the others down
	 *     as well, because they lie in the instance.
	 */
	public record LoadedMod(String id, String name, String version, String sha256, String fileName,
			boolean launcherOwned, boolean playerFile, ArtefactOwner pathOwner, boolean loaded) {

		/**
		 * A mod that the loader loaded.
		 *
		 * @param id the fabric id of the mod
		 * @param name the display name of the mod
		 * @param version the version from the {@code fabric.mod.json} of the mod
		 * @param sha256 the hash of the file the mod was loaded from
		 * @param fileName the name of the file the mod was loaded from
		 * @param launcherOwned whether the allow list names the mod as a mod of the launcher
		 * @param playerFile whether the file lies where the player could have put a mod
		 * @param pathOwner who owns the file according to its path
		 */
		public LoadedMod(String id, String name, String version, String sha256, String fileName,
				boolean launcherOwned, boolean playerFile, ArtefactOwner pathOwner) {
			this(id, name, version, sha256, fileName, launcherOwned, playerFile, pathOwner, true);
		}

		/**
		 * Whether the file comes from the launcher of the player.
		 *
		 * <p>That is the case for the mods of the mod cache of the launcher and for the
		 * files in the folder the launcher gave to the loader. The official launcher puts
		 * both of them into the very same cache - the mods of the official pack and the
		 * mods that a player installs with the built-in mod downloader. Only the allow
		 * list tells the two apart.</p>
		 *
		 * @return whether the file comes from the launcher
		 */
		public boolean fromLauncher() {
			return pathOwner == ArtefactOwner.LAUNCHER;
		}
	}

	/** How a mod fits to the allow list. */
	public enum State {
		/** The mod is named in the allow list and fits to it. */
		ALLOWED,

		/**
		 * The mod is always allowed - the mod itself, the fabric api and the mods of
		 * the loader. They do not have to be named in the allow list.
		 */
		ALWAYS_ALLOWED,

		/** The mod is not named in the allow list at all. */
		NOT_ALLOWED,

		/** The hash of the file does not fit to the entry of the allow list. */
		HASH_MISMATCH,

		/** The version of the mod does not fit to the entry of the allow list. */
		VERSION_MISMATCH,

		/** The name of the mod is on the block list of the mod pack. */
		BLOCKED;

		/** Whether the mod fits to the allow list. */
		public boolean isFine() {
			return this == ALLOWED || this == ALWAYS_ALLOWED;
		}
	}

	/**
	 * The result of the comparison for one mod.
	 *
	 * @param mod the mod
	 * @param state how it fits to the allow list
	 * @param reason what the comparison found
	 */
	public record Finding(LoadedMod mod, State state, String reason) {
		/** Whether the mod is a problem. */
		public boolean isDeviation() {
			return !state.isFine();
		}

		/** The state as a short text for the menu. */
		public String label() {
			return switch (state) {
				case ALLOWED -> "erlaubt";
				case ALWAYS_ALLOWED -> "immer erlaubt";
				case NOT_ALLOWED -> "nicht in der Allowlist";
				case HASH_MISMATCH -> "SHA-256 weicht ab";
				case VERSION_MISMATCH -> "Version weicht ab";
				case BLOCKED -> "Name ist auf der Blockliste";
			};
		}
	}

	/**
	 * The comparison of the loaded mods with the allow list.
	 *
	 * @param findings the result for every loaded mod
	 * @param notLoaded the names of the entries of the allow list that are not loaded
	 */
	public record Report(List<Finding> findings, List<String> notLoaded) {
		/** The mods that do not fit to the allow list. */
		public List<Finding> deviations() {
			return findings.stream().filter(Finding::isDeviation).toList();
		}

		/** Whether the loaded mods fit to the allow list. */
		public boolean matches() {
			return deviations().isEmpty();
		}

		/** How many of the loaded mods are covered by the allow list. */
		public int covered() {
			return (int) findings.stream().filter(finding -> finding.state().isFine()).count();
		}

		/** How many mods are loaded. */
		public int loaded() {
			return findings.size();
		}
	}

	private ModPackCompare() {
	}

	/**
	 * Compares the loaded mods with the allow list.
	 *
	 * @param mods the mods that are loaded
	 * @param allowList the entries of the allow list of the mod pack
	 * @param blockedKeywords the block list of the mod pack
	 * @return the comparison
	 */
	public static Report compare(List<LoadedMod> mods, List<ScConfig.AllowedEntry> allowList,
			List<String> blockedKeywords) {
		List<Finding> findings = new ArrayList<>();

		for (LoadedMod mod : mods == null ? List.<LoadedMod>of() : mods) {
			// Eine JAR, die in der Instanz liegt, aber nicht geladen wurde, ist
			// kein Befund: sie laeuft nicht im Spiel. Der Entwurf der Allowlist
			// nimmt sie trotzdem auf - die Pruefung hier nur die laufenden Mods.
			if (mod != null && mod.loaded()) {
				findings.add(compareOne(mod, allowList, blockedKeywords));
			}
		}

		return new Report(List.copyOf(findings), notLoaded(mods, allowList));
	}

	/** Compares one mod with the allow list. */
	private static Finding compareOne(LoadedMod mod, List<ScConfig.AllowedEntry> allowList,
			List<String> blockedKeywords) {
		ScConfig.AllowedEntry entry = ArtefactRules.findEntry(allowList, mod.id(), mod.name(),
				mod.fileName());

		ArtefactRules.Verdict verdict = ArtefactRules.check(blockedKeywords, entry, mod.id(),
				mod.name(), mod.version(), mod.sha256(), mod.fileName());

		State state = switch (verdict) {
			case ALLOWED -> State.ALLOWED;
			case BLOCKED -> State.BLOCKED;
			case NOT_ALLOWED -> State.NOT_ALLOWED;
			case HASH_MISMATCH -> State.HASH_MISMATCH;
			case VERSION_MISMATCH -> State.VERSION_MISMATCH;
		};

		if (state == State.NOT_ALLOWED && isAlwaysAllowed(mod)) {
			// The mod itself and the mods of the loader do not have to be named in the
			// allow list. The game itself and the java runtime are not a mod of the
			// player either, as long as they do not lie in the mods folder.
			state = State.ALWAYS_ALLOWED;
		}

		return new Finding(mod, state, reason(state, entry));
	}

	/** Whether the mod is allowed without being named in the allow list. */
	private static boolean isAlwaysAllowed(LoadedMod mod) {
		String id = mod.id() == null ? "" : mod.id().toLowerCase(Locale.ROOT);

		if (ArtefactRules.isAlwaysAllowed(id)) {
			return true;
		}

		if (ArtefactRules.isOwnedByTheInstallation(id)) {
			return !mod.playerFile();
		}

		return false;
	}

	/** The text that says what the comparison found. */
	private static String reason(State state, ScConfig.AllowedEntry entry) {
		return switch (state) {
			case HASH_MISMATCH -> "erwartet " + (entry == null ? "" : entry.sha256());
			case VERSION_MISMATCH -> "erwartet " + (entry == null ? "" : entry.version());
			default -> "";
		};
	}

	/**
	 * The entries of the allow list whose mod is not loaded.
	 *
	 * <p>That is not an error: the two nightly packs are alternatives to the production
	 * pack, and a player who uses the production pack never loads them. The administrator
	 * should see them anyway - a mod that was removed from the pack by accident looks the
	 * same otherwise.</p>
	 *
	 * @param mods the loaded mods
	 * @param allowList the entries of the allow list
	 * @return the names of the entries that are not loaded
	 */
	public static List<String> notLoaded(List<LoadedMod> mods, List<ScConfig.AllowedEntry> allowList) {
		List<String> names = new ArrayList<>();

		if (allowList == null) {
			return names;
		}

		for (ScConfig.AllowedEntry entry : allowList) {
			if (entry == null) {
				continue;
			}

			boolean found = false;

			for (LoadedMod mod : mods == null ? List.<LoadedMod>of() : mods) {
				// Zaehlt nur, was geladen ist: eine Datei, die in der Instanz
				// liegt, aber nicht laeuft, macht den Eintrag nicht "geladen".
				if (mod != null && mod.loaded() && matches(entry, mod)) {
					found = true;
					break;
				}
			}

			if (!found) {
				names.add(entry.name() == null || entry.name().isBlank()
						? entry.id() : entry.name());
			}
		}

		return List.copyOf(names);
	}

	/** Whether an entry of the allow list belongs to a loaded mod. */
	private static boolean matches(ScConfig.AllowedEntry entry, LoadedMod mod) {
		if (entry.matchesName(mod.id()) || entry.matchesName(mod.name())) {
			return true;
		}

		if (mod.fileName() == null || mod.fileName().isEmpty()) {
			return false;
		}

		return entry.matchesName(mod.fileName())
				|| entry.matchesName(ArtefactRules.stripFileName(mod.fileName()))
				|| entry.matchesName(ArtefactRules.stripVersion(ArtefactRules.stripFileName(mod.fileName())));
	}
}
