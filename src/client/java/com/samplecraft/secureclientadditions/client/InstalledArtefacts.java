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

import com.samplecraft.secureclientadditions.ModInfo;
import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;

/**
 * Collects every artefact that is installed in the client: mods, resource packs, shaders and
 * injected agents. Every artefact is described by its name, its version and the SHA-256 hash of
 * the file it was loaded from.
 */
public final class InstalledArtefacts {
	/** Id prefix of resource packs that live in the resource pack folder. */
	private static final String FILE_PREFIX = "file/";

	/** Id prefix of resource packs that were downloaded by the game. */
	private static final String DOWNLOADED_PREFIX = "downloaded/";

	/** A single installed file (mod jar, resource pack, shader pack, agent, ...). */
	public record Artefact(
			Kind kind,
			String name,
			String id,
			String version,
			String sha256,
			Path file
	) {
		/** The name of the file the artefact was loaded from. */
		public String fileName() {
			return file == null ? "" : file.getFileName().toString();
		}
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

	/**
	 * Returns every resource pack that is currently enabled.
	 *
	 * <p>Only the packs that the player actually selected are reported - a pack that lies in the
	 * resource pack folder but is switched off is harmless. Packs that are provided by a mod are
	 * not reported either, they are part of the mod itself and are checked with the mods.</p>
	 */
	public static List<Artefact> resourcePacks() {
		List<Artefact> artefacts = new ArrayList<>();
		Path directory = FabricLoader.getInstance().getGameDir().resolve("resourcepacks");

		PackRepository repository;

		try {
			repository = Minecraft.getInstance().getResourcePackRepository();
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("Could not read the selected resource packs: {}", e.toString());
			return artefacts;
		}

		if (repository == null) {
			return artefacts;
		}

		for (Pack pack : repository.getSelectedPacks()) {
			String id = pack.getId();

			if (id == null || !isUserResourcePack(id)) {
				continue;
			}

			String title = pack.getTitle() == null ? id : pack.getTitle().getString();
			Path file = null;

			if (id.startsWith(FILE_PREFIX)) {
				Path candidate = directory.resolve(id.substring(FILE_PREFIX.length()));

				if (Files.isRegularFile(candidate)) {
					file = candidate.toAbsolutePath();
				}
			}

			artefacts.add(new Artefact(Kind.RESOURCE_PACK, title, id, "", file == null ? "" : hash(file), file));
		}

		return artefacts;
	}

	/**
	 * Whether the pack comes from the resource pack folder of the player. Packs that are built
	 * into the game or that are provided by a mod cannot be removed by the mod and are therefore
	 * not part of the check.
	 */
	private static boolean isUserResourcePack(String id) {
		return id.startsWith(FILE_PREFIX) || id.startsWith(DOWNLOADED_PREFIX);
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

	/**
	 * Returns the jar of the mod with the given id.
	 *
	 * @param id the id of the mod
	 * @return the jar of the mod or {@code null} if it is unknown
	 */
	public static Path modJar(String id) {
		try {
			Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(id);

			if (container.isEmpty()) {
				return null;
			}

			return modFile(container.get());
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * Returns the jar file a mod was loaded from.
	 *
	 * <p>The loader hands out the paths <em>inside</em> the jar - a virtual file system that
	 * has nothing to do with the file system of the operating system. The jar itself is
	 * therefore looked up in the mods folder, by the id of the mod. A mod that was loaded
	 * from a directory - a development environment or the java runtime of the loader - has
	 * no file that belongs to it, and {@code null} is returned.</p>
	 */
	public static Path modFile(ModContainer container) {
		try {
			for (Path path : container.getRootPaths()) {
				if (Files.isRegularFile(path)) {
					return path.toAbsolutePath();
				}
			}
		} catch (Exception e) {
			return null;
		}

		String id = null;

		try {
			id = container.getMetadata().getId();
		} catch (Exception e) {
			return null;
		}

		return modJarInModsFolder(id);
	}

	/**
	 * Looks for the jar of a mod in the mods folder of the game.
	 *
	 * @param modId the id of the mod
	 * @return the jar of the mod or {@code null} if it is not in the mods folder
	 */
	public static Path modJarInModsFolder(String modId) {
		if (modId == null || modId.isBlank()) {
			return null;
		}

		Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");

		if (!Files.isDirectory(mods)) {
			return null;
		}

		try (var stream = Files.list(mods)) {
			for (Path file : stream.toList()) {
				if (!Files.isRegularFile(file)) {
					continue;
				}

				if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
					continue;
				}

				Optional<String> metadata = readModMetadata(file);

				if (metadata.isEmpty()) {
					continue;
				}

				if (modId.equals(ModInfo.idOf(metadata.get()))) {
					return file.toAbsolutePath();
				}
			}
		} catch (Exception e) {
			return null;
		}

		return null;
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
		return ModInfo.read(jar);
	}
}
