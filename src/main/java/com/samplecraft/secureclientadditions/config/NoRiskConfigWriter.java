package com.samplecraft.secureclientadditions.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Writes the config files of the mod pack into the game directory. This is used to force the
 * config files that the mod pack defines, for example the settings of the NoRisk Client.
 *
 * <p>The NoRisk modules are not switched off here. That happens on the server alone, which
 * sends the payload of the official NoRisk Client server API to the players that use the
 * NoRisk Client.</p>
 */
public final class NoRiskConfigWriter {
	private NoRiskConfigWriter() {
	}

	/**
	 * Writes every config file the mod pack defines into the game directory. Existing files are
	 * overwritten, so the mod pack always wins over a manually changed file.
	 */
	public static void applyForcedConfigs(ScConfig.Data config, ModPackRepository repository) {
		for (ScConfig.ForcedConfig forced : config.forcedConfigFiles()) {
			write(forced, repository);
		}
	}

	private static void write(ScConfig.ForcedConfig forced, ModPackRepository repository) {
		Optional<String> content = repository.fetchText(forced.path());

		if (content.isEmpty()) {
			SecureClientAdditions.LOGGER.warn("Forced config file {} is not available in the mod pack", forced.path());
			return;
		}

		Path target = resolveTarget(forced.target());

		if (target == null) {
			SecureClientAdditions.LOGGER.warn("The target {} of the forced config file {} lies outside "
					+ "of the game directory - it is not written", forced.target(), forced.path());
			return;
		}

		try {
			Files.createDirectories(target.getParent());
			Files.writeString(target, content.get(), StandardCharsets.UTF_8);
			SecureClientAdditions.LOGGER.info("Forced config file written: {}", target);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.error("Could not write the forced config file {}", target, e);
		}
	}

	/**
	 * Resolves a target path of the mod pack relative to the game directory.
	 *
	 * <p>The target may point into a subfolder of the game directory, but it must stay
	 * inside it. The target comes from the mod pack, and a target that leaves the game
	 * directory would write a file anywhere on the computer of the player.</p>
	 *
	 * @param target the target of the mod pack
	 * @return the path, or {@code null} when the target lies outside of the game directory
	 */
	public static Path resolveTarget(String target) {
		Path gameDirectory = FabricLoader.getInstance().getGameDir();

		return ConfigPaths.inside(gameDirectory, target);
	}
}
