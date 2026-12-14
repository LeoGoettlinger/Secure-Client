package com.samplecraft.secureclientadditions.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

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

	/**
	 * What the client does with the version that the mod pack names.
	 *
	 * <p>The decision is made without the game, so that every step of it can be checked on
	 * its own. The order of the steps matters: a mod pack that names a version without an
	 * address is reported as that and not as a missing hash.</p>
	 */
	public enum Plan {
		/** The mod pack names no other version - nothing is done. */
		NOTHING,

		/** The new version is downloaded, checked and written over the old jar. */
		UPDATE,

		/** The mod pack names the version but no address - the mod is not updated. */
		NO_SOURCE,

		/** The mod pack names the version but no SHA-256 - the file could not be checked. */
		NO_HASH,

		/** The downloads are switched off - the mod is not updated. */
		DOWNLOADS_OFF,

		/** The jar of the mod is unknown or lies outside of the mods folder. */
		NO_JAR
	}

	/**
	 * Decides what the client does with the version that the mod pack names.
	 *
	 * @param config the configuration of the mod pack
	 * @param runningVersion the version that is running
	 * @param downloadsDisabled whether the download of files is switched off
	 * @param jarKnown whether the jar of the running mod was found
	 * @return what the client does
	 */
	public static Plan plan(ScConfig.Data config, String runningVersion, boolean downloadsDisabled,
			boolean jarKnown) {
		Optional<ScConfig.AllowedEntry> found = entry(config);

		if (found.isEmpty()) {
			return Plan.NOTHING;
		}

		if (!needsUpdate(config, runningVersion)) {
			return Plan.NOTHING;
		}

		ScConfig.AllowedEntry allowed = found.get();

		if (!allowed.hasSource()) {
			return Plan.NO_SOURCE;
		}

		if (!isUpdatable(allowed)) {
			return Plan.NO_HASH;
		}

		if (downloadsDisabled) {
			return Plan.DOWNLOADS_OFF;
		}

		if (!jarKnown) {
			return Plan.NO_JAR;
		}

		return Plan.UPDATE;
	}

	/**
	 * Writes the new file over the jar of the running mod.
	 *
	 * <p>The new file is first written next to the old one and then moved over it. On Windows
	 * the jar of a running mod is locked - there the old file is deleted first and the new one
	 * takes its place. The game reads the jar only at the start, so that is not a problem.</p>
	 *
	 * <p>Before the old file is deleted, a copy of it is kept. If the new file then cannot be
	 * put in its place, the copy is restored - a lost jar would leave the player without this
	 * mod, and without the mod without the protection.</p>
	 *
	 * <p>If anything goes wrong, the leftover files are deleted. A file that is left behind
	 * would be read as a mod at the next start.</p>
	 *
	 * @param own the jar of the running mod
	 * @param data the content of the new version
	 * @return whether the new version was written
	 */
	public static boolean replace(Path own, byte[] data) {
		if (own == null || data == null) {
			return false;
		}

		// The extensions are not ".jar" - the loader only reads files that end with ".jar",
		// so the helper files are never loaded as a mod.
		Path temporary = own.resolveSibling(own.getFileName() + ".new");
		Path backup = own.resolveSibling(own.getFileName() + ".old");

		try {
			Files.write(temporary, data);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.error("Could not write the new version of the mod: {}",
					e.toString());

			deleteQuietly(temporary);

			return false;
		}

		try {
			Files.move(temporary, own, StandardCopyOption.REPLACE_EXISTING);
			return true;
		} catch (IOException e) {
			// On Windows the running jar is locked and cannot be written over. The way
			// around it is to delete it first - the game only reads the jar at the start.
			SecureClientAdditions.LOGGER.info("The jar of the mod is locked - it is replaced "
					+ "the other way: {}", e.toString());
		}

		boolean kept = false;

		try {
			if (Files.exists(own)) {
				Files.copy(own, backup, StandardCopyOption.REPLACE_EXISTING);
				kept = true;
				Files.delete(own);
			}

			Files.move(temporary, own, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.error("Could not replace the jar of the mod: {}",
					e.toString());

			if (kept) {
				// The old jar is put back, so that the game still starts with the mod.
				try {
					Files.copy(backup, own, StandardCopyOption.REPLACE_EXISTING);
					kept = false;
				} catch (IOException ignored) {
					// The copy stays in the mods folder - it can be restored by hand.
					SecureClientAdditions.LOGGER.error("The jar of the mod could not be restored: {}",
							ignored.toString());
				}
			}

			deleteQuietly(temporary);

			if (!kept) {
				deleteQuietly(backup);
			}

			return false;
		}

		deleteQuietly(backup);

		return true;
	}

	/** Deletes a file and ignores a failure. */
	private static void deleteQuietly(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException ignored) {
			// Nothing to do - the file stays in the mods folder.
		}
	}
}
