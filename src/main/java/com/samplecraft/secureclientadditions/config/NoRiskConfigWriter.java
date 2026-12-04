package com.samplecraft.secureclientadditions.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Writes the config files of the mod pack into the game directory. This is used to force the
 * NoRisk Client configuration and every other config file the mod pack defines.
 */
public final class NoRiskConfigWriter {
	public static final String CONFIG_DIR = "config";
	public static final String NORISK_CONFIG_DIR = "config/norisk";
	public static final String NORISK_FUNCTIONS_FILE = "config/norisk/disabled-functions.json";

	private NoRiskConfigWriter() {
	}

	/** The directory the config files are written to. */
	public static Path configDirectory() {
		return FabricLoader.getInstance().getGameDir().resolve(CONFIG_DIR);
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

		try {
			Files.createDirectories(target.getParent());
			Files.writeString(target, content.get(), StandardCharsets.UTF_8);
			SecureClientAdditions.LOGGER.info("Forced config file written: {}", target);
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.error("Could not write the forced config file {}", target, e);
		}
	}

	/**
	 * Disables the NoRisk Client functions the mod pack lists. The information is written into
	 * the NoRisk config folder so that the NoRisk Client itself disables them.
	 */
	public static void applyDisabledFunctions(ScConfig.Data config) {
		List<String> disabled = config.disabledNoriskFunctions();

		if (disabled.isEmpty()) {
			return;
		}

		Path target = FabricLoader.getInstance().getGameDir().resolve(NORISK_FUNCTIONS_FILE);

		try {
			Files.createDirectories(target.getParent());

			StringBuilder builder = new StringBuilder();
			builder.append("{\n  \"disabledFunctions\": [\n");

			for (int i = 0; i < disabled.size(); i++) {
				builder.append("    \"").append(disabled.get(i).replace("\"", "\\\"")).append('"');

				if (i < disabled.size() - 1) {
					builder.append(',');
				}

				builder.append('\n');
			}

			builder.append("  ]\n}\n");
			Files.writeString(target, builder.toString(), StandardCharsets.UTF_8);
			SecureClientAdditions.LOGGER.info("Disabled NoRisk functions: {}", String.join(", ", disabled));
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.error("Could not write the disabled NoRisk functions", e);
		}
	}

	/** Resolves a target path of the mod pack relative to the game directory. */
	public static Path resolveTarget(String target) {
		Path gameDirectory = FabricLoader.getInstance().getGameDir();
		Path path = Path.of(target);

		if (path.isAbsolute()) {
			return path;
		}

		return gameDirectory.resolve(path);
	}
}
