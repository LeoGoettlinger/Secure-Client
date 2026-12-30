package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;

/**
 * Tests the reading of the metadata of a mod.
 *
 * <p>The id of the mod is what tells the jars in the mods folder apart. The loader hands out
 * the paths inside a jar, so the jar itself has to be found by its id.</p>
 */
class ModInfoTest {
	/** The metadata of a mod that is called doomsday. */
	private static final String METADATA = """
			{
			  "schemaVersion": 1,
			  "id": "doomsday",
			  "version": "1.0.0",
			  "name": "Doomsday Client",
			  "environment": "*"
			}
			""";

	@Test
	void theIdIsRead() {
		assertEquals("doomsday", ModInfo.idOf(METADATA));
	}

	@Test
	void derNameWirdGelesen() {
		assertEquals("Doomsday Client", ModInfo.nameOf(METADATA));
	}

	@Test
	void dieVersionWirdGelesen() {
		assertEquals("1.0.0", ModInfo.versionOf(METADATA));
	}

	@Test
	void fehlendeFelderSindNull() {
		assertEquals(null, ModInfo.nameOf("{\"schemaVersion\": 1}"));
		assertEquals(null, ModInfo.versionOf("{\"schemaVersion\": 1}"));
		assertEquals(null, ModInfo.nameOf(null));
		assertEquals(null, ModInfo.versionOf("kein json"));
	}

	@Test
	void aFileWithoutAnIdHasNone() {
		assertEquals(null, ModInfo.idOf("{\"schemaVersion\": 1}"));
	}

	@Test
	void aFileThatIsNoJsonHasNoId() {
		assertEquals(null, ModInfo.idOf("not json at all"));
	}

	@Test
	void nothingHasNoId() {
		assertEquals(null, ModInfo.idOf(null));
	}

	@Test
	void theMetadataOfAJarIsRead() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path jar = directory.resolve("doomsday-client-1.0.0.jar");

		try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
			out.putNextEntry(new JarEntry("fabric.mod.json"));
			out.write(METADATA.getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
		}

		Optional<String> metadata = ModInfo.read(jar);

		assertTrue(metadata.isPresent());
		assertEquals("doomsday", ModInfo.idOf(metadata.get()));
	}

	@Test
	void aJarWithoutMetadataHasNone() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path jar = directory.resolve("empty.jar");

		try (OutputStream out = Files.newOutputStream(jar)) {
			out.write("not a jar".getBytes(StandardCharsets.UTF_8));
		}

		assertTrue(ModInfo.read(jar).isEmpty());
	}
}
