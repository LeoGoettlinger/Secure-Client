package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.samplecraft.secureclientadditions.config.ScConfig;

import org.junit.jupiter.api.Test;

/**
 * Tests who owns an installed file and what the mod does with it.
 *
 * <p>The rule is simple: only the files of the mod pack are maintained by the mod. The files
 * of the launcher are ignored, the files of the player are blocked and never deleted, and
 * the files of the installation are only reported.</p>
 */
class ArtefactOwnershipTest {
	/** A file of the game directory belongs to the player. */
	@Test
	void aFileOfTheGameDirectoryBelongsToThePlayer() {
		ArtefactOwnership ownership = ownership(Path.of("/game"));

		assertEquals(ArtefactOwner.PLAYER, ownership.ownerOf(Path.of("/game/resourcepacks/pack.zip")));
	}

	/**
	 * Without a launcher the loader takes its mods from the mods folder of the game.
	 *
	 * <p>Those mods belong to the player - otherwise nothing would ever be checked.</p>
	 */
	@Test
	void aModOfTheModsFolderBelongsToThePlayerWithoutALauncher() {
		ArtefactOwnership ownership = new ArtefactOwnership(Path.of("/game"), Path.of("/game/mods"),
				Path.of("/game/mods"), Path.of("/game/secure-client-additions/cache/mod_cache"),
				List.of());

		assertEquals(ArtefactOwner.PLAYER, ownership.ownerOf(Path.of("/game/mods/hack.jar")));
	}

	/** The folder the launcher gives the loader belongs to the launcher. */
	@Test
	void aFileOfTheFolderOfTheLoaderBelongsToTheLauncher() {
		ArtefactOwnership ownership = ownership(Path.of("/game"));

		assertEquals(ArtefactOwner.LAUNCHER,
				ownership.ownerOf(Path.of("/game/mods/nrc-26.3-fabric/sodium.jar")));
	}

	/**
	 * A mod of the player stays a mod of the player.
	 *
	 * <p>The launcher puts its own mods into a folder of its own below the mods folder.
	 * The mods that the player puts into the mods folder itself belong to the player and
	 * are blocked when they are not allowed.</p>
	 */
	@Test
	void aModOfTheModsFolderBelongsToThePlayerWithALauncher() {
		ArtefactOwnership ownership = ownership(Path.of("/game"));

		assertEquals(ArtefactOwner.PLAYER, ownership.ownerOf(Path.of("/game/mods/hack.jar")));
	}

	/** The cache of the mod belongs to the mod. */
	@Test
	void aFileOfTheCacheOfTheModBelongsToTheMod() {
		ArtefactOwnership ownership = ownership(Path.of("/game"));

		assertEquals(ArtefactOwner.SECURE_CLIENT, ownership.ownerOf(
				Path.of("/game/secure-client-additions/cache/mod_cache/sodium.jar")));
	}

	/** Everything outside of the game belongs to the installation. */
	@Test
	void aFileOutsideOfTheGameBelongsToTheInstallation() {
		ArtefactOwnership ownership = ownership(Path.of("/game"));

		assertEquals(ArtefactOwner.INSTALLATION,
				ownership.ownerOf(Path.of("/launcher/mod_cache/sodium.jar")));
	}

	/** A file that the launcher names in its list belongs to the launcher. */
	@Test
	void aFileOfTheListOfTheLauncherBelongsToTheLauncher() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path launcherFile = directory.resolve("launcher").resolve("sodium.jar");
		Path list = directory.resolve("launcher").resolve("runtime").resolve("mods.txt");

		Files.createDirectories(list.getParent());
		Files.createDirectories(launcherFile.getParent());
		Files.writeString(launcherFile, "mod");
		Files.writeString(list, launcherFile.toString() + "\n");

		List<Path> launcherFiles = ArtefactOwnership.launcherFiles("@" + list, Path.of("/game"));

		assertEquals(List.of(launcherFile.toAbsolutePath().normalize()), launcherFiles);

		ArtefactOwnership ownership = new ArtefactOwnership(Path.of("/game"),
				Path.of("/game/mods/nrc-26.3-fabric"), Path.of("/game/mods"),
				Path.of("/game/secure-client-additions/cache/mod_cache"), launcherFiles);

