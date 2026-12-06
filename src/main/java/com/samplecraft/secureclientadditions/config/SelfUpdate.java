package com.samplecraft.secureclientadditions.config;

import java.util.Optional;

/**
 * Decides whether the mod pack names another version of this mod.
 *
 * <p>The mod pack is the single source of truth. If its allow list names the mod itself with
 * another version than the one that is running, the client updates itself from the address in
 * the allow list. A client without this mod cannot read the mod pack, so the first
 * installation is always done by hand - everything after that is automatic.</p>
 */
public final class SelfUpdate {
	/** The mod id of the Secure Client Additions. */
	public static final String MOD_ID = "secureclientadditions";

	private SelfUpdate() {
	}

	/**
	 * The entry of the allow list that names this mod.
	 *
	 * @param config the configuration of the mod pack
	 * @return the entry, if the mod pack names this mod
	 */
	public static Optional<ScConfig.AllowedEntry> entry(ScConfig.Data config) {
		return config.allowedMods().stream()
				.filter(candidate -> candidate.matchesName(MOD_ID))
				.findFirst();
	}

	/**
	 * The version the mod pack wants, or an empty string if it names none.
	 *
	 * @param config the configuration of the mod pack
	 * @return the version
	 */
	public static String wantedVersion(ScConfig.Data config) {
		return entry(config)
				.map(entry -> entry.version() == null ? "" : entry.version().trim())
				.orElse("");
	}

	/**
	 * Whether an entry of the allow list names this mod itself.
	 *
	 * @param id the mod id of the entry
	 * @param name the name of the entry
	 * @return whether the entry names this mod
	 */
	public static boolean namesThisMod(String id, String name) {
		return MOD_ID.equalsIgnoreCase(id == null ? "" : id)
				|| MOD_ID.equalsIgnoreCase(name == null ? "" : name);
	}

	/**
	 * Whether the entry that names this mod may be used for an update.
	 *
	 * <p>The entry has to name a source and a SHA-256. Without the hash the downloaded file
	 * could not be checked afterwards - a wrong file would take the place of the running mod
	 * and the client would stop working. The mod pack therefore has to name the hash of the
	 * release it wants, otherwise nothing is installed.</p>
	 *
	 * @param entry the entry of the allow list
	 * @return whether the entry may be used for an update
	 */
	public static boolean isUpdatable(ScConfig.AllowedEntry entry) {
		return entry != null && entry.hasSource() && entry.hasHash();
	}

	/**
	 * Whether the mod pack names another version than the one that is running.
	 *
	 * <p>The version of the mod pack always wins. It is not compared, because the versions do
	 * not have to follow a scheme - the administrator decides which version the players get.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @param runningVersion the version that is running
	 * @return whether the mod has to be updated
	 */
	public static boolean needsUpdate(ScConfig.Data config, String runningVersion) {
		String wanted = wantedVersion(config);

		if (wanted.isBlank()) {
			return false;
		}

		String running = runningVersion == null ? "" : runningVersion.trim();

		return !wanted.equalsIgnoreCase(running);
	}
}
