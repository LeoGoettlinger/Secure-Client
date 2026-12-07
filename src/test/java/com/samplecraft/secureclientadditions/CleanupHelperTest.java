package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * Tests the helper that removes the locked files after the game has stopped.
 */
class CleanupHelperTest {
	@Test
	void aFileIsRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");

		assertTrue(CleanupHelper.delete(file, 1, 1L));
		assertFalse(Files.exists(file));
	}

	@Test
	void aFileThatIsAlreadyGoneCountsAsRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertTrue(CleanupHelper.delete(directory.resolve("nothing.jar"), 1, 1L));
	}

	@Test
	void aLockedFileIsNotRemoved() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path locked = Files.createDirectory(directory.resolve("locked.jar"));
		Files.writeString(locked.resolve("entry"), "not allowed");

		assertFalse(CleanupHelper.delete(locked, 2, 1L));
		assertTrue(Files.exists(locked));
	}

	@Test
	void theWaitForAnUnknownProcessEndsImmediately() {
		// A process id that does not exist is gone - the helper must not wait.
		long before = System.currentTimeMillis();

		CleanupHelper.waitForExit(Long.MAX_VALUE);

		assertTrue(System.currentTimeMillis() - before < 5000L);
	}
}
