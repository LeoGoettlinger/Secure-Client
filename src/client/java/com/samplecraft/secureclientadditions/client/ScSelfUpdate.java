package com.samplecraft.secureclientadditions.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;

import com.samplecraft.secureclientadditions.ModsFolder;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.ModPackRepository;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;
import com.samplecraft.secureclientadditions.config.SelfUpdate;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;

/**
 * Updates the mod itself from the mod pack.
 *
 * <p>If the allow list of the mod pack names another version of this mod, the new file is
 * downloaded from the address in the mod pack, checked against the hash of the allow list and
 * written over the jar of the running mod. The new version is used after the restart that
 * follows.</p>
 */
public final class ScSelfUpdate {
	/** Whether the update was already tried in this session. */
	private static boolean tried;

	private ScSelfUpdate() {
	}

	/**
	 * Checks the mod pack for another version of this mod.
	 *
	 * <p>The update is done once per session and works for every player - it concerns the mod
	 * itself and not the player.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @param client the client
	 */
	public static void check(ScConfig.Data config, Minecraft client) {
		if (tried) {
			return;
		}

		if (ScConfigService.get().lastFetch() <= 0) {
			// The configuration of the mod pack is not loaded yet - the check is made again
			// in a moment.
			return;
		}

		tried = true;

		Optional<ScConfig.AllowedEntry> found = SelfUpdate.entry(config);

		if (found.isEmpty()) {
			return;
		}

		ScConfig.AllowedEntry allowed = found.get();

		if (!SelfUpdate.needsUpdate(config, SecureClientAdditions.version())) {
			// The mod pack names the version that is running.
			return;
		}

		String wanted = SelfUpdate.wantedVersion(config);

		if (!allowed.hasSource()) {
			SecureClientAdditions.LOGGER.warn("The mod pack names the version {} of the mod, "
					+ "but no address - the mod is not updated", wanted);
			return;
		}

		if (!SelfUpdate.isUpdatable(allowed)) {
			// Without a hash the new file cannot be checked. It is not installed -
			// otherwise a wrong file would take the place of the running mod.
			SecureClientAdditions.LOGGER.warn("The mod pack names the version {} of the mod, "
					+ "but no SHA-256 - the mod is not updated", wanted);
			return;
		}

		if (ModPackRepository.downloadsDisabled()) {
			SecureClientAdditions.LOGGER.info("The downloads are switched off - the mod is not updated");
			return;
		}

		Path own = ownJar();

		if (own == null) {
			return;
		}

		ModPackRepository repository = ScConfigService.get().repository();
		Optional<byte[]> content = ScResetter.fetch(allowed, repository);

		if (content.isEmpty()) {
			SecureClientAdditions.LOGGER.warn("The version {} of the mod is not available - "
					+ "the running version {} stays", wanted, SecureClientAdditions.version());
			return;
		}

		byte[] data = content.get();

		if (!allowed.matchesHash(ScResetter.hash(data))) {
			SecureClientAdditions.LOGGER.warn("The version {} of the mod has the hash {} instead of {} - "
					+ "it is not installed", wanted, ScResetter.hash(data), allowed.sha256());
			return;
		}

		if (!write(own, data)) {
			return;
		}

		SecureClientAdditions.LOGGER.info("The mod was updated from {} to {} - the game is restarted",
				SecureClientAdditions.version(), wanted);

		ScResetter.restart(client);
	}

	/**
	 * The jar of the running mod.
	 *
	 * <p>Only a mod that lies in the mods folder of the game is updated. A mod that was started
	 * from a development environment is never touched.</p>
	 */
	private static Path ownJar() {
		try {
			Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(SelfUpdate.MOD_ID);

			if (container.isEmpty()) {
				SecureClientAdditions.LOGGER.warn("The mod is not known to the loader - it is not updated");
				return null;
			}

			List<Path> roots = container.get().getRootPaths();

			if (roots.isEmpty()) {
				SecureClientAdditions.LOGGER.warn("The mod has no file - it is not updated");
				return null;
			}

			Path own = roots.get(0);
			Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");

			if (!ModsFolder.liesIn(own, mods)) {
				SecureClientAdditions.LOGGER.info("The mod does not lie in the mods folder {} - "
						+ "it is not updated", mods);
				return null;
			}

			return own;
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("Could not find the jar of the mod: {}", t.toString());
			return null;
		}
	}

	/** Writes the new file over the jar of the running mod. */
	private static boolean write(Path own, byte[] data) {
		Path temporary = own.resolveSibling(own.getFileName() + ".new");

		try {
			Files.write(temporary, data);

			try {
				Files.move(temporary, own, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				// On Windows the running jar can be locked. Then the old jar is deleted and
				// the new one takes its place - the game only reads the jar at the start.
				Files.deleteIfExists(own);
				Files.move(temporary, own, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.error("Could not write the new version of the mod: {}", e.toString());

			// A leftover file would be read as a mod at the next start.
			try {
				Files.deleteIfExists(temporary);
			} catch (IOException ignored) {
				// Nothing to do - the file stays in the mods folder.
			}

			return false;
		}

		return true;
	}
}
