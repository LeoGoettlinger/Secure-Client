package com.samplecraft.secureclientadditions;

import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The paths that say who owns an installed file.
 *
 * <p>The ownership of a file is read from its path:</p>
 *
 * <ul>
 *   <li>the cache of the mod belongs to the mod - the mod may download the file again,</li>
 *   <li>the folder the launcher gave the loader with {@code fabric.modsFolder} and the files
 *       the launcher handed to the loader with {@code fabric.addMods} belong to the launcher -</li>
 *   <li>everything in the game directory belongs to the player - the mods folder, the resource
 *       packs and the shaders,</li>
 *   <li>everything else belongs to the installation - the java runtime, the libraries of the
 *       loader and the agents of the system.</li>
 * </ul>
 *
 * <p>The files of the launcher are read from the list file that the launcher hands to the
 * loader: the official launcher keeps the mods of a pack in its own mod cache and names them
 * in that file. A file of the launcher is therefore known exactly and not only guessed from
 * the name of a folder.</p>
 *
 * <p>The class is pure: it only compares paths and can be tested without a running game.</p>
 */
public record ArtefactOwnership(
		Path gameDirectory,
		Path loaderModsFolder,
		Path playerModsFolder,
		Path secureClientCache,
		List<Path> launcherFiles) {

	/**
	 * Creates the ownership.
	 *
	 * @param gameDirectory the directory of the game
	 * @param loaderModsFolder the folder the loader takes its mods from
	 * @param playerModsFolder the mods folder of the game - the place where the player
	 *     puts his own mods
	 * @param secureClientCache the cache of the mod itself
	 * @param launcherFiles the files the launcher handed to the loader
	 */
	public ArtefactOwnership {
		gameDirectory = normalize(gameDirectory);
		loaderModsFolder = normalize(loaderModsFolder);
		playerModsFolder = normalize(playerModsFolder);
		secureClientCache = normalize(secureClientCache);

		Set<Path> files = new LinkedHashSet<>();

		if (launcherFiles != null) {
			for (Path file : launcherFiles) {
				Path normalized = normalize(file);

				if (normalized != null) {
					files.add(normalized);
				}
			}
		}

		launcherFiles = List.copyOf(files);
	}

	/**
	 * Who owns the given file.
	 *
	 * @param file the file in question
	 * @return the owner of the file
	 */
	public ArtefactOwner ownerOf(Path file) {
		Path normalized = normalize(file);

		if (normalized == null) {
			// A file without a path cannot be touched at all - an agent that was started
			// from a library of the system for example.
			return ArtefactOwner.INSTALLATION;
		}

		if (liesIn(normalized, this.secureClientCache)) {
			return ArtefactOwner.SECURE_CLIENT;
		}

		if (this.launcherFiles.contains(normalized)) {
			return ArtefactOwner.LAUNCHER;
		}

		if (liesIn(normalized, this.loaderModsFolder) && loaderHasItsOwnFolder()) {
			// The launcher gives the loader a folder of its own below the mods folder
			// of the game - that is what the official NoRisk launcher does with
			// "mods/nrc-<version>-fabric". Everything in that folder belongs to the
			// launcher. Without such a folder the loader takes its mods from the mods
			// folder of the game, and those mods belong to the player.
			return ArtefactOwner.LAUNCHER;
		}

		if (liesIn(normalized, this.gameDirectory)) {
			return ArtefactOwner.PLAYER;
		}

		return ArtefactOwner.INSTALLATION;
	}

	/**
	 * Whether the launcher gave the loader a folder of its own.
	 *
	 * <p>That is the case when the folder the loader reads is a subfolder of the mods
	 * folder of the game and not the mods folder itself.</p>
	 *
	 * @return whether the loader has a folder of its own
	 */
	public boolean loaderHasItsOwnFolder() {
		if (this.loaderModsFolder == null || this.playerModsFolder == null) {
			return false;
		}

		return !this.loaderModsFolder.equals(this.playerModsFolder)
				&& this.loaderModsFolder.startsWith(this.playerModsFolder);
	}

	/**
	 * Whether the file belongs to the launcher of the player.
	 *
	 * <p>Such a file is never deleted, never replaced, never restored and never blocked: the
	 * launcher is in charge of it and may update it at any time.</p>
	 *
	 * @param file the file in question
	 * @return whether the file belongs to the launcher
	 */
	public boolean isLauncherFile(Path file) {
		return ownerOf(file) == ArtefactOwner.LAUNCHER;
	}

	/**
	 * Whether the launcher manages the place the file lies in.
	 *
	 * <p>That is the case for the files that the launcher hands to the loader with
	 * {@code fabric.addMods} - the mods of its own mod cache - and for the files in the
	 * folder it gave to the loader with {@code fabric.modsFolder}.</p>
	 *
	 * <p><strong>The client must not touch such a file.</strong> The launcher writes its list
	 * file at every start and names the file of the mod cache in it. A file that the client
	 * renamed would simply be downloaded again by the launcher - and the list file would
	 * name a file that does not exist. A mod that the allow list does not name is therefore
	 * only reported, even though it belongs to the player.</p>
	 *
	 * @param file the file in question
	 * @return whether the launcher manages the place the file lies in
	 */
	public boolean isManagedByTheLauncher(Path file) {
		Path normalized = normalize(file);

		if (normalized == null) {
			return false;
		}

		if (this.launcherFiles.contains(normalized)) {
			return true;
		}

		return liesIn(normalized, this.loaderModsFolder) && loaderHasItsOwnFolder();
	}

	/**
	 * Whether the file lies in the given folder.
	 *
	 * @param file the file in question
	 * @param folder the folder
	 * @return whether the file lies in the folder
	 */
	public static boolean liesIn(Path file, Path folder) {
		if (file == null || folder == null) {
			return false;
		}

		return file.startsWith(folder);
	}

	/**
	 * Normalises a path, so that two paths can be compared.
	 *
	 * @param path the path in question
	 * @return the absolute path or {@code null} if the path cannot be read
	 */
	public static Path normalize(Path path) {
		if (path == null) {
			return null;
		}

		try {
			return path.toAbsolutePath().normalize();
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * The files of the launcher that lie outside of the game directory.
	 *
	 * <p>The official launcher keeps the mods of a pack in its own mod cache and hands them to
	 * the loader with the system property {@code fabric.addMods}. The property either names
	 * the files directly or names a list file with one path per line. The files that lie
	 * outside of the game directory come from the launcher - the files in the game directory
	 * are the mods of the player.</p>
	 *
	 * @param addMods the value of the system property
	 * @param gameDirectory the directory of the game
	 * @return the files of the launcher
	 */
	public static List<Path> launcherFiles(String addMods, Path gameDirectory) {
		Set<Path> files = new LinkedHashSet<>();

		if (addMods == null || addMods.isBlank()) {
			return List.of();
		}

		Path game = normalize(gameDirectory);
		String separator = java.util.regex.Pattern.quote(java.io.File.pathSeparator);

		for (String entry : addMods.split(separator)) {
			if (entry.isBlank()) {
				continue;
			}

			if (!entry.startsWith("@")) {
				Path file = normalize(Path.of(entry));

				if (file != null && !liesIn(file, game)) {
					files.add(file);
				}

				continue;
			}

			// A list file names one mod per line.
			Path list;

			try {
				list = Path.of(entry.substring(1));
			} catch (Exception e) {
				continue;
			}

			try {
				for (String line : java.nio.file.Files.readAllLines(list)) {
					String name = line.trim();

					if (name.isEmpty() || name.startsWith("#")) {
						continue;
					}

					Path file = normalize(Path.of(name));

					if (file != null && !liesIn(file, game)) {
						files.add(file);
					}
				}
			} catch (Exception e) {
				// The list of the launcher cannot be read - the ownership is then read
				// from the paths alone.
			}
		}

		return List.copyOf(files);
	}

	/**
	 * The files of the launcher that lie outside of the game directory, whichever loader it is.
	 *
	 * <p>The official launcher hands the mods of a pack to the Fabric loader with
	 * {@code fabric.addMods} and to the Forge and NeoForge loader with {@code nrc.addMods}.
	 * Both are read: on Fabric only the first one is set, and on Forge only the second one.
	 * The list files have different names - {@code nrc_fabric_mods_<Profil>_<Version>.txt} and
	 * {@code nrc_forge_mods_<Profil>_<Version>.txt} - but the property names the file, so the
	 * name itself does not matter.</p>
	 *
	 * @param fabricAddMods the value of {@code fabric.addMods}, may be {@code null}
	 * @param forgeAddMods the value of {@code nrc.addMods}, may be {@code null}
	 * @param gameDirectory the directory of the game
	 * @return the files of the launcher
	 */
	public static List<Path> launcherFiles(String fabricAddMods, String forgeAddMods,
			Path gameDirectory) {
		Set<Path> files = new LinkedHashSet<>(launcherFiles(fabricAddMods, gameDirectory));

		files.addAll(launcherFiles(forgeAddMods, gameDirectory));

		return List.copyOf(files);
	}

	/**
	 * The ownership of the files of a collection.
	 *
	 * @param files the files in question
	 * @return the owners of the files
	 */
	public List<ArtefactOwner> ownersOf(Collection<Path> files) {
		List<ArtefactOwner> owners = new java.util.ArrayList<>();

		if (files != null) {
			for (Path file : files) {
				owners.add(ownerOf(file));
			}
		}

		return owners;
	}
}
