package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;

/**
 * Tests the reading of the instance: the jars of the mods folders and the
 * {@code .noriskpack} of the administrator.
 */
class InstalledArtefactsTest {
	@Test
	void dieJarDieInEinOrdnerLiegenWerdenGesammelt() throws IOException {
		Path directory = Files.createTempDirectory("secure-client-mods");

		Files.writeString(directory.resolve("b-mod.jar"), "b");
		Files.writeString(directory.resolve("a-mod.jar"), "a");
		Files.writeString(directory.resolve("keine-mod.txt"), "x");
		Files.createDirectory(directory.resolve("unterordner"));

		List<Path> jars = InstalledArtefacts.jarsIn(directory);

		assertEquals(2, jars.size(), "nur die JARs des Ordners");
		assertEquals("a-mod.jar", jars.get(0).getFileName().toString(), "sortiert nach Name");
		assertEquals("b-mod.jar", jars.get(1).getFileName().toString());
	}

	@Test
	void einFehlenderOrdnerHatKeineJar() throws IOException {
		Path directory = Files.createTempDirectory("secure-client-mods");

		assertTrue(InstalledArtefacts.jarsIn(directory.resolve("fehlt")).isEmpty());
	}

	@Test
	void dieNoriskpackNenntIhreMods() throws IOException {
		Path directory = Files.createTempDirectory("secure-client-pack");
		Path pack = directory.resolve("profil.noriskpack");

		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(pack))) {
			entry(out, "profile.json");
			entry(out, "overrides/mods/eigen-1.jar");
			entry(out, "overrides/mods/unterordner/eigen-2.jar");
			entry(out, "overrides/config.txt");
			entry(out, "mods/nicht-dabei.jar");
			entry(out, "overrides/mods/");
		}

		Set<String> files = InstalledArtefacts.modFilesOfNoriskpack(pack);

		assertEquals(Set.of("eigen-1.jar", "eigen-2.jar"), files,
				"nur die Mods aus overrides/mods/ - mit ihrem Dateinamen");
	}

	@Test
	void eineKaputteNoriskpackHatKeineMods() throws IOException {
		Path directory = Files.createTempDirectory("secure-client-pack");
		Path pack = directory.resolve("kaputt.noriskpack");

		try (OutputStream out = Files.newOutputStream(pack)) {
			out.write("kein zip".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		}

		assertTrue(InstalledArtefacts.modFilesOfNoriskpack(pack).isEmpty());
		assertTrue(InstalledArtefacts.modFilesOfNoriskpack(directory.resolve("fehlt")).isEmpty());
	}

	/** One entry of the test pack. */
	private static void entry(ZipOutputStream out, String name) throws IOException {
		out.putNextEntry(new ZipEntry(name));
		out.write(new byte[] { 1 });
		out.closeEntry();
	}
}
