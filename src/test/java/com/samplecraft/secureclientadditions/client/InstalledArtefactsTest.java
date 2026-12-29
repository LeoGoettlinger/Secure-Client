package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests the reading of the instance: the jars of the mods folders.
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

	/** Only zip archives are shader packs - the settings files of Iris are not. */
	@Test
	void nurZipDateienSindShader() throws IOException {
		Path directory = Files.createTempDirectory("secure-client-shader");

		Files.writeString(directory.resolve("pack.zip"), "x");
		Files.writeString(directory.resolve("pack.zip.txt"), "einstellungen");
		Files.createDirectory(directory.resolve("ordner.zip"));

		List<InstalledArtefacts.Artefact> shaders = InstalledArtefacts.shadersIn(directory);

		assertEquals(1, shaders.size(), "nur die .zip ist ein Shaderpack");
		assertEquals("pack.zip", shaders.get(0).name());
	}
}

// Die .noriskpack wird fuer die Allowlist nicht mehr gelesen: woher eine Mod
// kommt, entscheidet nichts - jede Mod der Instanz wird festgenagelt.
