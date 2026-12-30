package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
		String fingerprint = HashCache.fingerprint(file);

		java.util.List<Thread> threads = new java.util.ArrayList<>();

		for (int i = 0; i < 8; i++) {
			Thread thread = new Thread(() -> {
				for (int run = 0; run < 200; run++) {
					cache.remember(file, attrs, hash, fingerprint);
					cache.cached(file, attrs, fingerprint);
					cache.entries();
				}
			});

			threads.add(thread);
			thread.start();
		}

		for (Thread thread : threads) {
			thread.join(30_000);
		}

		assertEquals(hash, cache.cached(file, attrs, fingerprint), "der Hash muss noch da sein");
		assertEquals(1, cache.entries(), "der Cache darf nicht kaputtgehen");
	}

	@Test
	public void einUnbekanntesFileHatKeinenEintrag() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");
		HashCache cache = HashCache.read(null);

		assertEquals("", cache.cached(file, attributes(file), HashCache.fingerprint(file)));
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

		cache.remember(file, attributes(file), BEKANNT, HashCache.fingerprint(file));

		assertEquals(BEKANNT, cache.cached(file, attributes(file), HashCache.fingerprint(file)));
	}

	@Test
	public void eineGeaenderteDateiWirdNichtAusDemCacheAntworten() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");
		HashCache cache = HashCache.read(null);

		cache.remember(file, attributes(file), BEKANNT, HashCache.fingerprint(file));

		// Die Datei bekommt einen anderen Inhalt. Der Hash muss neu berechnet
		// werden - sonst wuerde eine ausgetauschte Datei durchgehen.
		Files.writeString(file, "bbbb", StandardCharsets.UTF_8);

		assertEquals("", cache.cached(file, attributes(file), HashCache.fingerprint(file)));
	}

	@Test
	public void eineAusgetauschteDateiMitGleicherGroesseUndGleicherZeitWirdNichtAngenommen()
			throws Exception {
		// Das ist der Fall, der ohne den Fingerabdruck durchgeht: die Datei wird
		// durch eine andere mit derselben Groesse ersetzt, und die Zeit wird
		// zurueckgesetzt. Der Cache darf die alte Antwort nicht mehr geben -
		// sonst waere ein ausgetauschtes Mod erlaubt.
		Path file = Files.createTempFile("hash", ".jar");

		Files.writeString(file, "aaaa", StandardCharsets.UTF_8);

		BasicFileAttributes before = attributes(file);
		HashCache cache = HashCache.read(null);

		cache.remember(file, before, BEKANNT, HashCache.fingerprint(file));

		Files.writeString(file, "bbbb", StandardCharsets.UTF_8);
		Files.setLastModifiedTime(file, before.lastModifiedTime());

		assertEquals(before.size(), attributes(file).size(), "die Groesse muss gleich sein");
		assertEquals(before.lastModifiedTime(), attributes(file).lastModifiedTime(),
				"die Zeit muss gleich sein");

		assertEquals("", cache.cached(file, attributes(file), HashCache.fingerprint(file)),
				"eine ausgetauschte Datei darf nicht aus dem Cache kommen");
	}

	@Test
	public void derFingerabdruckEinerAusgetauschtenDateiIstAnder() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");

		Files.writeString(file, "aaaa", StandardCharsets.UTF_8);

		String before = HashCache.fingerprint(file);

		Files.writeString(file, "bbbb", StandardCharsets.UTF_8);

		assertNotEquals(before, HashCache.fingerprint(file),
				"der Fingerabdruck muss den Wechsel bemerken");
	}

	/**
	 * A file whose middle was changed is not the file the cache knows.
	 *
	 * <p>The attacker keeps the beginning and the end of the file and changes only the
	 * middle, so that the file has the same size and the same time. The fingerprint
	 * takes a sample out of the middle as well - otherwise the cache would answer with
	 * the hash of the old file and the cheat would pass.</p>
	 */
	@Test
	public void eineDateiMitAnderemInhaltInDerMitteWirdNichtAngenommen() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");

		byte[] inhalt = new byte[65536];
		java.util.Arrays.fill(inhalt, 0, 4096, (byte) 'a');
		java.util.Arrays.fill(inhalt, 4096, 61440, (byte) 'x');
		java.util.Arrays.fill(inhalt, 61440, 65536, (byte) 'b');

		Files.write(file, inhalt);

		BasicFileAttributes before = attributes(file);
		HashCache cache = HashCache.read(null);

		cache.remember(file, before, BEKANNT, HashCache.fingerprint(file));

		// Nur die Mitte wird geaendert: Anfang und Ende bleiben gleich.
		inhalt[30720] = 'y';

		Files.write(file, inhalt);
		Files.setLastModifiedTime(file, before.lastModifiedTime());

		assertEquals(before.size(), attributes(file).size(), "die Groesse muss gleich sein");
		assertEquals(before.lastModifiedTime(), attributes(file).lastModifiedTime(),
				"die Zeit muss gleich sein");

		assertEquals("", cache.cached(file, attributes(file), HashCache.fingerprint(file)),
				"eine Datei mit anderem Inhalt darf nicht aus dem Cache kommen");
	}

	/**
	 * A small file is read completely.
	 *
	 * <p>The fingerprint of a small file is the hash of the whole file - there is
	 * nothing to sample.</p>
	 */
	@Test
	public void derFingerabdruckEinerKleinenDateiIstDerGanzeInhalt() throws Exception {
		Path file = Files.createTempFile("hash", ".jar");

		Files.writeString(file, "aaaa", StandardCharsets.UTF_8);

		assertEquals(HashCache.hash(file), HashCache.fingerprint(file),
				"eine kleine Datei wird ganz gelesen");
	}

	/**
	 * A cache of the previous format is thrown away.
	 *
	 * <p>The fingerprint was extended: the old entries do not have the sample out of
	 * the middle of the file and must not be used any more.</p>
	 */
	@Test
	public void einCacheDesVorigenFormatsWirdVerworfen() throws Exception {
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Path file = Files.createTempFile("hash", ".jar");

		Files.writeString(cacheFile,
				"{\"format\": 2, \"files\": {\"" + file.toAbsolutePath() + "\": "
						+ "{\"hash\": \"" + BEKANNT + "\", \"size\": 0, \"time\": 0, "
						+ "\"fingerprint\": \"abc\"}}}");

		HashCache cache = HashCache.read(cacheFile);

		assertEquals(0, cache.entries(), "ein Cache des vorigen Formats darf nicht benutzt werden");
		assertEquals("", cache.cached(file, attributes(file), HashCache.fingerprint(file)));
	}

	@Test
	public void derCacheUeberlebtDasSchreibenUndLesen() throws Exception {
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Path file = Files.createTempFile("hash", ".jar");

		HashCache cache = HashCache.read(cacheFile);
		cache.remember(file, attributes(file), BEKANNT, HashCache.fingerprint(file));

		assertTrue(cache.write(), "der Cache muss geschrieben werden");

		HashCache again = HashCache.read(cacheFile);

		assertEquals(BEKANNT, again.cached(file, attributes(file), HashCache.fingerprint(file)));
	}

	@Test
	public void einAlterCacheOhneFingerabdruckWirdVerworfen() throws Exception {
		// Ein Cache aus einer aelteren Fassung kennt keinen Fingerabdruck. Er
		// darf nicht benutzt werden - sonst wuerde eine ausgetauschte Datei
		// durchgehen.
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Path file = Files.createTempFile("hash", ".jar");

		Files.writeString(cacheFile,
				"{\"format\": 1, \"files\": {\"" + file.toAbsolutePath() + "\": "
						+ "{\"hash\": \"" + BEKANNT + "\", \"size\": 0, \"time\": 0}}}");

		HashCache cache = HashCache.read(cacheFile);

		assertEquals(0, cache.entries(), "ein alter Cache darf keine Eintraege behalten");
		assertEquals("", cache.cached(file, attributes(file), HashCache.fingerprint(file)));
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

		assertEquals("", cache.cached(file, attributes(file), HashCache.fingerprint(file)));
	}

	@Test
	public void einGeschriebenerCacheWirdNichtWiederGeschrieben() throws Exception {
		Path cacheFile = Files.createTempFile("hashes", ".json");
		Path file = Files.createTempFile("hash", ".jar");

		HashCache cache = HashCache.read(cacheFile);
		cache.remember(file, attributes(file), BEKANNT, HashCache.fingerprint(file));

		assertTrue(cache.write(), "der erste Schreibvorgang muss schreiben");
		assertFalse(cache.write(), "der zweite Schreibvorgang darf nichts aendern");
	}

	/** The attributes of a file. */
	private static BasicFileAttributes attributes(Path file) throws Exception {
		return Files.readAttributes(file, BasicFileAttributes.class);
	}
}
