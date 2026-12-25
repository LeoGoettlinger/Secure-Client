package com.samplecraft.secureclientadditions.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.samplecraft.secureclientadditions.ArtefactOwnership;
import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.HashCache;
import com.samplecraft.secureclientadditions.JvmInjection;
import com.samplecraft.secureclientadditions.ModInfo;
import com.samplecraft.secureclientadditions.ModsFolder;
import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.ModOrigin;


/**
 * Collects every artefact that is installed in the client: mods, resource packs, shaders and
 * injected agents. Every artefact is described by its name, its version and the SHA-256 hash of
 * the file it was loaded from.
 */
public final class InstalledArtefacts {
	/** Whether the folder with the mods was already written into the log. */
	private static boolean reported;

	/**
	 * The cache of the hashes.
	 *
	 * <p>Without it every jar of the pack has to be read again for every report and for
	 * every opening of the admin menu - with fifty mods that takes seconds. The cache
	 * remembers the hash of a file together with its size, its time and a fingerprint
	 * of its content, so that a file that was not changed does not have to be read
	 * again - and a file that was replaced does not get the old hash.</p>
	 */
	private static HashCache cache;

	/** The cache of the hashes, read when it is needed. */
	private static synchronized HashCache cache() {
		if (cache == null) {
			cache = HashCache.read(cacheFile());
		}

		return cache;
	}

	/** The file of the cache of the hashes. */
	public static Path cacheFile() {
		return gameDirectory().resolve("secure-client-additions").resolve("cache")
				.resolve(HashCache.FILE_NAME);
	}

	/**
	 * Writes the cache of the hashes.
	 *
	 * <p>It is written when the game ends, so that the next start does not have to read
	 * all the jar files again.</p>
	 */
	public static void saveCache() {
		HashCache current = cache;

		if (current != null) {
			current.write();
		}
	}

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

	/**
	 * Returns every installed mod of the client.
	 *
	 * <p>The mods that lie inside another jar - the so called nested mods - are not
	 * listed. They are part of the jar that holds them: their file is the jar of the
	 * mod that carries them, and the hash of that jar is the proof that the content
	 * has not been exchanged. Listing them again would say the same thing twice and
	 * would fill the report and the allow list with names like "core" or "Fabric API
	 * Base", which no allow list can ever name.</p>
	 */
	public static List<Artefact> mods() {
		List<Artefact> artefacts = new ArrayList<>();

		for (ModContainer container : modContainers()) {
			// Eine kaputte Datei darf die ganze Liste nicht zerstoeren: die anderen
			// Mods muessen weiterhin geprueft werden. Sonst wuerde ein einziges
			// unlesbares Jar die Pruefung beenden - und der Spieler behielte einen
			// Client, den niemand mehr sieht.
			try {
				if (isNested(container)) {
					continue;
				}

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
			} catch (Throwable t) {
				SecureClientAdditions.LOGGER.warn("A mod could not be read: {}", t.toString(), t);
			}
		}

		return artefacts;
	}

	/**
	 * Every jar of the instance that the loader was handed - loaded or not.
	 *
	 * <p>The loaded mods are not the whole instance: a jar can lie in the mods folder
	 * without being loaded (built for another version of the game or of the loader,
	 * switched off, a duplicate). The draft of the allow list is made from the whole
	 * instance, so it reads these jars as well - with the {@code fabric.mod.json} of
	 * each jar, the same way {@code scripts/generate_allowlist.py} reads the mods
	 * folder of an installed instance. The sources and dev jars are left out: they
	 * are not mods that run.</p>
	 *
	 * <p>The folders are the ones of {@link #candidateJars()} - the folder of the
	 * loader and the files of {@code fabric.addMods} - plus the mods folder of the
	 * game, which the launcher also loads from. A jar that the loader loaded stands
	 * in this list as well; who calls this merges the two by the path.</p>
	 *
	 * @return the jars of the instance, without the nested mods of a loaded jar
	 */
	public static List<Artefact> instanceMods() {
		Map<Path, Artefact> byPath = new LinkedHashMap<>();

		List<Path> jars = new ArrayList<>(candidateJars());
		jars.addAll(jarsIn(gameDirectory().resolve("mods")));

		for (Path jar : jars) {
			try {
				if (jar == null || !Files.isRegularFile(jar)) {
					continue;
				}

				String fileName = jar.getFileName() == null ? "" : jar.getFileName().toString();
				String lower = fileName.toLowerCase(Locale.ROOT);

				if (lower.endsWith("-sources.jar") || lower.endsWith("-dev.jar")) {
					continue;
				}

				Path path = jar.toAbsolutePath().normalize();

				if (byPath.containsKey(path)) {
					continue;
				}

				Optional<String> metadata = readModMetadata(path);
				String id = metadata.map(ModInfo::idOf).orElse(null);
				String name = metadata.map(ModInfo::nameOf).orElse(null);

				if (name == null || name.isBlank()) {
					name = id != null && !id.isBlank() ? id : fileName;
				}

				String version = metadata.map(ModInfo::versionOf).orElse("");

				byPath.put(path, new Artefact(Kind.MOD, name, id == null ? "" : id,
						version == null ? "" : version, hash(path), path));
			} catch (Throwable t) {
				SecureClientAdditions.LOGGER.warn("A jar of the instance could not be read: {}",
						t.toString());
			}
		}

		return new ArrayList<>(byPath.values());
	}

