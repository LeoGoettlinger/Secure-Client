package com.samplecraft.secureclientadditions.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.samplecraft.secureclientadditions.CleanupHelper;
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
	/** Guards against two resets that run at the same time. */
	private static final java.util.concurrent.atomic.AtomicBoolean resetting =
			new java.util.concurrent.atomic.AtomicBoolean();

	private ScResetter() {
	}

	/** Performs the reset and restarts the game. */
	public static void reset(Minecraft client, ScConfig.Data config, ArtefactChecker.Result result) {
		if (result.violations().isEmpty()) {
			return;
		}

		// The check runs when the configuration is loaded and again in the tick handler.
		// Both must not block the same file at the same time.
		if (!resetting.compareAndSet(false, true)) {
			SecureClientAdditions.LOGGER.info("A reset is already running - it is not started again");
			return;
		}

		if (com.samplecraft.secureclientadditions.config.AdminSettings.get().dryRun()) {
			// The administrator of the client wants to see what would happen - nothing is
			// changed on the disk.
			for (ArtefactChecker.Violation violation : result.violations()) {
				SecureClientAdditions.LOGGER.warn("Testlauf - not allowed {}: {} (nichts wurde geaendert)",
						violation.kind().label(), violation);
			}

			resetting.set(false);
			return;
		}

		ModPackRepository repository = ScConfigService.get().repository();

		ArtefactChecker.Blocking blocking = blockNotAllowed(result.violations());
		List<Path> restored = config.restoreMissingFiles() ? syncAllowedFiles(config, repository) : List.of();

		// A report does not change anything: the file stays where it is. The finding is
		// written into the log and sent to the server.
		for (ArtefactChecker.Violation report : result.reports()) {
			SecureClientAdditions.LOGGER.warn("Reported not allowed {}: {} (the file is not touched)",
					report.kind().label(), report);
		}

		boolean agentRunning = hasRunningAgent(result.violations());

		if (!blocking.failed().isEmpty() || agentRunning) {
			// Something that is not allowed keeps running in the game. That is the case when
			// an agent was found: an agent is already part of the running process and cannot
			// be taken out of it. The game must not go on - the player could simply close
			// this screen and play with it. A restart would only lead to the same violation
			// again, because the command line of the game still names the agent, so the game
			// is stopped instead.
			SecureClientAdditions.LOGGER.error(
					"The violations could not be blocked - the game is stopped, because a not allowed "
							+ "file would keep running");
			client.execute(() -> client.gui.setScreen(new ScResetScreen(result.violations(), true)));

			if (!blocking.pending().isEmpty()) {
				// The files that are locked by the running game are renamed after the game
				// has stopped. The game is not started again - the player starts it once
				// more, without the agent in the command line.
				startCleanupHelper(blocking.pending(), "", false);
			}

			client.stop();
			return;
		}

		if (!blocking.hasFiles() && restored.isEmpty()) {
			// Nothing was changed - the files are only reported. The game goes on.
			SecureClientAdditions.LOGGER.warn("The findings were only reported - no file was changed");
			resetting.set(false);
			return;
		}

		SecureClientAdditions.LOGGER.warn("The client was set to the allowed state, restarting the game ...");
		SecureClientAdditionsClient.requestRestart();

		client.execute(() -> {
			client.gui.setScreen(new ScResetScreen(result.violations(), false));
			restart(client, blocking.pending());
		});
	}

	/**
	 * Whether an agent that is not allowed is already part of the running game.
	 *
	 * <p>An agent is started with {@code -javaagent} and cannot be taken out of the running
	 * process. The file is renamed, but the game has to be stopped in any case.</p>
	 *
	 * @param violations the violations that were found
	 * @return whether an agent keeps running
	 */
	private static boolean hasRunningAgent(List<ArtefactChecker.Violation> violations) {
		for (ArtefactChecker.Violation violation : violations) {
			if (violation.action() == com.samplecraft.secureclientadditions.ArtefactAction.BLOCK
					&& violation.kind() == InstalledArtefacts.Kind.AGENT) {
				return true;
			}
		}

		return false;
	}

	/** Blocks every artefact that is not on the allow list. */
	private static ArtefactChecker.Blocking blockNotAllowed(List<ArtefactChecker.Violation> violations) {
		List<InstalledArtefacts.Artefact> artefacts = new ArrayList<>();
		artefacts.addAll(InstalledArtefacts.mods());
		artefacts.addAll(InstalledArtefacts.resourcePacks());
		artefacts.addAll(InstalledArtefacts.shaders());
		artefacts.addAll(InstalledArtefacts.injections());

		return ArtefactChecker.blockViolations(violations, artefacts);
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

		// The mods kommen in den Ordner, aus dem der Loader sie wirklich nimmt. Das ist
		// nicht immer der mods-Ordner des Spielverzeichnisses: ein Launcher kann dem Loader
		// mit fabric.modsFolder einen eigenen Ordner geben. Eine Mod, die an der falschen
		// Stelle liegt, wird vom Loader nicht geladen.
		Path directory = "mods".equals(folder)
				? InstalledArtefacts.modsDirectory()
				: FabricLoader.getInstance().getGameDir().resolve(folder);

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

			if (entry.isLauncherOwned()) {
				// The launcher of the player is in charge of the file. The official
				// NoRisk launcher keeps the mods of the official packs in its own mod
				// cache and puts the mods of a mod pack into the mods folder of the
				// instance. The client must not install such a file as well: the game
				// refuses to start with two copies of the same mod, and the player would
				// not be able to play at all.
				//
				// The file is still checked - the name, and the hash and the version when
				// the allow list names them. A player who replaces the file with a cheat
				// is caught that way.
				SecureClientAdditions.LOGGER.info("The entry for {} belongs to the launcher - "
						+ "the file is not installed by the client", entry.name());
				continue;
			}

			String targetName = entry.targetName();

			if (targetName.isBlank()) {
				// The target of the entry is not a plain file name - the mod pack would
				// write the file outside of the mods folder. The mod is not installed.
				SecureClientAdditions.LOGGER.warn("The entry for {} has no usable target name - "
						+ "the file is not installed", entry.name());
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

			if (!target.getParent().equals(directory)) {
				// The target must be a plain file name in the folder of the mods. Anything
				// else would write the file somewhere else on the computer.
				SecureClientAdditions.LOGGER.warn("The target {} of the entry for {} lies outside "
						+ "of {} - the file is not installed", targetName, entry.name(), directory);
				continue;
			}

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
		restart(client, List.of());
	}

	/**
	 * Restarts the game.
	 *
	 * @param pending files that are locked by the running game and are deleted after the game
	 *     has stopped
	 */
	static void restart(Minecraft client, List<Path> pending) {
		String commandLine = ProcessHandle.current().info().commandLine().orElse("");

		if (!pending.isEmpty() && startCleanupHelper(pending, commandLine)) {
			// The helper waits for the game to stop, deletes the files and starts the new
			// instance. The game must not start it itself, that would happen too early.
			client.stop();
			return;
		}

		try {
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

	/**
	 * Starts the helper that deletes the locked files after the game has stopped.
	 *
	 * @return whether the helper could be started
	 */
	private static boolean startCleanupHelper(List<Path> pending, String commandLine) {
		return startCleanupHelper(pending, commandLine, true);
	}

	/**
	 * Starts the helper that deletes the locked files after the game has stopped.
	 *
	 * @param pending the files that are deleted
	 * @param commandLine the command line of the new instance of the game
	 * @param restart whether the game is started again after the deletion
	 * @return whether the helper could be started
	 */
	private static boolean startCleanupHelper(List<Path> pending, String commandLine, boolean restart) {
		try {
			Path own = InstalledArtefacts.modJar(SecureClientAdditions.MOD_ID);

			if (own == null) {
				SecureClientAdditions.LOGGER.error("The jar of the mod is unknown - the locked files "
						+ "cannot be removed after the game has stopped");
				return false;
			}

			List<String> command = new ArrayList<>();
			command.add(javaExecutable());
			command.add("-cp");
			command.add(own.toString());
			command.add(CleanupHelper.class.getName());
			command.add("--pid");
			command.add(String.valueOf(ProcessHandle.current().pid()));
			command.add("--cwd");
			command.add(FabricLoader.getInstance().getGameDir().toString());

			for (Path file : pending) {
				command.add("--block");
				command.add(file.toString());
			}

			if (!restart) {
				command.add("--no-restart");
			}

			command.add("--");
			command.addAll(List.of(splitCommand(commandLine)));

			new ProcessBuilder(command)
					.directory(FabricLoader.getInstance().getGameDir().toFile())
					.inheritIO()
					.start();

			SecureClientAdditions.LOGGER.info("The locked files are removed after the game has stopped, "
					+ "the game is started again afterwards");

			return true;
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.error("Could not start the cleanup helper", e);
			return false;
		}
	}

	/** The java executable of the running game. */
	private static String javaExecutable() {
		String command = ProcessHandle.current().info().command().orElse("");

		if (!command.isBlank()) {
			return command;
		}

		String name = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")
				? "java.exe"
				: "java";

		return Path.of(System.getProperty("java.home"), "bin", name).toString();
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
