package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * Tests the removal of a file that is not allowed on the client.
 *
 * <p>The important case is the locked file: on Windows the jar of a loaded mod cannot be
 * deleted while the game is running. The file must then be removed after the game has stopped
 * - otherwise a hack client keeps running in the same session.</p>
 */
class FileRemovalTest {
	@Test
	void aFileIsRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");

		assertEquals(FileRemoval.Outcome.REMOVED, FileRemoval.remove(file));
		assertFalse(Files.exists(file));
	}

	@Test
	void aFileThatIsAlreadyGoneCountsAsRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertEquals(FileRemoval.Outcome.REMOVED, FileRemoval.remove(directory.resolve("nothing.jar")));
	}

	@Test
	void aLockedFileIsRemovedLater() throws IOException {
		// A directory that is not empty cannot be deleted - the same error a locked file
		// produces on Windows.
		Path directory = Files.createTempDirectory("secure-client");
		Path locked = Files.createDirectory(directory.resolve("locked.jar"));
		Files.writeString(locked.resolve("entry"), "not allowed");

		assertEquals(FileRemoval.Outcome.PENDING, FileRemoval.remove(locked));
		assertTrue(Files.exists(locked));
	}
}