	/**
	 * Every jar in the given folder, sorted by the name of the file.
	 *
	 * @param directory the folder
	 * @return the jars of the folder
	 */
	static List<Path> jarsIn(Path directory) {
		List<Path> jars = new ArrayList<>();

		if (directory == null || !Files.isDirectory(directory)) {
			return jars;
		}

		try (var stream = Files.list(directory)) {
			for (Path file : stream.toList()) {
				if (isJar(file)) {
					jars.add(file.toAbsolutePath().normalize());
				}
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not read the folder {}: {}", directory,
					e.toString());
		}

		jars.sort(java.util.Comparator.comparing(
				file -> file.getFileName().toString().toLowerCase(Locale.ROOT)));

		return jars;
	}

	/**
	 * The file names of the mods that the {@code .noriskpack} of the administrator
	 * names - the proof that the launcher delivers them.
	 *
	 * <p>The pack is a zip with the profile and the files under {@code overrides/}.
	 * The mods of the administrator land under {@code overrides/mods/}. They are read
	 * from every {@code .noriskpack} file that lies in the game directory - the
	 * administrator puts the export there when he builds the allow list in the game.
	 * Without such a file the set is empty, and the draft falls back to the path of
	 * the file alone, as before.</p>
	 *
	 * @return the file names of the mods of the pack, never {@code null}
	 */
	public static Set<String> noriskpackModFiles() {
		Set<String> files = new LinkedHashSet<>();
		Path game = gameDirectory();

		if (!Files.isDirectory(game)) {
			return files;
		}

		try (var stream = Files.list(game)) {
			for (Path file : stream.toList()) {
				if (Files.isRegularFile(file)
						&& file.getFileName().toString().toLowerCase(Locale.ROOT)
								.endsWith(".noriskpack")) {
					files.addAll(modFilesOfNoriskpack(file));
				}
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not read the game directory: {}",
					e.toString());
		}

		return files;
	}

