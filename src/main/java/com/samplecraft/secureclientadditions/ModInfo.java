package com.samplecraft.secureclientadditions;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

/**
 * Reads the metadata of a mod from its jar.
 *
 * <p>The loader hands out the paths <em>inside</em> a jar, so the jar itself has to be found
 * in the mods folder. The id of the mod is what tells the files apart, and it is read from
 * the {@code fabric.mod.json} of the jar.</p>
 */
public final class ModInfo {
	/** The name of the file that describes a mod. */
	public static final String FILE_NAME = "fabric.mod.json";

	private ModInfo() {
	}

	/**
	 * Reads the {@code fabric.mod.json} of a mod jar.
	 *
	 * @param jar the jar of the mod
	 * @return the content of the file or {@code null} if the jar has none
	 */
	public static Optional<String> read(Path jar) {
		if (jar == null || !Files.isRegularFile(jar)) {
			return Optional.empty();
		}

		try (JarFile jarFile = new JarFile(jar.toFile())) {
			ZipEntry entry = jarFile.getEntry(FILE_NAME);

			if (entry == null) {
				return Optional.empty();
			}

			try (InputStream stream = jarFile.getInputStream(entry)) {
				return Optional.of(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
			}
		} catch (IOException e) {
			return Optional.empty();
		}
	}

	/**
	 * Reads the id of a mod from the content of its {@code fabric.mod.json}.
	 *
	 * @param metadata the content of the file
	 * @return the id of the mod or {@code null} if it has none
	 */
	public static String idOf(String metadata) {
		if (metadata == null) {
			return null;
		}

		try {
			com.google.gson.JsonObject object = com.google.gson.JsonParser
					.parseString(metadata)
					.getAsJsonObject();

			if (!object.has("id")) {
				return null;
			}

			return object.get("id").getAsString();
		} catch (Exception e) {
			return null;
		}
	}
}
