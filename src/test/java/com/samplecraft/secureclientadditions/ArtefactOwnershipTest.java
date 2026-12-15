package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
				ArtefactRules.ownerOf(launcher, ArtefactOwner.PLAYER, false));
		assertEquals(ArtefactOwner.PLAYER,
				ArtefactRules.ownerOf(player, ArtefactOwner.LAUNCHER, false));
		assertEquals(ArtefactOwner.SECURE_CLIENT,
				ArtefactRules.ownerOf(modpack, ArtefactOwner.LAUNCHER, false));

		// A file that is not named at all is classified by its path.
		assertEquals(ArtefactOwner.PLAYER,
				ArtefactRules.ownerOf(null, ArtefactOwner.PLAYER, false));

		// The mod itself always belongs to the mod pack.
		assertEquals(ArtefactOwner.SECURE_CLIENT,
				ArtefactRules.ownerOf(null, ArtefactOwner.PLAYER, true));
	}

	/** The ownership that the tests use: a launcher with a folder of its own. */
	private static ArtefactOwnership ownership(Path game) {
		return new ArtefactOwnership(game, game.resolve("mods").resolve("nrc-26.3-fabric"),
				game.resolve("mods"),
				game.resolve("secure-client-additions").resolve("cache").resolve("mod_cache"),
				List.of());
	}
}