		assertEquals(ArtefactOwner.LAUNCHER, ownership.ownerOf(launcherFile));
	}

	/**
	 * A file in the game directory that the launcher names in its list belongs to the
	 * player: the launcher only loads it, it does not manage it.
	 */
	@Test
	void aFileOfTheGameDirectoryInTheListOfTheLauncherBelongsToThePlayer() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path game = directory.resolve("game");
		Path playerFile = game.resolve("mods").resolve("hack.jar");
		Path list = directory.resolve("launcher").resolve("runtime").resolve("mods.txt");

		Files.createDirectories(list.getParent());
		Files.createDirectories(playerFile.getParent());
		Files.writeString(playerFile, "mod");
		Files.writeString(list, playerFile.toString() + "\n");

		List<Path> launcherFiles = ArtefactOwnership.launcherFiles("@" + list, game);

		assertTrue(launcherFiles.isEmpty(), "A file of the game directory is not a file of the launcher");
	}

	/** The files of the launcher are never touched. */
	@Test
	void aFileOfTheLauncherIsNeverTouched() {
		for (ArtefactRules.Verdict verdict : ArtefactRules.Verdict.values()) {
			assertEquals(ArtefactAction.NONE,
					ArtefactRules.actionFor(verdict, ArtefactOwner.LAUNCHER),
					"A file of the launcher is never touched: " + verdict);
		}
	}

	/** A file of the player that is not allowed is blocked - and never deleted. */
	@Test
	void aFileOfThePlayerIsBlocked() {
		assertEquals(ArtefactAction.BLOCK,
				ArtefactRules.actionFor(ArtefactRules.Verdict.NOT_ALLOWED, ArtefactOwner.PLAYER));
		assertEquals(ArtefactAction.BLOCK,
				ArtefactRules.actionFor(ArtefactRules.Verdict.BLOCKED, ArtefactOwner.PLAYER));
		assertEquals(ArtefactAction.BLOCK,
				ArtefactRules.actionFor(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactOwner.PLAYER));
		assertEquals(ArtefactAction.BLOCK,
				ArtefactRules.actionFor(ArtefactRules.Verdict.VERSION_MISMATCH, ArtefactOwner.PLAYER));
	}

	/** A file of the mod pack is downloaded again. */
	@Test
	void aFileOfTheModPackIsRepaired() {
		assertEquals(ArtefactAction.REPAIR,
				ArtefactRules.actionFor(ArtefactRules.Verdict.HASH_MISMATCH, ArtefactOwner.SECURE_CLIENT));
		assertEquals(ArtefactAction.REPAIR,
				ArtefactRules.actionFor(ArtefactRules.Verdict.VERSION_MISMATCH, ArtefactOwner.SECURE_CLIENT));
	}

	/** A file of the installation is only reported. */
	@Test
	void aFileOfTheInstallationIsOnlyReported() {
		assertEquals(ArtefactAction.REPORT,
				ArtefactRules.actionFor(ArtefactRules.Verdict.NOT_ALLOWED, ArtefactOwner.INSTALLATION));
		assertEquals(ArtefactAction.REPORT,
				ArtefactRules.actionFor(ArtefactRules.Verdict.BLOCKED, ArtefactOwner.INSTALLATION));
	}

	/** A file that fits the allow list is left alone. */
	@Test
	void anAllowedFileIsLeftAlone() {
		for (ArtefactOwner owner : ArtefactOwner.values()) {
			assertEquals(ArtefactAction.NONE,
					ArtefactRules.actionFor(ArtefactRules.Verdict.ALLOWED, owner));
		}
	}

	/** The allow list knows better than the path. */
	@Test
	void theAllowListDecidesWhoOwnsTheFile() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null, "", "",
				null, "sodium.jar", null, "launcher");
		ScConfig.AllowedEntry player = new ScConfig.AllowedEntry("Sodium", "sodium", null, "", "",
				null, "sodium.jar", null, "player");
		ScConfig.AllowedEntry modpack = new ScConfig.AllowedEntry("Sodium", "sodium", null, "", "",
				null, "sodium.jar", null, "modpack");

		assertEquals(ArtefactOwner.LAUNCHER,
				ArtefactRules.ownerOf(launcher, ArtefactOwner.PLAYER, false, ""));
		assertEquals(ArtefactOwner.PLAYER,
				ArtefactRules.ownerOf(player, ArtefactOwner.LAUNCHER, false, ""));
		assertEquals(ArtefactOwner.SECURE_CLIENT,
				ArtefactRules.ownerOf(modpack, ArtefactOwner.LAUNCHER, false, ""));

		// A file that is not named at all is classified by its path.
		assertEquals(ArtefactOwner.PLAYER,
				ArtefactRules.ownerOf(null, ArtefactOwner.PLAYER, false, ""));

		// The mod itself always belongs to the mod pack.
		assertEquals(ArtefactOwner.SECURE_CLIENT,
				ArtefactRules.ownerOf(null, ArtefactOwner.PLAYER, true, ""));
	}

	/**
	 * A mod of the launcher that the allow list does not name belongs to the player.
	 *
	 * <p>The official launcher downloads the mods of the official pack into its mod cache -
	 * and the mods that the player installs with the built-in mod downloader into the very
	 * same cache. Only the allow list tells the two apart. A mod that it does not name is
	 * therefore a mod of the player and must not slip through the check.</p>
	 */
	@Test
	void aModOfTheLauncherThatIsNotNamedBelongsToThePlayer() {
		assertEquals(ArtefactOwner.PLAYER,
				ArtefactRules.ownerOf(null, ArtefactOwner.LAUNCHER, false, ""));

		// A mod that the allow list names as a mod of the launcher stays with the
		// launcher - the official pack is never treated as a cheat of the player.
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null, "",
				"", null, "sodium.jar", null, "launcher");

		assertEquals(ArtefactOwner.LAUNCHER,
				ArtefactRules.ownerOf(launcher, ArtefactOwner.LAUNCHER, false, ""));
	}

	/**
	 * A mod in the cache of the launcher is only reported, never renamed.
	 *
	 * <p>The launcher writes its list file at every start and names the file of its mod
	 * cache in it. A file that the client renamed there would be downloaded again by the
	 * launcher - and the list file would name a file that is not there any more.</p>
	 */
	@Test
	void aModInTheCacheOfTheLauncherIsOnlyReported() {
		ScConfig.AllowedEntry launcher = new ScConfig.AllowedEntry("Sodium", "sodium", null, "",
				"", null, "sodium.jar", null, "launcher");

		// The official mod of the launcher: nothing happens at all.
		assertEquals(ArtefactAction.NONE, ArtefactRules.actionFor(launcher,
				ArtefactRules.Verdict.NOT_ALLOWED, ArtefactOwner.LAUNCHER, true, ""));

		// A mod that the allow list does not name: it is reported, but the file of the
		// launcher is not touched.
		assertEquals(ArtefactAction.REPORT, ArtefactRules.actionFor(null,
				ArtefactRules.Verdict.NOT_ALLOWED, ArtefactOwner.PLAYER, true, ""));

		// A file of the player outside of the cache of the launcher is blocked as before.
		assertEquals(ArtefactAction.BLOCK, ArtefactRules.actionFor(null,
				ArtefactRules.Verdict.NOT_ALLOWED, ArtefactOwner.PLAYER, false, ""));
	}

	/**
	 * The list file of the launcher of 26.3 holds the mods of the cache and the mods of the
	 * player at the same time.
	 *
	 * <p>The official launcher writes both into one list file: the mods of the official pack
	 * come from its mod cache and lie outside of the game directory, a mod that the player
	 * dropped into the mods folder of the instance lies inside of it. The list file cannot
	 * tell the two apart - only the path can. A mod of the player must stay a mod of the
	 * player, otherwise it would never be blocked.</p>
	 */
	@Test
	void aModOfThePlayerInTheListOfTheLauncherOf26Point3StaysWithThePlayer() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path game = directory.resolve("game");
		Path instance = game.resolve("mods");
		Path cacheFile = directory.resolve("launcher").resolve("meta").resolve("mod_cache")
				.resolve("sodium-WpLMZKBh.jar");
		Path playerFile = instance.resolve("hack.jar");
		Path list = directory.resolve("launcher").resolve("meta").resolve("runtime")
				.resolve("nrc_fabric_mods_11111111-2222-3333-4444-555555555555_26.3.txt");

		Files.createDirectories(list.getParent());
		Files.createDirectories(cacheFile.getParent());
		Files.createDirectories(playerFile.getParent());
		Files.writeString(cacheFile, "mod");
		Files.writeString(playerFile, "mod");
		Files.writeString(list, cacheFile + "\n" + playerFile + "\n");

		List<Path> launcherFiles = ArtefactOwnership.launcherFiles("@" + list, game);

		assertEquals(List.of(cacheFile.toAbsolutePath().normalize()), launcherFiles,
				"nur die Datei ausserhalb des Spielverzeichnisses gehoert dem Launcher");

		ArtefactOwnership ownership = new ArtefactOwnership(game,
				instance.resolve("nrc-26.3-fabric-ab12"), instance,
				game.resolve("secure-client-additions").resolve("cache").resolve("mod_cache"),
				launcherFiles);

		assertEquals(ArtefactOwner.LAUNCHER, ownership.ownerOf(cacheFile),
				"die Mod aus dem Cache des Launchers gehoert dem Launcher");
		assertEquals(ArtefactOwner.PLAYER, ownership.ownerOf(playerFile),
				"die Mod des Spielers gehoert dem Spieler, auch wenn sie in der Liste steht");
		assertFalse(ownership.isManagedByTheLauncher(playerFile),
				"der Client darf die Mod des Spielers umbenennen");
	}

	/** The ownership that the tests use: a launcher with a folder of its own. */
	private static ArtefactOwnership ownership(Path game) {
		return new ArtefactOwnership(game, game.resolve("mods").resolve("nrc-26.3-fabric"),
				game.resolve("mods"),
				game.resolve("secure-client-additions").resolve("cache").resolve("mod_cache"),
				List.of());
	}

	/**
	 * The files of the launcher must not be renamed by the client.
	 *
	 * <p>The launcher manages two places: its mod cache - the files it hands to the loader
	 * with {@code fabric.addMods} - and the folder it gives to the loader with
	 * {@code fabric.modsFolder}. A file of the player in the mods folder of the game is
	 * not managed by the launcher and may be blocked as before.</p>
	 */
	@Test
	void theFilesOfTheLauncherAreRecognised() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path game = directory.resolve("game");
		Path cacheFile = directory.resolve("launcher").resolve("mod_cache").resolve("sodium.jar");
		Path list = directory.resolve("launcher").resolve("runtime").resolve("mods.txt");

		Files.createDirectories(list.getParent());
		Files.createDirectories(cacheFile.getParent());
		Files.writeString(cacheFile, "mod");
		Files.writeString(list, cacheFile.toString() + "\n");

		List<Path> launcherFiles = ArtefactOwnership.launcherFiles("@" + list, game);

		ArtefactOwnership ownership = new ArtefactOwnership(game,
				game.resolve("mods").resolve("nrc-26.3-fabric"), game.resolve("mods"),
				game.resolve("secure-client-additions").resolve("cache").resolve("mod_cache"),
				launcherFiles);

		assertTrue(ownership.isManagedByTheLauncher(cacheFile),
				"die Datei im Cache des Launchers gehoert dem Launcher");
		assertTrue(ownership.isManagedByTheLauncher(game.resolve("mods").resolve("nrc-26.3-fabric")
				.resolve("sodium.jar")), "der Ordner des Launchers gehoert dem Launcher");
		assertFalse(ownership.isManagedByTheLauncher(game.resolve("mods").resolve("hack.jar")),
				"eine Datei des Spielers im Mods-Ordner gehoert dem Spieler");
	}

	/**
	 * The official launcher hands the mods of a pack to the Forge and NeoForge loader with
	 * "nrc.addMods" and to the Fabric loader with "fabric.addMods". A file of the Forge list
	 * belongs to the launcher as well.
	 */
	@Test
	void theFilesOfTheForgeListOfTheLauncherAreRecognised() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path game = directory.resolve("game");
		Path cacheFile = directory.resolve("launcher").resolve("mod_cache").resolve("sodium.jar");
		Path list = directory.resolve("launcher").resolve("runtime").resolve("nrc_forge_mods_1_2.txt");

		Files.createDirectories(list.getParent());
		Files.createDirectories(cacheFile.getParent());
		Files.writeString(cacheFile, "mod");
		Files.writeString(list, cacheFile.toString() + "\n");

		List<Path> launcherFiles = ArtefactOwnership.launcherFiles(
				null, "@" + list, game);

		ArtefactOwnership ownership = new ArtefactOwnership(game,
				game.resolve("mods").resolve("nrc-1.20.1-forge"), game.resolve("mods"),
				game.resolve("secure-client-additions").resolve("cache").resolve("mod_cache"),
				launcherFiles);

		assertTrue(ownership.isManagedByTheLauncher(cacheFile),
				"die Datei im Cache des Launchers gehoert dem Launcher");
	}

	/**
	 * Both lists are read. The launcher sets only one of them, but a file named in either
	 * belongs to the launcher.
	 */
	@Test
	void theFilesOfBothListsOfTheLauncherAreRecognised() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path game = directory.resolve("game");
		Path fabricFile = directory.resolve("launcher").resolve("mod_cache").resolve("sodium.jar");
		Path forgeFile = directory.resolve("launcher").resolve("mod_cache").resolve("lithium.jar");
		Path fabricList = directory.resolve("launcher").resolve("runtime").resolve("nrc_fabric_mods.txt");
		Path forgeList = directory.resolve("launcher").resolve("runtime").resolve("nrc_forge_mods.txt");

		Files.createDirectories(fabricList.getParent());
		Files.createDirectories(fabricFile.getParent());
		Files.writeString(fabricFile, "mod");
		Files.writeString(forgeFile, "mod");
		Files.writeString(fabricList, fabricFile.toString() + "\n");
		Files.writeString(forgeList, forgeFile.toString() + "\n");

		List<Path> launcherFiles = ArtefactOwnership.launcherFiles(
				"@" + fabricList, "@" + forgeList, game);

		assertEquals(2, launcherFiles.size());
		assertTrue(launcherFiles.contains(fabricFile.toAbsolutePath().normalize()));
		assertTrue(launcherFiles.contains(forgeFile.toAbsolutePath().normalize()));
	}
}
