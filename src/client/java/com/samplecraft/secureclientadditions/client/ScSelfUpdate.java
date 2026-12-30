package com.samplecraft.secureclientadditions.client;

import java.nio.file.Path;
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

		Path own = ownJar();

		// Die Entscheidung steht in SelfUpdate.plan - sie kann ohne das Spiel geprueft
		// werden. Hier wird nur ausgefuehrt, was der Plan sagt.
		SelfUpdate.Plan plan = SelfUpdate.plan(config, SecureClientAdditions.version(),
				ModPackRepository.downloadsDisabled(), own != null);

		String wanted = SelfUpdate.wantedVersion(config);

		switch (plan) {
			case NOTHING:
				return;
			case NO_SOURCE:
				SecureClientAdditions.LOGGER.warn("The mod pack names the version {} of the mod, "
						+ "but no address - the mod is not updated", wanted);
				return;
			case NO_HASH:
				// Without a hash the new file cannot be checked. It is not installed -
				// otherwise a wrong file would take the place of the running mod.
				SecureClientAdditions.LOGGER.warn("The mod pack names the version {} of the mod, "
						+ "but no SHA-256 - the mod is not updated", wanted);
				return;
			case DOWNLOADS_OFF:
				SecureClientAdditions.LOGGER.info("The downloads are switched off - the mod is not updated");
				return;
			case NO_JAR:
				return;
			default:
				break;
		}

		Optional<ScConfig.AllowedEntry> found = SelfUpdate.entry(config);

		if (found.isEmpty()) {
			return;
		}

		ScConfig.AllowedEntry allowed = found.get();

		ModPackRepository repository = ScConfigService.get().repository();
		Optional<byte[]> content = fetch(allowed, repository);

		if (content.isEmpty()) {
			SecureClientAdditions.LOGGER.warn("The version {} of the mod is not available - "
					+ "the running version {} stays", wanted, SecureClientAdditions.version());
			return;
		}

		byte[] data = content.get();

		if (!allowed.matchesHash(hash(data))) {
			SecureClientAdditions.LOGGER.warn("The version {} of the mod has the hash {} instead of {} - "
					+ "it is not installed", wanted, hash(data), allowed.sha256());
			return;
		}

		if (!write(own, data)) {
			return;
		}

		SecureClientAdditions.LOGGER.info("The mod was updated from {} to {} - the game is restarted",
				SecureClientAdditions.version(), wanted);

		restart(client);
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

			// Die Datei, aus der die Mod wirklich geladen wurde. Das ist die gleiche
			// Bestimmung, die auch fuer die Pruefung der Artefakte benutzt wird.
			Path own = InstalledArtefacts.modFile(container.get());

			if (own == null) {
				SecureClientAdditions.LOGGER.warn("The file of the mod is unknown - it is not updated");
				return null;
			}

			// Der Ordner, aus dem der Loader seine Mods wirklich liest. Das ist nicht
			// immer <Spielverzeichnis>/mods: ein Launcher kann dem Loader mit
			// -Dfabric.modsFolder (Fabric) oder -Dnrc.modsFolder (Forge, NeoForge)
			// einen eigenen Ordner geben. Der offizielle NoRisk-Launcher macht das.
			// Wuerde hier der Ordner des Spiels geprueft, wuerde sich die Mod in einem
			// NoRisk-Profil nie selbst aktualisieren.
			Path mods = InstalledArtefacts.modsDirectory();

			// Der zweite Weg, auf dem der Loader seine Mods bekommt, ist die
			// Systemeigenschaft fabric.addMods (Forge und NeoForge: nrc.addMods). Der
			// offizielle NoRisk-Launcher haendiert dem Loader damit eine Listendatei: die
			// Mods des Profils aus seinem Mod-Cache und die Mods, die der Spieler in den
			// Mods-Ordner der Instanz gelegt hat. Eine Mod, die von dort geladen wurde,
			// ist im Spiel - auch wenn sie nicht im Ordner der Mods liegt. Sie darf sich
			// deshalb selbst aktualisieren.
			if (!ModsFolder.liesIn(own, mods) && !InstalledArtefacts.isLoadedFrom(own)) {
				SecureClientAdditions.LOGGER.info("The mod is not a file that the loader reads - "
						+ "it is not updated");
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
		return SelfUpdate.replace(own, data);
	}

	/**
	 * Fetches the new version of the mod from the address of the mod pack.
	 *
	 * <p>This is the only file the client ever downloads - the mod itself. Every other
	 * file of the player stays untouched: what does not fit is reported to him, and he
	 * changes it himself.</p>
	 *
	 * @param entry the entry of the mod itself in the allow list
	 * @param repository the repository of the mod pack, for the path in the repository
	 * @return the content of the file, or empty when it could not be fetched
	 */
	public static Optional<byte[]> fetch(ScConfig.AllowedEntry entry, ModPackRepository repository) {
		if (repository == null || entry == null) {
			return Optional.empty();
		}

		if (entry.url() != null && !entry.url().isBlank()) {
			return repository.fetchUrl(entry.url().trim());
		}

		if (entry.file() != null && !entry.file().isBlank()) {
			return repository.fetch(entry.file().trim());
		}

		return Optional.empty();
	}

	/** The SHA-256 of a byte array, as lower-case hex. */
	public static String hash(byte[] data) {
		try {
			byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(data);

			StringBuilder builder = new StringBuilder(digest.length * 2);

			for (byte b : digest) {
				builder.append(String.format("%02x", b & 0xff));
			}

			return builder.toString();
		} catch (Exception e) {
			return "";
		}
	}

	/** Restarts the game with the same command line, so that the new version of the mod is used. */
	public static void restart(Minecraft client) {
		String commandLine = ProcessHandle.current().info().commandLine().orElse("");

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

	/** Splits a command line into its parts, honouring quotes. */
	private static String[] splitCommand(String commandLine) {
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