	/**
	 * The file names under {@code overrides/mods/} of a {@code .noriskpack} archive.
	 *
	 * @param archive the archive of the pack
	 * @return the file names, empty when the archive cannot be read
	 */
	static Set<String> modFilesOfNoriskpack(Path archive) {
		Set<String> files = new LinkedHashSet<>();

		if (archive == null || !Files.isRegularFile(archive)) {
			return files;
		}

		try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive.toFile())) {
			java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zip.entries();

			while (entries.hasMoreElements()) {
				String name = entries.nextElement().getName();

				if (name == null || !name.startsWith("overrides/mods/") || name.endsWith("/")) {
					continue;
				}

				String fileName = name.substring(name.lastIndexOf('/') + 1);

				if (!fileName.isBlank()) {
					files.add(fileName);
				}
			}
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("The .noriskpack {} could not be read: {}", archive,
					e.toString());
		}

		return files;
	}

	/**
	 * Whether the mod lies inside the jar of another mod.
	 *
	 * @param container the mod of the loader
	 * @return whether it is a nested mod
	 */
	public static boolean isNested(ModContainer container) {
		if (container == null) {
			return false;
		}

		try {
			ModOrigin origin = container.getOrigin();

			return origin != null && origin.getKind() == ModOrigin.Kind.NESTED;
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * Returns every resource pack that is installed.
	 *
	 * <p>Every pack in the resource pack folder of the player is reported - not only the ones
	 * that are switched on. A pack that is merely in the folder can be switched on at any
	 * time, and then it would be in the game without the server knowing anything about it.
	 * Packs that are provided by a mod are not reported - they are part of the mod itself
	 * and are checked with the mods.</p>
	 *
	 * <p>The packs that the server sent are not reported. They lie in the download folder of
	 * the game and belong to the server, not to the player: a server that sends a pack must
	 * not be broken by the check of a client. A player who wants such a pack for good copies
	 * it into the resource pack folder - and then it is a file of the player and it is
	 * checked like every other one.</p>
	 */
	public static List<Artefact> resourcePacks() {
		return resourcePacksIn(gameDirectory().resolve("resourcepacks"));
	}

	/**
	 * Every resource pack in the given folder.
	 *
	 * @param directory the folder of the player
	 * @return the packs of the folder
	 */
	static List<Artefact> resourcePacksIn(Path directory) {
		List<Artefact> artefacts = new ArrayList<>();

		// Every pack in the folder of the player. The name of the file is used, so that the
		// allow list names the file and not the title of the pack.
		if (Files.isDirectory(directory)) {
			try (var stream = Files.list(directory)) {
				for (Path file : stream.toList()) {
					if (!Files.isRegularFile(file)) {
						continue;
					}

					String name = file.getFileName().toString();

					if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
						continue;
					}

					artefacts.add(new Artefact(Kind.RESOURCE_PACK, name, name, "", hash(file),
							file.toAbsolutePath().normalize()));
				}
			} catch (IOException e) {
				SecureClientAdditions.LOGGER.warn("Could not read the resource pack folder: {}",
						e.toString());
			}
		}

		return artefacts;
	}

	/** Returns every shader pack that is installed. */
	public static List<Artefact> shaders() {
		return shadersIn(gameDirectory().resolve("shaderpacks"));
	}

	/**
	 * Every shader pack in the given folder.
	 *
	 * @param directory the folder of the player
	 * @return the shaders of the folder
	 */
	static List<Artefact> shadersIn(Path directory) {
		List<Artefact> artefacts = new ArrayList<>();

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

		// The injections that do not come from an agent file: classes that are put in front
		// of the class path of the game, a replaced class loader, a program that is started
		// when the game crashes, or options that are smuggled into the virtual machine
		// through an environment variable.
		for (JvmInjection.Injection injection : JvmInjection.findInGame(gameDirectory())) {
			artefacts.add(new Artefact(Kind.AGENT, injection.name(), injection.detail(), "",
					injection.file() == null ? "" : hash(injection.file()), injection.file()));
		}

		return artefacts;
	}

	/** The directory of the game. */
	/**
	 * The paths that say who owns an installed file.
	 *
	 * <p>The files of the launcher are read from the list file that the launcher hands to
	 * the loader with {@code fabric.addMods}. Everything else is read from the path of the
	 * file: the cache of the mod belongs to the mod, the folder of the loader belongs to the
	 * launcher, the game directory belongs to the player and everything else belongs to the
	 * installation.</p>
	 *
	 * @return the ownership of the installed files
	 */
	public static ArtefactOwnership ownership() {
		Path game = gameDirectory();
		Path cache = game.resolve("secure-client-additions").resolve("cache").resolve("mod_cache");

		// The official launcher hands the mods of a pack to the Fabric loader with
		// "fabric.addMods" and to the Forge and NeoForge loader with "nrc.addMods". Both are
		// read: on Fabric only the first one is set, and on Forge only the second one.
		List<Path> launcherFiles = ArtefactOwnership.launcherFiles(
				System.getProperty("fabric.addMods"), System.getProperty("nrc.addMods"), game);

		return new ArtefactOwnership(game, modsDirectory(), game.resolve("mods"), cache, launcherFiles);
	}

	static Path gameDirectory() {
		try {
			return FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
		} catch (Exception e) {
			return Path.of(".").toAbsolutePath().normalize();
		}
	}

	/**
	 * The mods that the loader knows.
	 *
	 * <p>The loader is not always ready - before the game starts it throws. Then
	 * there are no mods, and the check finds nothing. That is better than a crash
	 * in the middle of the menu.</p>
	 *
	 * @return the mods of the loader
	 */
	private static List<ModContainer> modContainers() {
		try {
			return new ArrayList<>(FabricLoader.getInstance().getAllMods());
		} catch (Exception e) {
			return List.of();
		}
	}

	/**
	 * The mod with the given id.
	 *
	 * @param id the id of the mod
	 * @return the mod, or nothing when the loader does not know it
	 */
	private static Optional<ModContainer> modContainer(String id) {
		try {
			return FabricLoader.getInstance().getModContainer(id);
		} catch (Exception e) {
			return Optional.empty();
		}
	}

	/**
	 * Returns the jar of the mod with the given id.
	 *
	 * @param id the id of the mod
	 * @return the jar of the mod or {@code null} if it is unknown
	 */
	public static Path modJar(String id) {
		try {
			Optional<ModContainer> container = modContainer(id);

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
	 * <p>The origin of a mod is the place where it was installed - the jar file itself. The
	 * root paths on the other hand point <em>into</em> the jar: they belong to a virtual file
	 * system that has nothing to do with the file system of the operating system, so the jar
	 * cannot be found in them. A mod that was loaded from a directory - a development
	 * environment or the java runtime of the loader - has no file that belongs to it, and
	 * {@code null} is returned.</p>
	 */
	public static Path modFile(ModContainer container) {
		try {
			ModOrigin origin = container.getOrigin();

			if (origin != null && origin.getKind() == ModOrigin.Kind.PATH) {
				for (Path path : origin.getPaths()) {
					if (Files.isRegularFile(path)) {
						return path.toAbsolutePath().normalize();
					}
				}
			}
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("Could not read the origin of a mod: {}", e.toString());
		}

		try {
			for (Path path : container.getRootPaths()) {
				if (Files.isRegularFile(path)) {
					return path.toAbsolutePath().normalize();
				}
			}
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("Could not read the root paths of a mod: {}", e.toString());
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
	 * The folder the loader takes its mods from.
	 *
	 * <p>Normally that is the {@code mods} folder of the game, but the loader can be told to
	 * use another folder with the system property {@code fabric.modsFolder}. Launchers like
	 * the official NoRisk launcher do exactly that: they keep the mods of a profile in a
	 * folder of their own.</p>
	 *
	 * @return the folder with the mods of the game
	 */
	public static Path modsDirectory() {
		Path folder = ModsFolder.resolve(System.getProperty(ModsFolder.PROPERTY),
				System.getProperty(ModsFolder.PROPERTY_FORGE),
				gameDirectory());

		if (!reported && folder != null) {
			reported = true;

			// The folder is written into the log once. A launcher that hands the loader
			// another folder (the official NoRisk launcher does that with
			// -Dfabric.modsFolder) must be visible in the log: otherwise it looks as if
			// the mod checked <gameDir>/mods while it checked the folder of the launcher.
			SecureClientAdditions.LOGGER.info("The mods of the game are in {}", folder);
		}

		return folder;
	}

	/**
	 * Looks for the jar of a mod in the folders the loader takes its mods from.
	 *
	 * @param modId the id of the mod
	 * @return the jar of the mod or {@code null} if it is not in one of these folders
	 */
	public static Path modJarInModsFolder(String modId) {
		if (modId == null || modId.isBlank()) {
			return null;
		}

		for (Path file : candidateJars()) {
			Optional<String> metadata = readModMetadata(file);

			if (metadata.isEmpty()) {
				continue;
			}

			if (modId.equals(ModInfo.idOf(metadata.get()))) {
				return file.toAbsolutePath().normalize();
			}
		}

		return null;
	}

	/**
	 * Every jar the loader could have taken a mod from: the jars of the mods folder and the
	 * jars that are named in the system property {@code fabric.addMods}.
	 *
	 * @return the jars that are checked
	 */
	static List<Path> candidateJars() {
		List<Path> jars = new ArrayList<>();
		Path mods = modsDirectory();

		if (Files.isDirectory(mods)) {
			try (var stream = Files.list(mods)) {
				for (Path file : stream.toList()) {
					if (isJar(file)) {
						jars.add(file);
					}
				}
			} catch (Exception e) {
				SecureClientAdditions.LOGGER.warn("Could not read the mods folder: {}", e.toString());
			}
		}

		String addMods = System.getProperty("fabric.addMods");

		// The official launcher hands the mods of a pack to the Forge and NeoForge loader
		// with "nrc.addMods" and to the Fabric loader with "fabric.addMods". Both are
		// read: on Fabric only the first one is set, and on Forge only the second one.
		String forgeAddMods = System.getProperty("nrc.addMods");

		for (String property : new String[] {addMods, forgeAddMods}) {
			if (property == null || property.isBlank()) {
				continue;
			}

			for (String entry : property.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
				if (entry.isBlank()) {
					continue;
				}

				Path path;

				try {
					path = Path.of(entry.startsWith("@") ? entry.substring(1) : entry);
				} catch (Exception e) {
					continue;
				}

				if (entry.startsWith("@")) {
					// A list file names one mod per line.
					try {
						for (String line : Files.readAllLines(path)) {
							String name = line.trim();

							if (name.isEmpty() || name.startsWith("#")) {
								continue;
							}

							Path file = Path.of(name);

							if (isJar(file)) {
								jars.add(file);
							}
						}
					} catch (Exception e) {
						SecureClientAdditions.LOGGER.warn("The mod list {} could not be read: {}",
								path, e.toString());
					}

					continue;
				}

				if (isJar(path)) {
					jars.add(path);
				}
			}
		}

		return jars;
	}

	/**
	 * Whether the player could have put that file there.
	 *
	 * <p>That is the folder the loader takes its mods from and the mods folder of the game.
	 * Both are needed: the official NoRisk launcher gives the loader a folder of its own with
	 * {@code fabric.modsFolder}, but it puts the mods of a mod pack into the mods folder of
	 * the game. A file in one of them belongs to the player - even if it calls itself
	 * "minecraft".</p>
	 *
	 * @param file the file in question
	 * @return whether the player could have put the file there
	 */
	public static boolean isPlayerModFile(Path file) {
		if (file == null) {
			return false;
		}

		try {
			Path game = gameDirectory();

			return ArtefactRules.isPlayerModFile(file, modsDirectory(), game.resolve("mods"));
		} catch (Exception e) {
			return false;
		}
	}

	/**
	 * Whether the loader takes its mods from that file.
	 *
	 * <p>That is the case for the files in the mods folder and for the files that the
	 * loader was told to load with the system property {@code fabric.addMods} or
	 * {@code nrc.addMods}. The official NoRisk launcher uses those properties: it keeps
	 * the mods of a profile in its own mod cache and hands them to the loader with a list
	 * file, and it puts the mods of a mod pack into the mods folder of the instance. A mod
	 * that was loaded that way is in the game, although it does not lie in the folder of
	 * the mods.</p>
	 *
	 * @param file the file in question
	 * @return whether the loader takes a mod from that file
	 */
	public static boolean isLoadedFrom(Path file) {
		if (file == null) {
			return false;
		}

		Path wanted = file.toAbsolutePath().normalize();

		for (Path jar : candidateJars()) {
			if (jar.toAbsolutePath().normalize().equals(wanted)) {
				return true;
			}
		}

		return false;
	}

	/** Whether a file is a jar. */
	static boolean isJar(Path file) {
		return file != null
				&& Files.isRegularFile(file)
				&& file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar");
	}

	/**
	 * Calculates the SHA-256 hash of a file.
	 *
	 * <p>The cache is asked first. It only answers when the file still has the size and the
	 * time it had when the hash was calculated - a file that was changed is read again.</p>
	 *
	 * @param file the file
	 * @return the hash, or an empty string
	 */
	public static String hash(Path file) {
		if (file == null || !Files.isRegularFile(file)) {
			return "";
		}

		try {
			BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
			HashCache current = cache();

			// Der Fingerabdruck kommt vor dem Hash: der Cache merkt sich damit
			// einen Hash und einen Fingerabdruck, die zur selben Fassung der Datei
			// gehoeren. Wird die Datei zwischen den beiden Schritten gewechselt,
			// passt der Fingerabdruck nicht mehr - der Cache antwortet dann nicht
			// und der Hash wird neu berechnet.
			String fingerprint = HashCache.fingerprint(file);
			String cached = current.cached(file, attributes, fingerprint);

			if (!cached.isBlank()) {
				return cached;
			}

			String hash = HashCache.hash(file);

			if (!hash.isBlank()) {
				current.remember(file, attributes, hash, fingerprint);
			}

			return hash;
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("Could not hash {}: {}", file, e.toString());
			return "";
		}
	}

	/** Reads the {@code fabric.mod.json} of a mod jar. */
	public static Optional<String> readModMetadata(Path jar) {
		return ModInfo.read(jar);
	}
}
