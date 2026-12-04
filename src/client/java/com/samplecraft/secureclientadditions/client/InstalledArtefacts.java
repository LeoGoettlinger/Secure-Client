package com.samplecraft.secureclientadditions.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;

/**
 * Collects every artefact that is installed in the client: mods, resource packs, shaders and
 * injected agents. Every artefact is described by its name, its version and the SHA-256 hash of
 * the file it was loaded from.
 */
public final class InstalledArtefacts {
	/** A single installed file (mod jar, resource pack, shader pack, agent, ...). */
	public record Artefact(
			Kind kind,
			String name,
			String id,
			String version,
			String sha256,
			Path file
	) {
	}

	public enum Kind {
		MOD("Mod"),
		RESOURCE_PACK("Resource Pack"),
		SHADER("Shader"),
		AGENT("Injection"),
		OTHER("Datei");

		private final String label;

		Kind(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}

	private InstalledArtefacts() {
	}

	/** Returns every installed mod of the client. */
	public static List<Artefact> mods() {
		List<Artefact> artefacts = new ArrayList<>();

		for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
			ModMetadata metadata = container.getMetadata();
			Path file = modFile(container);
			Artefact artefact = new Artefact(
					Kind.MOD,
					metadata.getName(),
					metadata.getId(),
					metadata.getVersion().getFriendlyString(),
					file == null ? "" : hash(file),
					file
			);

			artefacts.add(artefact);
		}

		return artefacts;
	}

	/** Returns every resource pack that is currently enabled. */
	public static List<Artefact> resourcePacks() {
		List<Artefact> artefacts = new ArrayList<>();
		Path directory = FabricLoader.getInstance().getGameDir().resolve("resourcepacks");

		if (!Files.isDirectory(directory)) {
			return artefacts;
		}

		try (var stream = Files.list(directory)) {
			for (Path file : stream.toList()) {
				if (!Files.isRegularFile(file)) {
					continue;
				}

				String name = file.getFileName().toString();
				artefacts.add(new Artefact(Kind.RESOURCE_PACK, name, name, "", hash(file), file));
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not read the resource pack folder: {}", e.toString());
		}

		return artefacts;
	}

	/** Returns every shader pack that is installed. */
	public static List<Artefact> shaders() {
		List<Artefact> artefacts = new ArrayList<>();
		Path directory = FabricLoader.getInstance().getGameDir().resolve("shaderpacks");

		if (!Files.isDirectory(directory)) {
			return artefacts;
		}

		try (var stream = Files.list(directory)) {
			for (Path file : stream.toList()) {
				if (!Files.isRegularFile(file)) {
					continue;
				}

				String name = file.getFileName().toString();
				artefacts.add(new Artefact(Kind.SHADER, name, name, "", hash(file), file));
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not read the shader folder: {}", e.toString());
		}

		return artefacts;
	}

	/**
	 * Returns every injected agent. Injections are java agents that are attached to the client
	 * with {@code -javaagent} and are therefore able to change the game from the outside.
	 */
	public static List<Artefact> injections() {
		List<Artefact> artefacts = new ArrayList<>();
		List<String> arguments;

		try {
			arguments = java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments();
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("Could not read the JVM arguments: {}", e.toString());
			return artefacts;
		}

		for (String argument : arguments) {
			String lower = argument.toLowerCase(Locale.ROOT);

			if (!lower.startsWith("-javaagent:") && !lower.startsWith("-agentpath:") && !lower.startsWith("-agentlib:")) {
				continue;
			}

			String value = argument.substring(argument.indexOf(':') + 1);
			String name = value;
			Path file = null;

			int equals = value.indexOf('=');

			if (equals >= 0) {
				name = value.substring(0, equals);
			}

			Path candidate = Path.of(name);

			if (Files.isRegularFile(candidate)) {
				file = candidate.toAbsolutePath();
			}

			artefacts.add(new Artefact(Kind.AGENT, file == null ? name : file.getFileName().toString(),
					name, "", file == null ? "" : hash(file), file));
		}

		return artefacts;
	}

	/** Returns the jar file a mod was loaded from. */
	public static Path modFile(ModContainer container) {
		try {
			List<Path> paths = container.getRootPaths();

			if (paths.isEmpty()) {
				return null;
			}

			Path path = paths.get(0);

			if (Files.isRegularFile(path)) {
				return path.toAbsolutePath();
			}

			// The mod lives inside a jar - use the jar itself.
			Path parent = path;

			while (parent != null && !Files.isRegularFile(parent)) {
				parent = parent.getParent();
			}

			return parent;
		} catch (Exception e) {
			return null;
		}
	}

	/** Calculates the SHA-256 hash of a file. */
	public static String hash(Path file) {
		if (file == null || !Files.isRegularFile(file)) {
			return "";
		}

		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");

			try (InputStream stream = Files.newInputStream(file)) {
				byte[] buffer = new byte[16384];
				int read;

				while ((read = stream.read(buffer)) > 0) {
					digest.update(buffer, 0, read);
				}
			}

			return HexFormat.of().formatHex(digest.digest());
		} catch (IOException | NoSuchAlgorithmException e) {
			SecureClientAdditions.LOGGER.warn("Could not hash {}: {}", file, e.toString());
			return "";
		}
	}

	/** Reads the {@code fabric.mod.json} of a mod jar. */
	public static Optional<String> readModMetadata(Path jar) {
		if (jar == null || !Files.isRegularFile(jar)) {
			return Optional.empty();
		}

		try (JarFile jarFile = new JarFile(jar.toFile())) {
			ZipEntry entry = jarFile.getEntry("fabric.mod.json");

			if (entry == null) {
				return Optional.empty();
			}

			try (InputStream stream = jarFile.getInputStream(entry)) {
				return Optional.of(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
			}
		} catch (IOException e) {
			return Optional.empty();
		}
	}
}
