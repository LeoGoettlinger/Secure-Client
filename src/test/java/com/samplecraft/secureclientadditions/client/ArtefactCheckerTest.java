package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.samplecraft.secureclientadditions.ArtefactAction;
import com.samplecraft.secureclientadditions.ArtefactOwner;
import com.samplecraft.secureclientadditions.config.ScConfig;

import org.junit.jupiter.api.Test;

/**
 * Tests the blocking of the files that are not allowed.
 *
 * <p>A file of the player is never deleted: it is renamed, so that the loader does not take
 * it the next time the game starts. The file of the launcher and the file of the mod pack
 * are never touched at all.</p>
 */
class ArtefactCheckerTest {
	@Test
	void theFileOfTheViolationIsBlockedAndNotDeleted() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.write(file, "hack".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", file,
						ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", file)));

		assertEquals(List.of(file), blocking.blocked());
		assertTrue(blocking.pending().isEmpty());
		assertTrue(blocking.failed().isEmpty());
		assertFalse(Files.exists(file), "The file was not renamed");
		assertTrue(Files.exists(directory.resolve("hack-client.jar.disabled")),
				"The file was deleted instead of being renamed");
	}

	/**
	 * Two mods can have the same name and belong to different files.
	 *
	 * <p>The file of the mod that is allowed must not be blocked because of a violation of
	 * the other one.</p>
	 */
	@Test
	void theFileOfTheAllowedModWithTheSameNameStays() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path allowedFile = directory.resolve("sodium-0.5.0.jar");
		Path badFile = directory.resolve("sodium-0.6.0.jar");

		Files.write(allowedFile, "good".getBytes(StandardCharsets.UTF_8));
		Files.write(badFile, "bad".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", badFile,
						ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(
						artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", allowedFile),
						artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", badFile)));

		assertEquals(List.of(badFile), blocking.blocked());
		assertTrue(Files.exists(allowedFile), "The file of the allowed mod was blocked");
		assertFalse(Files.exists(badFile), "The file of the violation was not blocked");
	}

	/** A violation that is only reported does not touch any file. */
	@Test
	void aReportedViolationIsNotBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("replaced.jar");
		Files.write(file, "replaced".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Replaced", "replaced", file,
						ArtefactOwner.LAUNCHER, ArtefactAction.REPORT)),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Replaced", "replaced", file)));

