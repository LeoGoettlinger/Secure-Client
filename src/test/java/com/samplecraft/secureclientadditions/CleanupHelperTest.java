package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * Tests the helper that blocks the locked files after the game has stopped.
 *
 * <p>The files are renamed and not deleted: the file of the player stays on the disk and is
 * only renamed, so that the loader does not take it the next time the game starts.</p>
 */
class CleanupHelperTest {
	@Test
	void aFileIsBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");

		assertTrue(CleanupHelper.block(file, 1, 1L));
		assertFalse(Files.exists(file));
		assertTrue(Files.exists(directory.resolve("hack-client.jar.disabled")));
	}

	@Test
	void aFileThatIsAlreadyGoneCountsAsBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertTrue(CleanupHelper.block(directory.resolve("nothing.jar"), 1, 1L));
	}

	@Test
	void aLockedFileIsNotBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path folder = Files.createDirectory(directory.resolve("locked"));
		Path locked = folder.resolve("hack-client.jar");
		Files.writeString(locked, "not allowed");

		folder.toFile().setWritable(false, false);

		try {
			assertFalse(CleanupHelper.block(locked, 2, 1L));
		} finally {
			folder.toFile().setWritable(true, false);
		}
	}

	@Test
	void theWaitForAnUnknownProcessEndsImmediately() {
		// A process id that does not exist is gone - the helper must not wait.
		long before = System.currentTimeMillis();

		CleanupHelper.waitForExit(Long.MAX_VALUE);

		assertTrue(System.currentTimeMillis() - before < 5000L);
	}
}
