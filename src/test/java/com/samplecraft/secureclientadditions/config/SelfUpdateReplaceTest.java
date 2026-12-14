package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Tests the writing of the new version over the jar of the running mod.
 *
 * <p>This is the most dangerous place of the update: a mistake here takes the mod away from
 * the player. A player without this mod has no protection, and the game may not even
 * start.</p>
 */
class SelfUpdateReplaceTest {
	@Test
	void theNewFileTakesThePlaceOfTheOldOne() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path own = directory.resolve("secure-client-additions.jar");
		Files.write(own, "old".getBytes(StandardCharsets.UTF_8));

		assertTrue(SelfUpdate.replace(own, "new".getBytes(StandardCharsets.UTF_8)));

		assertEquals("new", Files.readString(own));
	}

	@Test
	void aJarThatIsNotThereYetIsCreated() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path own = directory.resolve("secure-client-additions.jar");

		assertTrue(SelfUpdate.replace(own, "new".getBytes(StandardCharsets.UTF_8)));

		assertEquals("new", Files.readString(own));
	}

	@Test
	void noHelperFileIsLeftBehind() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path own = directory.resolve("secure-client-additions.jar");
		Files.write(own, "old".getBytes(StandardCharsets.UTF_8));

		SelfUpdate.replace(own, "new".getBytes(StandardCharsets.UTF_8));

		try (Stream<Path> files = Files.list(directory)) {
			List<String> names = files.map(path -> path.getFileName().toString()).toList();

			assertEquals(List.of("secure-client-additions.jar"), names);
		}
	}

	@Test
	void aHelperFileIsNoJar() throws IOException {
		// The loader reads every file that ends with ".jar" as a mod. A helper file with
		// that ending would be loaded at the next start.
		Path directory = Files.createTempDirectory("secure-client");
		Path own = directory.resolve("secure-client-additions.jar");
		Files.write(own, "old".getBytes(StandardCharsets.UTF_8));

		SelfUpdate.replace(own, "new".getBytes(StandardCharsets.UTF_8));

		try (Stream<Path> files = Files.list(directory)) {
			List<String> jars = files
					.map(path -> path.getFileName().toString())
					.filter(name -> name.endsWith(".jar"))
					.toList();

			assertEquals(List.of("secure-client-additions.jar"), jars);
		}
	}

	@Test
	void theOldFileStaysWhenTheDirectoryCannotBeWritten() throws IOException {
		// A folder that cannot be written to: the new file cannot be put in place.
		Path directory = Files.createTempDirectory("secure-client");
		Path own = directory.resolve("secure-client-additions.jar");
		Files.write(own, "old".getBytes(StandardCharsets.UTF_8));

		boolean readonly = directory.toFile().setWritable(false);

		try {
			if (!readonly) {
				// The test runs as a user that may write anyway - then this case cannot
				// be made and is left out.
				return;
			}

			assertFalse(SelfUpdate.replace(own, "new".getBytes(StandardCharsets.UTF_8)));

			// The old file is still there - the player keeps the mod.
			assertEquals("old", Files.readString(own));
		} finally {
			directory.toFile().setWritable(true);
		}
	}

	@Test
	void nothingIsWrittenWithoutAFile() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");

		assertFalse(SelfUpdate.replace(null, "new".getBytes(StandardCharsets.UTF_8)));
		assertFalse(SelfUpdate.replace(directory.resolve("x.jar"), null));
	}

	@Test
	void anEmptyFileIsWrittenAsWell() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path own = directory.resolve("secure-client-additions.jar");
		Files.write(own, "old".getBytes(StandardCharsets.UTF_8));

		assertTrue(SelfUpdate.replace(own, new byte[0]));

		assertEquals(0, Files.size(own));
	}
}