		assertTrue(blocking.isEmpty());
		assertTrue(Files.exists(file), "The file of the launcher was touched");
	}

	/** A violation without an installed file cannot be blocked - the game has to stop. */
	@Test
	void aViolationWithoutAnArtefactFails() {
		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", null,
						ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of());

		assertTrue(blocking.blocked().isEmpty());
		assertTrue(blocking.pending().isEmpty());
		assertEquals(1, blocking.failed().size());
	}

	/** An agent that was started from a library of the system has no file at all. */
	@Test
	void anArtefactWithoutAFileFails() {
		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.AGENT, "agent.jar", "agent.jar", null,
						ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "agent.jar", "agent.jar", null)));

		assertTrue(blocking.blocked().isEmpty());
		assertTrue(blocking.pending().isEmpty());
		assertEquals(1, blocking.failed().size());
	}

	/**
	 * An agent outside of the game stops the game - even though its file may not be
	 * touched.
	 *
	 * <p>An agent is already part of the running process: renaming its file does not
	 * take it out of the game. The file belongs to the installation and is only
	 * reported, but the game still has to stop - the player could simply close the
	 * screen and play with the agent.</p>
	 */
	@Test
	void anAgentOutsideOfTheGameStopsTheGame() throws IOException {
		Path game = Files.createTempDirectory("secure-client-game");
		Path outside = Files.createTempDirectory("secure-client-outside");
		Path agent = outside.resolve("evil-agent.jar");

		Files.write(agent, "agent".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.AGENT, "evil-agent.jar", "evil-agent.jar",
						agent, ArtefactOwner.INSTALLATION, ArtefactAction.REPORT)),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "evil-agent.jar", "evil-agent.jar", agent)),
				game);

		assertTrue(blocking.blocked().isEmpty());
		assertTrue(blocking.pending().isEmpty());
		assertEquals(1, blocking.failed().size(),
				"The agent was not reported as failed - the game would go on with it");
		assertTrue(Files.exists(agent), "The agent was deleted although it is outside of the game");
	}

	/**
	 * An agent inside of the game is blocked - and the game stops anyway.
	 *
	 * <p>The file is renamed, so that it is not loaded the next time the game starts.
	 * The agent that runs now is not taken out of the process by that.</p>
	 */
	@Test
	void anAgentInsideOfTheGameIsBlocked() throws IOException {
		Path game = Files.createTempDirectory("secure-client-game");
		Path agent = game.resolve("evil-agent.jar");

		Files.write(agent, "agent".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.AGENT, "evil-agent.jar", "evil-agent.jar",
						agent, ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "evil-agent.jar", "evil-agent.jar", agent)),
				game);

		assertEquals(List.of(agent), blocking.blocked());
		assertTrue(blocking.pending().isEmpty());
		assertTrue(blocking.failed().isEmpty());
		assertFalse(Files.exists(agent), "The file was not renamed");
		assertTrue(Files.exists(game.resolve("evil-agent.jar.disabled")),
				"The file was deleted instead of being renamed");
	}

	/** An artefact of another kind is not the artefact of the violation. */
	@Test
	void anArtefactOfAnotherKindIsNotBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("pack.zip");
		Files.write(file, "pack".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "pack.zip", "pack.zip", file,
						ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(artefact(InstalledArtefacts.Kind.RESOURCE_PACK, "pack.zip", "pack.zip", file)));

		assertTrue(blocking.blocked().isEmpty());
		assertEquals(1, blocking.failed().size());
		assertTrue(Files.exists(file), "The file was blocked although it is another kind");
	}

	/** Several violations are blocked one after the other. */
	@Test
	void everyViolationIsBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path first = directory.resolve("first.jar");
		Path second = directory.resolve("second.jar");

		Files.write(first, "one".getBytes(StandardCharsets.UTF_8));
		Files.write(second, "two".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(
						violation(InstalledArtefacts.Kind.MOD, "First", "first", first,
								ArtefactOwner.PLAYER, ArtefactAction.BLOCK),
						violation(InstalledArtefacts.Kind.MOD, "Second", "second", second,
								ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(
						artefact(InstalledArtefacts.Kind.MOD, "First", "first", first),
						artefact(InstalledArtefacts.Kind.MOD, "Second", "second", second)));

		assertEquals(2, blocking.blocked().size());
		assertFalse(Files.exists(first));
		assertFalse(Files.exists(second));
	}

	/** A file that is not there is not a problem - the game may still go on. */
	@Test
	void aFileThatIsNotThereIsNothing() {
		Path file = Path.of("does-not-exist.jar");

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Gone", "gone", file,
						ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Gone", "gone", file)));

		assertTrue(blocking.failed().isEmpty());
		assertTrue(blocking.blocked().isEmpty());
		assertTrue(blocking.pending().isEmpty());
	}

	/** A file that is locked by the running game is renamed after the game has stopped. */
	@Test
	void aLockedFileIsPending() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path folder = Files.createDirectory(directory.resolve("locked"));
		Path file = folder.resolve("hack-client.jar");
		Files.write(file, "locked".getBytes(StandardCharsets.UTF_8));

		folder.toFile().setWritable(false, false);

		ArtefactChecker.Blocking blocking;

		try {
			blocking = ArtefactChecker.blockViolations(
					List.of(violation(InstalledArtefacts.Kind.MOD, "Hack", "hack", file,
							ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
					List.of(artefact(InstalledArtefacts.Kind.MOD, "Hack", "hack", file)));
		} finally {
			folder.toFile().setWritable(true, false);
		}

		assertTrue(blocking.blocked().isEmpty());
		assertTrue(blocking.failed().isEmpty());
		assertEquals(List.of(file), blocking.pending());
	}

	/**
	 * Only the packs of the player are reported.
	 *
	 * <p>Die Packs, die der Server schickt, liegen im Download-Ordner des Spiels und
	 * gehoeren dem Server. Ein Server, der ein Pack schickt, darf nicht durch die
	 * Pruefung eines Clients kaputtgemacht werden. Kopiert der Spieler ein solches
	 * Pack in den Resource-Pack-Ordner, ist es eine Datei des Spielers - und dann
	 * wird sie geprueft wie jede andere.</p>
	 */
	@Test
	void onlyThePacksOfThePlayerAreReported() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path pack = directory.resolve("complement.zip");
		Files.write(pack, "pack".getBytes(StandardCharsets.UTF_8));

		List<InstalledArtefacts.Artefact> artefacts = InstalledArtefacts.resourcePacksIn(directory);

		assertEquals(1, artefacts.size());
		assertEquals("complement.zip", artefacts.get(0).name());
		assertEquals(pack.toAbsolutePath().normalize(), artefacts.get(0).file());
	}

	/** A file that is not a resource pack is not a resource pack. */
	@Test
	void aFileThatIsNoZipIsNoResourcePack() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Files.write(directory.resolve("notes.txt"), "text".getBytes(StandardCharsets.UTF_8));

		assertTrue(InstalledArtefacts.resourcePacksIn(directory).isEmpty());
	}

	/** Every file in the shader folder is a shader - the name of the file is used. */
	@Test
	void everyFileInTheShaderFolderIsAShader() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path shader = directory.resolve("complementary.zip");
		Files.write(shader, "shader".getBytes(StandardCharsets.UTF_8));

		List<InstalledArtefacts.Artefact> artefacts = InstalledArtefacts.shadersIn(directory);

		assertEquals(1, artefacts.size());
		assertEquals(InstalledArtefacts.Kind.SHADER, artefacts.get(0).kind());
		assertEquals("complementary.zip", artefacts.get(0).name());
	}

	/** An installed artefact. */
	private static InstalledArtefacts.Artefact artefact(InstalledArtefacts.Kind kind, String name,
			String id, Path file) {
		return new InstalledArtefacts.Artefact(kind, name, id, "1.0.0", "", file);
	}

	/** A violation of the allow list. */
	private static ArtefactChecker.Violation violation(InstalledArtefacts.Kind kind, String name,
			String id, Path file, ArtefactOwner owner, ArtefactAction action) {
		return new ArtefactChecker.Violation(kind, name, id, "1.0.0", "", "", "nicht auf der Allowlist",
				file, owner, action);
	}

	/**
	 * A mod of the launcher that is not installed is reported.
	 *
	 * <p>The client never installs a file of the launcher - the launcher has to deliver
	 * it. If the file is missing, nobody notices: the mod is simply not there. The client
	 * says so, because it cannot repair that itself.</p>
	 */
	@Test
	void aMissingModOfTheLauncherIsReported() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("My Mod", "mymod", null,
				"6d2a6421c05848d27b69edff3223d86df2e41d474fecb6510567c85eb906558a", "1.0.0", null,
				"mymod-1.0.0.jar", null, "launcher");

		List<ScConfig.AllowedEntry> missing = ArtefactChecker.missingLauncherFiles(List.of(entry),
				List.of());

		assertEquals(1, missing.size(), "The missing mod of the launcher is reported");
		assertEquals("mymod", missing.get(0).id());
	}

	/** A mod of the launcher that is installed is not reported. */
	@Test
	void anInstalledModOfTheLauncherIsNotReported() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("mymod-1.0.0.jar");
		Files.write(file, "mod".getBytes(StandardCharsets.UTF_8));

		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("My Mod", "mymod", null,
				"6d2a6421c05848d27b69edff3223d86df2e41d474fecb6510567c85eb906558a", "1.0.0", null,
				"mymod-1.0.0.jar", null, "launcher");

		List<ScConfig.AllowedEntry> missing = ArtefactChecker.missingLauncherFiles(List.of(entry),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "My Mod", "mymod", file)));

		assertTrue(missing.isEmpty(), "An installed mod of the launcher is not reported");
	}

	/**
	 * The mods of the official pack are named without a version and without a hash.
	 *
	 * <p>The launcher installs them depending on the loader and the Minecraft version, so
	 * a missing one is normal. It must not be reported - otherwise every player would see
	 * a warning about a mod that was never supposed to be there.</p>
	 */
	@Test
	void aModOfTheOfficialPackIsNotReportedWhenItIsMissing() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("Sodium", "sodium", null, "", "",
				null, "sodium.jar", null, "launcher");

		List<ScConfig.AllowedEntry> missing = ArtefactChecker.missingLauncherFiles(List.of(entry),
				List.of());

		assertTrue(missing.isEmpty(), "A mod of the official pack is not reported");
	}

	/**
	 * A mod of the launcher whose id differs only in the separators is not reported as
	 * missing.
	 *
	 * <p>The official pack names a mod by the slug of its project ("wavey-capes"), the mod
	 * itself announces another id in its fabric.mod.json ("waveycapes"). The file is there
	 * and it is allowed - reporting it as missing would be wrong.</p>
	 */
	@Test
	void anInstalledModWithOtherSeparatorsIsNotReported() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("wavey-capes-HzJI5xeL.jar");
		Files.write(file, "mod".getBytes(StandardCharsets.UTF_8));

		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("WaveyCapes", "waveycapes", null,
				"6d2a6421c05848d27b69edff3223d86df2e41d474fecb6510567c85eb906558a", "1.0.0", null,
				"wavey-capes-HzJI5xeL.jar", null, "launcher");

		List<ScConfig.AllowedEntry> missing = ArtefactChecker.missingLauncherFiles(List.of(entry),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Wavey Capes", "wavey-capes", file)));

		assertTrue(missing.isEmpty(),
				"eine installierte Mod mit anderen Trennzeichen wird nicht als fehlend gemeldet");
	}

	/** A mod of the mod pack is installed by the client - a missing one is no problem. */
	@Test
	void aMissingModOfTheModPackIsNotReported() {
		ScConfig.AllowedEntry entry = new ScConfig.AllowedEntry("My Mod", "mymod", null,
				"6d2a6421c05848d27b69edff3223d86df2e41d474fecb6510567c85eb906558a", "1.0.0",
				"files/mods/mymod-1.0.0.jar", "mymod-1.0.0.jar", null, "modpack");

		List<ScConfig.AllowedEntry> missing = ArtefactChecker.missingLauncherFiles(List.of(entry),
				List.of());

		assertTrue(missing.isEmpty(), "A mod of the mod pack is not reported");
	}

	/**
	 * A blocked mod of the player is not loaded by the launcher of 26.3 any more.
	 *
	 * <p>The official launcher takes the mods it loads from the mods folder of the instance
	 * and passes them to the loader with {@code fabric.addMods}. It only takes files whose
	 * name ends in {@code .jar} - a file that was renamed to {@code <name>.disabled} is
	 * therefore left out. That is the same convention the launcher itself uses to park a mod
	 * that the player does not want, so a blocked mod disappears from the game without the
	 * client having to delete anything.</p>
	 */
	@Test
	void aBlockedModOfThePlayerIsNotLoadedByTheLauncherAnymore() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.write(file, "hack".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Blocking blocking = ArtefactChecker.blockViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", file,
						ArtefactOwner.PLAYER, ArtefactAction.BLOCK)),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", file)));

		Path blocked = directory.resolve("hack-client.jar.disabled");

		assertTrue(Files.exists(blocked), "Die Mod wurde nicht umbenannt");
		assertFalse(blocked.getFileName().toString().toLowerCase(java.util.Locale.ROOT)
				.endsWith(".jar"), "Der Launcher laedt nur Dateien, die auf .jar enden");
	}
}
