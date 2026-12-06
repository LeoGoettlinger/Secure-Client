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
import com.samplecraft.secureclientadditions.config.SelfUpdate;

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

		// The mods that are already installed. A mod must not be installed a second time under
		// another name - the game refuses to start with two copies of the same mod.
		List<InstalledArtefacts.Artefact> installed = installedMods();

		for (ScConfig.AllowedEntry entry : allowed) {
			if (!entry.hasSource()) {
				continue;
			}

			if (isThisMod(entry)) {
				// The mod replaces itself - see ScSelfUpdate. It must not be installed a
				// second time here: that would put a second copy of the same mod into the
				// mods folder, and the game refuses to start with two copies.
				continue;
			}

			String targetName = entry.targetName();

			if (targetName.isBlank()) {
				continue;
			}

			if (!entry.isDownloadable()) {
				// Without a hash the file cannot be checked. It is not downloaded -
				// otherwise a wrong file would end up in the game.
				SecureClientAdditions.LOGGER.warn("The entry for {} has no SHA-256 - the file is not downloaded",
						entry.name());
				continue;
			}

			Path target = directory.resolve(targetName);

			if (isAlreadyInstalled(entry, installed, target)) {
				continue;
			}

			Optional<byte[]> content = fetch(entry, repository);

			if (content.isEmpty()) {
				SecureClientAdditions.LOGGER.warn("The file {} is not available", sourceOf(entry));
				continue;
			}

			byte[] data = content.get();
			String hash = hash(data);

			if (!entry.matchesHash(hash)) {
				// The file does not match the hash that the mod pack allows. It is not
				// installed - otherwise a wrong file would end up in the game.
				SecureClientAdditions.LOGGER.warn("The file {} has the hash {} instead of {} and is not installed",
						sourceOf(entry), hash, entry.sha256());
				continue;
			}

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

	/**
	 * The mods that are installed at the moment.
	 *
	 * <p>The list can be empty - outside of a running game there is no Fabric loader that could
	 * name the installed mods.</p>
	 */
	private static List<InstalledArtefacts.Artefact> installedMods() {
		try {
			return InstalledArtefacts.mods();
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("Could not read the installed mods: {}", t.toString());
			return List.of();
		}
	}

	/**
	 * Whether the mod of an entry is already installed.
	 *
	 * <p>The official launcher installs the mods of a pack under the name that the pack gives
	 * them. If such a mod is already there, it must not be installed a second time - the game
	 * does not start with two copies of the same mod.</p>
	 */
	/** Whether the entry names this mod itself. */
	private static boolean isThisMod(ScConfig.AllowedEntry entry) {
		return SelfUpdate.namesThisMod(entry.id(), entry.name())
				|| SelfUpdate.namesThisMod(entry.modId(), null);
	}

	private static boolean isAlreadyInstalled(ScConfig.AllowedEntry entry,
			List<InstalledArtefacts.Artefact> installed, Path target) {
		for (InstalledArtefacts.Artefact artefact : installed) {
			if (!entry.matchesName(artefact.id()) && !entry.matchesName(artefact.name())) {
				continue;
			}

			if (artefact.file() != null && artefact.file().equals(target)) {
				// It is the same file - it is updated further down.
				return false;
			}

			SecureClientAdditions.LOGGER.info("The mod {} is already installed as {}",
					entry.name(), artefact.fileName());

			return true;
		}

		return false;
	}

	/**
	 * Downloads the file of an entry.
	 *
	 * <p>An address is used when the entry has one - that is how the NoRisk mods come from the
	 * official NoRisk repositories. Otherwise the file is taken from the mod pack repository.</p>
	 */
	static Optional<byte[]> fetch(ScConfig.AllowedEntry entry, ModPackRepository repository) {
		if (entry.url() != null && !entry.url().isBlank()) {
			return repository.fetchUrl(entry.url());
		}

		return repository.fetch(entry.file());
	}

	/** The address a file comes from, for the log. */
	private static String sourceOf(ScConfig.AllowedEntry entry) {
		if (entry.url() != null && !entry.url().isBlank()) {
			return entry.url();
		}

		return entry.file();
	}

	/** Calculates the SHA-256 hash of a byte array. */
	static String hash(byte[] data) {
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
