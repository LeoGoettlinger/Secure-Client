package com.samplecraft.secureclientadditions;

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
 * Tests the blocking of a file that is not allowed.
 *
 * <p>The important thing is that the file is not deleted: it is renamed, so that the loader
 * does not take it the next time the game starts. The player keeps the file and can move it
 * back at any time.</p>
 */
class FileBlockingTest {
	@Test
	void aFileIsRenamedAndKept() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");

		assertEquals(FileBlocking.Outcome.BLOCKED, FileBlocking.block(file));

		assertFalse(Files.exists(file));

		Path blocked = directory.resolve("hack-client.jar.disabled");

		assertTrue(Files.exists(blocked));
		assertEquals("not allowed", Files.readString(blocked));
	}

	@Test
	void aFileThatIsAlreadyGoneIsNothing() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertEquals(FileBlocking.Outcome.NOTHING, FileBlocking.block(directory.resolve("nothing.jar")));
	}

	@Test
	void aFileThatIsNotThereIsNothing() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertEquals(FileBlocking.Outcome.NOTHING, FileBlocking.block(directory.resolve("nothing.jar")));
	}

	@Test
	void aLockedFileIsBlockedLater() throws IOException {
		// A file in a folder that cannot be written to cannot be renamed - the same
		// error a locked file produces on Windows.
		Path directory = Files.createTempDirectory("secure-client");
		Path folder = Files.createDirectory(directory.resolve("locked"));
		Path file = folder.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");

		folder.toFile().setWritable(false, false);

		try {
			assertEquals(FileBlocking.Outcome.PENDING, FileBlocking.block(file));
		} finally {
			folder.toFile().setWritable(true, false);
		}
	}

	@Test
	void anOlderBlockedFileIsNotOverwritten() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");
		Files.writeString(directory.resolve("hack-client.jar.disabled"), "from before");

		assertEquals(FileBlocking.Outcome.BLOCKED, FileBlocking.block(file));

		assertTrue(Files.exists(directory.resolve("hack-client.jar.disabled")));
		assertTrue(Files.exists(directory.resolve("hack-client.jar.1.disabled")));
		assertEquals("not allowed", Files.readString(directory.resolve("hack-client.jar.1.disabled")));
	}

	@Test
	void aBlockedFileCanBeRestored() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");

		FileBlocking.block(file);

		Path restored = FileBlocking.restore(directory.resolve("hack-client.jar.disabled"));

		assertNotNull(restored);
		assertTrue(Files.exists(restored));
		assertEquals("not allowed", Files.readString(restored));
	}

	@Test
	void aFileThatIsNotBlockedIsNotRestored() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.writeString(file, "not allowed");

		assertNull(FileBlocking.restore(file));
		assertTrue(Files.exists(file));
	}
}
