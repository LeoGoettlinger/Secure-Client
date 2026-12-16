package com.samplecraft.secureclientadditions;

import java.nio.file.Path;

/**
 * The folder the loader takes its mods from.
 *
 * <p>Normally that is the {@code mods} folder of the game. A launcher can tell the loader to
 * use another folder with the system property {@code fabric.modsFolder}. The official NoRisk
 * launcher does exactly that: it gives the loader a folder of its own below the mods folder
 * of the game, {@code mods/nrc-<Version>-fabric} (with a short suffix for a shared
 * profile).</p>
 *
 * <p>For Forge and NeoForge the official launcher uses its own property
 * {@code nrc.modsFolder} - its Forge loader reads that one, not the Fabric one. The mod
 * itself only runs on Fabric, but it must not mistake the folder of a Forge profile for
 * the folder of the player: the folder of the launcher belongs to the launcher, and a mod
 * of the player in the mods folder of the game belongs to the player.</p>
 *
 * <p>Everything that looks for the mods of the player has to ask here. A mod that checks the
 * wrong folder would either leave a hack client in the game or - in the case of the mod
 * itself - lock itself out of its own update.</p>
 */
public final class ModsFolder {
	/** The property the Fabric loader reads to find the mods folder. */
	public static final String PROPERTY = "fabric.modsFolder";

	/**
	 * The property the Forge and NeoForge loader of the official launcher reads to find the
	 * mods folder.
	 *
	 * <p>Its source sets {@code nrc.modsFolder} for {@code ModLoader::Forge} and
	 * {@code ModLoader::NeoForge} and {@code fabric.modsFolder} for Fabric.</p>
	 */
	public static final String PROPERTY_FORGE = "nrc.modsFolder";

	private ModsFolder() {
	}

	/**
	 * The folder the loader takes its mods from.
	 *
	 * <p>The property of the loader wins over the game directory: a launcher that sets it
	 * keeps its mods there, and the loader reads them from there. The path is made absolute
	 * and normalised, so it can be compared with the path of a mod.</p>
	 *
	 * @param property the value of the property, may be {@code null} or empty
	 * @param gameDirectory the game directory, used when the loader has no own folder
	 * @return the folder with the mods of the game
	 */
	public static Path resolve(String property, Path gameDirectory) {
		if (property != null && !property.isBlank()) {
			try {
				return Path.of(property).toAbsolutePath().normalize();
			} catch (Exception e) {
				// A broken path must not stop the game - the game directory is used instead.
				SecureClientAdditions.LOGGER.warn("The mods folder {} could not be read: {}",
						property, e.toString());
			}
		}

		if (gameDirectory == null) {
			return null;
		}

		return gameDirectory.resolve("mods").toAbsolutePath().normalize();
	}

	/**
	 * The folder the loader takes its mods from, whichever loader it is.
	 *
	 * <p>The official launcher gives the Fabric loader the folder with
	 * {@code fabric.modsFolder} and the Forge and NeoForge loader the folder with
	 * {@code nrc.modsFolder}. Both are read: on Fabric only the first one is set, and on
	 * Forge only the second one - so reading both finds the folder of the launcher in every
	 * case, and never a folder that does not exist.</p>
	 *
	 * @param fabricProperty the value of {@code fabric.modsFolder}, may be {@code null}
	 * @param forgeProperty the value of {@code nrc.modsFolder}, may be {@code null}
	 * @param gameDirectory the game directory, used when the loader has no own folder
	 * @return the folder with the mods of the game
	 */
	public static Path resolve(String fabricProperty, String forgeProperty, Path gameDirectory) {
		Path folder = resolve(fabricProperty, gameDirectory);

		if (forgeProperty == null || forgeProperty.isBlank()) {
			return folder;
		}

		Path forge = resolve(forgeProperty, null);

		if (forge == null) {
			return folder;
		}

		// The property of the loader that is actually set wins. If both are set - the
		// launcher sets only one - the folder of the game would be the wrong answer, so the
		// property that is set is used.
		if (fabricProperty == null || fabricProperty.isBlank()) {
			return forge;
		}

		return folder;
	}

	/**
	 * Whether the file lies in the folder with the mods of the game.
	 *
	 * <p>This is the question the mod asks about itself before it replaces its own jar: only
	 * a mod that lies in the folder the loader reads may be updated there. A mod that was
	 * started from a development environment lies somewhere else and is never touched.</p>
	 *
	 * @param file the file in question
	 * @param modsFolder the folder with the mods of the game
	 * @return whether the file lies in that folder
	 */
	public static boolean liesIn(Path file, Path modsFolder) {
		if (file == null || modsFolder == null) {
			return false;
		}

		try {
			return file.toAbsolutePath().normalize().startsWith(modsFolder);
		} catch (Exception e) {
			return false;
		}
	}
}
