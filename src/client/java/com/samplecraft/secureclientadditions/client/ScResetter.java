package com.samplecraft.secureclientadditions.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.ModPackRepository;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;

/**
 * Resets the client to the state the mod pack allows and restarts the game afterwards.
 *
 * <p>Every artefact that is not allowed is removed, every artefact that should be present but is
 * missing or has the wrong hash is downloaded again from the mod pack repository. Afterwards the
 * game is restarted so that the changes take effect.</p>
 */
public final class ScResetter {
	private ScResetter() {
	}

	/** Performs the reset and restarts the game. */
	public static void reset(Minecraft client, ScConfig.Data config, ArtefactChecker.Result result) {
		if (result.violations().isEmpty()) {
			return;
		}

		ModPackRepository repository = ScConfigService.get().repository();

		List<Path> removed = removeNotAllowed(result.violations());
		List<Path> restored = config.restoreMissingFiles() ? syncAllowedFiles(config, repository) : List.of();

		if (removed.isEmpty() && restored.isEmpty()) {
			// Nothing could be changed. A restart would only lead to the same violation again,
			// so the game is kept open and the player only sees the list of the violations.
			SecureClientAdditions.LOGGER.error(
					"The violations could not be removed - the game is not restarted to avoid a restart loop");
			client.execute(() -> client.gui.setScreen(new ScResetScreen(result.violations())));
			return;
		}

		SecureClientAdditions.LOGGER.warn("The client was reset to the allowed state, restarting the game ...");
		SecureClientAdditionsClient.requestRestart();

		client.execute(() -> {
			client.gui.setScreen(new ScResetScreen(result.violations()));
			restart(client);
		});
	}

	/** Removes every artefact that is not on the allow list. */
	private static List<Path> removeNotAllowed(List<ArtefactChecker.Violation> violations) {
		List<InstalledArtefacts.Artefact> artefacts = new ArrayList<>();
		artefacts.addAll(InstalledArtefacts.mods());
		artefacts.addAll(InstalledArtefacts.resourcePacks());
		artefacts.addAll(InstalledArtefacts.shaders());
		artefacts.addAll(InstalledArtefacts.injections());

		return ArtefactChecker.removeViolations(violations, artefacts);
	}

	/**
	 * Downloads every allowed artefact from the mod pack repository and puts it into the right
	 * place.
	 *
	 * <p>The files are downloaded on every start of the game, so that the client always uses the
	 * current version of the mod pack. A file is only written when its content differs from the
	 * file that is already on the disk, otherwise the game would restart again and again.</p>
	 *
	 * @return the files that were written
	 */
	public static List<Path> syncAllowedFiles(ScConfig.Data config, ModPackRepository repository) {
		List<Path> restored = new ArrayList<>();

		restored.addAll(restore(config.allowedMods(), repository, "mods"));
		restored.addAll(restore(config.allowedResourcePacks(), repository, "resourcepacks"));
		restored.addAll(restore(config.allowedShaders(), repository, "shaderpacks"));

		return restored;
	}

	private static List<Path> restore(List<ScConfig.AllowedEntry> allowed, ModPackRepository repository, String folder) {
		List<Path> restored = new ArrayList<>();
		Path directory = FabricLoader.getInstance().getGameDir().resolve(folder);

		for (ScConfig.AllowedEntry entry : allowed) {
			if (entry.file() == null || entry.file().isBlank()) {
				continue;
			}

			String targetName = entry.target() == null || entry.target().isBlank()
					? Path.of(entry.file()).getFileName().toString()
					: entry.target();

			Path target = directory.resolve(targetName);

			Optional<byte[]> content = repository.fetch(entry.file());

			if (content.isEmpty()) {
				SecureClientAdditions.LOGGER.warn("The file {} is not available in the mod pack", entry.file());
				continue;
			}

			byte[] data = content.get();
			String hash = hash(data);

			if (Files.isRegularFile(target)) {
				String current = InstalledArtefacts.hash(target);

				if (current.equalsIgnoreCase(hash)) {
					// The file on the disk is already the current one.
					continue;
				}
			}

			try {
				Files.createDirectories(target.getParent());
				Files.write(target, data);
				restored.add(target);
				SecureClientAdditions.LOGGER.info("Updated the allowed file {}", target);
			} catch (IOException e) {
				SecureClientAdditions.LOGGER.error("Could not restore {}", target, e);
			}
		}

		return restored;
	}

	/** Calculates the SHA-256 hash of a byte array. */
	private static String hash(byte[] data) {
		try {
			return java.util.HexFormat.of().formatHex(
					java.security.MessageDigest.getInstance("SHA-256").digest(data));
		} catch (java.security.NoSuchAlgorithmException e) {
			return "";
		}
	}

	/**
	 * Restarts the game. The current JVM command line is used to start a new instance, afterwards
	 * the running game is closed.
	 */
	public static void restart(Minecraft client) {
		try {
			ProcessHandle current = ProcessHandle.current();
			String commandLine = current.info().commandLine().orElse("");

			if (!commandLine.isBlank()) {
				new ProcessBuilder(splitCommand(commandLine))
						.directory(FabricLoader.getInstance().getGameDir().toFile())
						.inheritIO()
						.start();

				SecureClientAdditions.LOGGER.info("A new instance of the game was started");
			}
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.error("Could not restart the game", e);
		}

		client.stop();
	}

	/** Splits a command line into its parts. */
	static String[] splitCommand(String commandLine) {
		List<String> parts = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		boolean quoted = false;

		for (int i = 0; i < commandLine.length(); i++) {
			char c = commandLine.charAt(i);

			if (c == '"') {
				quoted = !quoted;
				continue;
			}

			if (c == ' ' && !quoted) {
				if (current.length() > 0) {
					parts.add(current.toString());
					current.setLength(0);
				}

				continue;
			}

			current.append(c);
		}

		if (current.length() > 0) {
			parts.add(current.toString());
		}

		return parts.toArray(new String[0]);
	}
}
