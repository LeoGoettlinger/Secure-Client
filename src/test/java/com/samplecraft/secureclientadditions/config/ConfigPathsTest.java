package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * Tests that the paths of the mod pack stay inside the folders they belong to.
 *
 * <p>The mod pack is written by the administrator of the server and is read on every
 * client. A path of the mod pack must never be able to point outside of the folder it
 * belongs to - otherwise the mod pack could write files anywhere on the computer of the
 * player.</p>
 */
class ConfigPathsTest {
	@Test
	void aPlainFileNameIsAccepted() {
		assertEquals("sodium-0.6.0.jar", ConfigPaths.plainFileName("sodium-0.6.0.jar"));
		assertEquals("mod.jar", ConfigPaths.plainFileName("mod.jar"));
		assertTrue(ConfigPaths.isPlainFileName("mod.jar"));
	}

	@Test
	void aNameWithAPathIsNoFileName() {
		assertEquals("", ConfigPaths.plainFileName("config/mod.jar"));
		assertEquals("", ConfigPaths.plainFileName("config\\mod.jar"));
		assertEquals("", ConfigPaths.plainFileName("../mod.jar"));
		assertEquals("", ConfigPaths.plainFileName("/etc/passwd"));
	}

	@Test
	void theFolderItselfIsNoFileName() {
		assertEquals("", ConfigPaths.plainFileName("."));
		assertEquals("", ConfigPaths.plainFileName(".."));
	}

	@Test
	void nothingIsNoFileName() {
		assertEquals("", ConfigPaths.plainFileName(null));
		assertEquals("", ConfigPaths.plainFileName(""));
		assertEquals("", ConfigPaths.plainFileName("   "));
	}

	@Test
	void aNameThatTheSystemDoesNotAllowIsNoFileName() {
		assertEquals("", ConfigPaths.plainFileName("mod:1.jar"));
		assertEquals("", ConfigPaths.plainFileName("mod*.jar"));
		assertEquals("", ConfigPaths.plainFileName("mod?.jar"));
		assertEquals("", ConfigPaths.plainFileName("mod\".jar"));
		assertEquals("", ConfigPaths.plainFileName("mod<.jar"));
		assertEquals("", ConfigPaths.plainFileName("mod>.jar"));
		assertEquals("", ConfigPaths.plainFileName("mod|.jar"));
	}

	@Test
	void aNameWithAControlCharacterIsNoFileName() {
		assertEquals("", ConfigPaths.plainFileName("mod\u0000.jar"));
		assertEquals("", ConfigPaths.plainFileName("mod\n.jar"));
	}

	@Test
	void aRelativePathStaysInsideTheFolder() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		Path result = ConfigPaths.inside(directory, "config/mod.jar");

		assertNotNull(result);
		assertEquals(directory.toAbsolutePath().normalize().resolve("config/mod.jar"), result);
	}

	@Test
	void aPathThatLeavesTheFolderIsNotAllowed() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertNull(ConfigPaths.inside(directory, "../outside.jar"));
		assertNull(ConfigPaths.inside(directory, "config/../../outside.jar"));
		assertNull(ConfigPaths.inside(directory, ".."));
	}

	@Test
	void theFolderItselfIsNotAFile() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertNull(ConfigPaths.inside(directory, "."));
		assertNull(ConfigPaths.inside(directory, ""));
		assertNull(ConfigPaths.inside(directory, "   "));
		assertNull(ConfigPaths.inside(directory, null));
	}

	@Test
	void aLeadingSlashPointsIntoTheFolder() throws IOException {
		// A path of the repository is always relative to its root.
		Path directory = Files.createTempDirectory("secure-client");

		Path result = ConfigPaths.inside(directory, "/main.json");

		assertNotNull(result);
		assertEquals(directory.toAbsolutePath().normalize().resolve("main.json"), result);
	}

	@Test
	void aWindowsPathIsNotAllowed() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		// A path with a drive letter points outside of the folder.
		assertNull(ConfigPaths.inside(directory, "C:/Windows/System32/drivers/etc/hosts"));
	}

	@Test
	void aBackslashIsTreatedLikeASlash() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		Path result = ConfigPaths.inside(directory, "config\\mod.jar");

		assertNotNull(result);
		assertTrue(result.endsWith(Path.of("config", "mod.jar")));
	}

	@Test
	void nothingIsAllowedWithoutAFolder() {
		assertNull(ConfigPaths.inside(null, "mod.jar"));
	}
}
