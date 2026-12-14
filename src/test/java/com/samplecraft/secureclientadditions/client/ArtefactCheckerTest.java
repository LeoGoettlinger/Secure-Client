package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.samplecraft.secureclientadditions.config.ScConfig;

import org.junit.jupiter.api.Test;

/**
 * Tests the removal of the files that are not allowed.
 *
 * <p>The removal is the sharpest tool of the client: it deletes files on the computer of the
 * player. A mistake deletes the wrong file - for example a mod that is allowed - and the
 * game may not even start afterwards.</p>
 */
class ArtefactCheckerTest {
	@Test
	void theFileOfTheViolationIsRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.write(file, "hack".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", file)),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", file)));

		assertEquals(List.of(file), removal.removed());
		assertTrue(removal.pending().isEmpty());
		assertTrue(removal.blocked().isEmpty());
		assertFalse(Files.exists(file), "The file was not removed");
	}

	/**
	 * Two mods can have the same name and belong to different files.
	 *
	 * <p>The file of the mod that is allowed must not be deleted because of a violation of
	 * the other one.</p>
	 */
	@Test
	void theFileOfTheAllowedModWithTheSameNameStays() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path allowedFile = directory.resolve("sodium-0.5.0.jar");
		Path badFile = directory.resolve("sodium-0.6.0.jar");

		Files.write(allowedFile, "good".getBytes(StandardCharsets.UTF_8));
		Files.write(badFile, "bad".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", badFile)),
				List.of(
						artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", allowedFile),
						artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", badFile)));

		assertEquals(List.of(badFile), removal.removed());
		assertTrue(Files.exists(allowedFile), "The file of the allowed mod was removed");
		assertFalse(Files.exists(badFile), "The file of the violation was not removed");
	}

	/** A violation without an installed file cannot be removed - the game has to stop. */
	@Test
	void aViolationWithoutAnArtefactIsBlocked() {
		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", null)),
				List.of());

		assertTrue(removal.removed().isEmpty());
		assertTrue(removal.pending().isEmpty());
		assertEquals(1, removal.blocked().size());
	}

	/** An agent that was started from a library of the system has no file at all. */
	@Test
	void anArtefactWithoutAFileIsBlocked() {
		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(violation(InstalledArtefacts.Kind.AGENT, "agent.jar", "agent.jar", null)),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "agent.jar", "agent.jar", null)));

		assertTrue(removal.removed().isEmpty());
		assertTrue(removal.pending().isEmpty());
		assertEquals(1, removal.blocked().size());
	}

	/** An artefact of another kind is not the artefact of the violation. */
	@Test
	void anArtefactOfAnotherKindIsNotRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("pack.zip");
		Files.write(file, "pack".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "pack.zip", "pack.zip", file)),
				List.of(artefact(InstalledArtefacts.Kind.RESOURCE_PACK, "pack.zip", "pack.zip", file)));

		assertTrue(removal.removed().isEmpty());
		assertEquals(1, removal.blocked().size());
		assertTrue(Files.exists(file), "The file was removed although it is another kind");
	}

	/** Several violations are removed one after the other. */
	@Test
	void everyViolationIsRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path first = directory.resolve("first.jar");
		Path second = directory.resolve("second.jar");

		Files.write(first, "one".getBytes(StandardCharsets.UTF_8));
		Files.write(second, "two".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(
						violation(InstalledArtefacts.Kind.MOD, "First", "first", first),
						violation(InstalledArtefacts.Kind.MOD, "Second", "second", second)),
				List.of(
						artefact(InstalledArtefacts.Kind.MOD, "First", "first", first),
						artefact(InstalledArtefacts.Kind.MOD, "Second", "second", second)));

		assertEquals(2, removal.removed().size());
		assertFalse(Files.exists(first));
		assertFalse(Files.exists(second));
	}

	/** A file that is not there is not a problem - the game may still go on. */
	@Test
	void aFileThatIsNotThereIsRemoved() {
		Path file = Path.of("does-not-exist.jar");

		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Gone", "gone", file)),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Gone", "gone", file)));

		assertEquals(List.of(file), removal.removed());
		assertTrue(removal.blocked().isEmpty());
	}

	/** A violation of the file system. */
	@Test
	void aFileThatCannotBeRemovedIsPending() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("locked.jar");
		Files.write(file, "locked".getBytes(StandardCharsets.UTF_8));

		// A folder cannot be deleted with a file in it - the file stays and the game
		// removes it after it has stopped.
		Path folder = directory.resolve("folder.jar");
		Files.createDirectory(folder);
		Files.write(folder.resolve("in-it.jar"), "x".getBytes(StandardCharsets.UTF_8));

		ArtefactChecker.Removal removal = ArtefactChecker.removeViolations(
				List.of(violation(InstalledArtefacts.Kind.MOD, "Folder", "folder", folder)),
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Folder", "folder", folder)));

		assertTrue(removal.removed().isEmpty());
		assertEquals(List.of(folder), removal.pending());
		assertTrue(removal.blocked().isEmpty());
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
			String id, Path file) {
		return new ArtefactChecker.Violation(kind, name, id, "1.0.0", "", "", "nicht auf der Allowlist",
				file);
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
}
