package com.samplecraft.secureclientadditions.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.ModPackRepository;
import com.samplecraft.secureclientadditions.config.ScConfig;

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
		ModPackRepository repository = com.samplecraft.secureclientadditions.config.ScConfigService.get().repository();

		List<ArtefactChecker.Violation> violations = result.violations();

		if (violations.isEmpty()) {
			return;
		}

		removeNotAllowed(config, violations);
		restoreAllowed(config, repository);

		SecureClientAdditions.LOGGER.warn("The client was reset to the allowed state, restarting the game ...");
		SecureClientAdditionsClient.requestRestart();

		client.execute(() -> {
			client.gui.setScreen(new ScResetScreen(violations));
			restart(client);
		});
	}

	/** Removes every artefact that is not on the allow list. */
	private static void removeNotAllowed(ScConfig.Data config, List<ArtefactChecker.Violation> violations) {
		List<InstalledArtefacts.Artefact> artefacts = new java.util.ArrayList<>();
		artefacts.addAll(InstalledArtefacts.mods());
		artefacts.addAll(InstalledArtefacts.resourcePacks());
		artefacts.addAll(InstalledArtefacts.shaders());

		for (ArtefactChecker.Violation violation : violations) {
			for (InstalledArtefacts.Artefact artefact : artefacts) {
				if (artefact.kind() != violation.kind() || !artefact.name().equals(violation.name())) {
					continue;
				}

				delete(artefact.file());
			}
		}
	}

	/**
	 * Downloads every allowed artefact that is missing or has the wrong hash from the mod pack
	 * repository and puts it into the right place.
	 */
	private static void restoreAllowed(ScConfig.Data config, ModPackRepository repository) {
		restore(config.allowedMods(), repository, "mods");
		restore(config.allowedResourcePacks(), repository, "resourcepacks");
		restore(config.allowedShaders(), repository, "shaderpacks");
	}

	private static void restore(List<ScConfig.AllowedEntry> allowed, ModPackRepository repository, String folder) {
		Path directory = FabricLoader.getInstance().getGameDir().resolve(folder);

		for (ScConfig.AllowedEntry entry : allowed) {
			if (entry.file() == null || entry.file().isBlank()) {
				continue;
			}

			String targetName = entry.target() == null || entry.target().isBlank()
					? entry.file()
					: entry.target();

			Path target = directory.resolve(targetName);

			if (Files.isRegularFile(target)) {
				String hash = InstalledArtefacts.hash(target);

				if (entry.matchesHash(hash) && entry.hasHash()) {
					continue;
				}
			}

			java.util.Optional<byte[]> content = repository.fetch(entry.file());

			if (content.isEmpty()) {
				continue;
			}

			try {
				Files.createDirectories(target.getParent());
				Files.write(target, content.get());
				SecureClientAdditions.LOGGER.info("Restored allowed file {}", target);
			} catch (IOException e) {
				SecureClientAdditions.LOGGER.error("Could not restore {}", target, e);
			}
		}
	}

	private static void delete(Path file) {
		if (file == null || !Files.isRegularFile(file)) {
			return;
		}

		try {
			Files.deleteIfExists(file);
			SecureClientAdditions.LOGGER.warn("Removed not allowed file {}", file);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.error("Could not remove {}", file, e);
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
						.directory(current.info().workingDirectory().orElse(FabricLoader.getInstance().getGameDir().toFile()))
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
		java.util.List<String> parts = new java.util.ArrayList<>();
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
