package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

import org.junit.jupiter.api.Test;

/**
 * Tests the cache of the hashes.
 *
 * <p>The cache is a speed-up, never a decision. It may only answer when the file still is
 * the file it was when the hash was calculated.</p>
 */
public class HashCacheTest {
	/** The hash of a file with a known content. */
	private static final String BEKANNT = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

	@Test
	public void derCacheIstSicherBeiMehrerenThreads() throws Exception {
		// Die Pruefung der Artefakte und das Admin-Menue lesen die Dateien
		// gleichzeitig. Der Cache darf dabei nicht kaputtgehen.
		Path file = Files.createTempFile("hash", ".jar");
		HashCache cache = HashCache.read(null);
		java.nio.file.attribute.BasicFileAttributes attrs = attributes(file);
		String hash = HashCache.hash(file);

		java.util.List<Thread> threads = new java.util.ArrayList<>();

		for (int i = 0; i < 8; i++) {
			Thread thread = new Thread(() -> {
				for (int run = 0; run < 200; run++) {
					cache.remember(file, attrs, hash);
					cache.cached(file, attrs);
					cache.entries();
				}
			});

			threads.add(thread);
			thread.start();
		}

		for (Thread thread : threads) {
			thread.join(30_000);
		}

		assertEquals(hash, cache.cached(file, attrs), "der Hash muss noch da sein");
		assertEquals(1, cache.entries(), "der Cache darf nicht kaputtgehen");
	}

	@Test
	public void einUnbekanntesFileHatKeinenEintrag() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");
		HashCache cache = HashCache.read(null);

		assertEquals("", cache.cached(file, attributes(file)));
	}

	@Test
	public void derHashEinerLeerenDateiIstBekannt() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");

		assertEquals(BEKANNT, HashCache.hash(file));
	}

	@Test
	public void einGemerkterHashWirdZurueckgegeben() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");
		HashCache cache = HashCache.read(null);

		cache.remember(file, attributes(file), BEKANNT);

		assertEquals(BEKANNT, cache.cached(file, attributes(file)));
	}

	@Test
	public void eineGeaenderteDateiWirdNichtAusDemCacheAntworten() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");
		HashCache cache = HashCache.read(null);

		cache.remember(file, attributes(file), BEKANNT);

		// Die Datei bekommt einen anderen Inhalt. Der Hash muss neu berechnet
		// werden - sonst wuerde eine ausgetauschte Datei durchgehen.
		Files.writeString(file, "anderer Inhalt", StandardCharsets.UTF_8);

		assertEquals("", cache.cached(file, attributes(file)));
	}

	@Test
	public void derCacheUeberlebtDasSchreibenUndLesen() throws Exception {
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Path file = Files.createTempFile("hash", ".jar");

		HashCache cache = HashCache.read(cacheFile);
		cache.remember(file, attributes(file), BEKANNT);

		assertTrue(cache.write(), "der Cache muss geschrieben werden");

		HashCache again = HashCache.read(cacheFile);

		assertEquals(BEKANNT, again.cached(file, attributes(file)));
	}

	@Test
	public void einKaputterCacheIstKeinGrundZuScheitern() throws Exception {
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Files.writeString(cacheFile, "kein json {{{", StandardCharsets.UTF_8);

		HashCache cache = HashCache.read(cacheFile);

		// Ein kaputter Cache wird verworfen - die Datei bekommt keine Antwort.
		assertEquals(0, cache.entries(), "ein kaputter Cache darf keine Eintraege erfinden");
	}

	@Test
	public void einCacheFalscherFormatWirdVerworfen() throws Exception {
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Path file = Files.createTempFile("hash", ".jar");

		Files.writeString(cacheFile, "{\"format\": 99, \"files\": {}}", StandardCharsets.UTF_8);

		HashCache cache = HashCache.read(cacheFile);

		assertEquals("", cache.cached(file, attributes(file)));
	}

	@Test
	public void einGeschriebenerCacheWirdNichtWiederGeschrieben() throws Exception {
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Path file = Files.createTempFile("hash", ".jar");

		HashCache cache = HashCache.read(cacheFile);
		cache.remember(file, attributes(file), BEKANNT);

		assertTrue(cache.write(), "der erste Schreibvorgang muss schreiben");
		assertFalse(cache.write(), "der zweite Schreibvorgang darf nichts aendern");
	}

	/** The attributes of a file. */
	private static BasicFileAttributes attributes(Path file) throws Exception {
		return Files.readAttributes(file, BasicFileAttributes.class);
	}
}
