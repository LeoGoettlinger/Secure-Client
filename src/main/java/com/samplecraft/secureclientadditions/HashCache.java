package com.samplecraft.secureclientadditions;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Caches the hash of a file, so that the same file is not read again and again.
 *
 * <p>The hash of a file is the proof of its identity: the allow list names it, and the
 * client and the server compare it. But the hash of a mod has to be calculated every time
 * the admin menu is opened, and a pack with fifty mods takes seconds - the jar files have
 * to be read completely, and the game waits for it.</p>
 *
 * <p>This cache remembers the hash of a file together with the size, the time and a
 * fingerprint of the content of the file. A file that was changed has another size or
 * another time, and then the hash is calculated again. A file that was not changed keeps
 * its hash, and the game does not wait.</p>
 *
 * <p>The cache is a speed-up, never a decision. It never says that a file is allowed - that
 * is the job of the allow list and of {@link ArtefactRules}. It only remembers what was
 * calculated before, so that the same file does not have to be read twice.</p>
 *
 * <p>The cache lies in the folder of the mod itself. It is written when the game ends and
 * read when the game starts, so that the second start of the game is as fast as the
 * first.</p>
 */
public final class HashCache {
	/** The name of the file of the cache. */
	public static final String FILE_NAME = "hashes.json";

	/** The version of the format of the cache. */
	private static final int FORMAT = 3;

	/**
	 * How many bytes of the beginning, of the middle and of the end of a file belong
	 * to the fingerprint.
	 */
	private static final int FINGERPRINT_BYTES = 4096;

	/** The cache of the hashes, by the path of the file. */
	private final Map<String, Entry> entries = new LinkedHashMap<>();

	/** Whether the cache was changed and has to be written. */
	private boolean changed;

	/** The file of the cache. */
	private final Path file;

	private HashCache(Path file) {
		this.file = file;
	}

	/**
	 * Reads the cache of a file.
	 *
	 * <p>A cache that cannot be read is an empty cache - a broken cache must not stop the
	 * game. The hashes are then simply calculated again.</p>
	 *
	 * @param file the file of the cache
	 * @return the cache
	 */
	public static HashCache read(Path file) {
		HashCache cache = new HashCache(file);

		if (file == null || !Files.isRegularFile(file)) {
			return cache;
		}

		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonElement root = JsonParser.parseReader(reader);

			if (!root.isJsonObject()) {
				return cache;
			}

			JsonObject object = root.getAsJsonObject();

			if (!object.has("format") || object.get("format").getAsInt() != FORMAT) {
				return cache;
			}

			JsonObject stored = object.getAsJsonObject("files");

			if (stored == null) {
				return cache;
			}

			for (Map.Entry<String, JsonElement> item : stored.entrySet()) {
				JsonElement value = item.getValue();

				if (!value.isJsonObject()) {
					continue;
				}

				JsonObject entry = value.getAsJsonObject();

				if (!entry.has("hash") || !entry.has("size") || !entry.has("time")) {
					continue;
				}

				if (!entry.has("fingerprint")) {
					// Eine Datei ohne Fingerabdruck stammt aus einer aelteren
					// Fassung des Caches. Ohne den Fingerabdruck kann der Cache
					// nicht wissen, ob die Datei noch dieselbe ist - er wird
					// verworfen, und die Hashes werden neu berechnet.
					continue;
				}

				cache.entries.put(item.getKey(), new Entry(
						entry.get("hash").getAsString(),
						entry.get("size").getAsLong(),
						entry.get("time").getAsLong(),
						entry.get("fingerprint").getAsString()));
			}
		} catch (Exception e) {
			// A broken cache is no reason to stop. The hashes are calculated again.
			cache.entries.clear();
		}

		return cache;
	}

	/**
	 * How many files the cache knows.
	 *
	 * @return the number of entries
	 */
	public synchronized int entries() {
		return this.entries.size();
	}

	/**
	 * The hash of a file, if the cache knows it.
	 *
	 * <p>The cache only answers when the file still has the size and the time it had when
	 * the hash was calculated. Otherwise the answer is empty and the hash has to be
	 * calculated again.</p>
	 *
	 * @param path the file
	 * @param attributes the attributes of the file
	 * @param fingerprint the fingerprint of the content of the file
	 * @return the hash, or an empty string
	 */
	public synchronized String cached(Path path, BasicFileAttributes attributes, String fingerprint) {
		if (path == null || attributes == null || fingerprint == null || fingerprint.isBlank()) {
			return "";
		}

		Entry entry = this.entries.get(key(path));

		if (entry == null) {
			return "";
		}

		if (entry.size() != attributes.size() || entry.time() != attributes.lastModifiedTime().toMillis()) {
			return "";
		}

		if (!entry.fingerprint().equals(fingerprint)) {
			// Die Datei ist ausgetauscht worden, ohne dass ihre Groesse und ihre
			// Zeit sich geaendert haben. Der Cache darf die alte Antwort nicht
			// mehr geben - sonst wuerde ein Cheat durchgehen.
			return "";
		}

		return entry.hash();
	}

	/**
	 * Remembers the hash of a file.
	 *
	 * @param path the file
	 * @param attributes the attributes of the file
	 * @param hash the hash of the file
	 * @param fingerprint the fingerprint of the content of the file
	 */
	public synchronized void remember(Path path, BasicFileAttributes attributes, String hash,
			String fingerprint) {
		if (path == null || attributes == null || hash == null || hash.isBlank()
				|| fingerprint == null || fingerprint.isBlank()) {
			return;
		}

		String key = key(path);
		Entry entry = new Entry(hash, attributes.size(), attributes.lastModifiedTime().toMillis(),
				fingerprint);
		Entry old = this.entries.get(key);

		if (old == null || !old.equals(entry)) {
			this.changed = true;
		}

		this.entries.put(key, entry);
	}

	/**
	 * Writes the cache, if it was changed.
	 *
	 * @return whether the cache was written
	 */
	public synchronized boolean write() {
		if (!this.changed || this.file == null) {
			return false;
		}

		JsonObject root = new JsonObject();
		root.addProperty("format", FORMAT);

		JsonObject files = new JsonObject();

		for (Map.Entry<String, Entry> item : this.entries.entrySet()) {
			JsonObject entry = new JsonObject();
			entry.addProperty("hash", item.getValue().hash());
			entry.addProperty("size", item.getValue().size());
			entry.addProperty("time", item.getValue().time());
			entry.addProperty("fingerprint", item.getValue().fingerprint());
			files.add(item.getKey(), entry);
		}

		root.add("files", files);

		Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

		try {
			Path parent = this.file.getParent();

			if (parent != null) {
				Files.createDirectories(parent);
			}

			try (Writer writer = Files.newBufferedWriter(this.file, StandardCharsets.UTF_8)) {
				gson.toJson(root, writer);
			}

			this.changed = false;
			return true;
		} catch (IOException e) {
			// The cache is a speed-up. If it cannot be written, the game still works.
			return false;
		}
	}

	/**
	 * A short fingerprint of the content of a file.
	 *
	 * <p>The cache remembers the hash of a file together with its size and its time.
	 * That is not enough on its own: a file can be replaced by one of the same size,
	 * and the time can be set back. The cache would then answer with the hash of the
	 * old file - and a cheat would pass the check.</p>
	 *
	 * <p>The fingerprint closes that door. It is a hash over the first, the middle and
	 * the last four kilobytes of the file. A file that was replaced has to have the
	 * same beginning, the same middle and the same end to be taken for the old one -
	 * for a jar that is the Verzeichnis am Ende der Datei: ein anderes Jar hat ein
	 * anderes Verzeichnis, weil das Verzeichnis die Pruefsummen der Eintraege
	 * enthaelt.</p>
	 *
	 * <p>Eine Datei bis zu zwanzig Kilobyte wird ganz gelesen - da ist der
	 * Fingerabdruck der Hash der ganzen Datei.</p>
	 *
	 * <p><strong>Der Fingerabdruck ist kein Beweis.</strong> Er ist eine Stichprobe,
	 * kein Beweis fuer dieselbe Datei: wer die Datei und den Cache aendern kann, kann
	 * auch eine Datei bauen, die die Stichprobe trifft. Der Cache ist eine
	 * Beschleunigung und keine Entscheidung - wer eine Datei austauschen kann, kann
	 * auch die Mod aendern, die den Cache liest.</p>
	 *
	 * @param file the file
	 * @return the fingerprint, or an empty string
	 */
	public static String fingerprint(Path file) {
		if (file == null || !Files.isRegularFile(file)) {
			return "";
		}

		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			long size = Files.size(file);

			if (size <= 5L * FINGERPRINT_BYTES) {
				// Eine kleine Datei wird ganz gelesen - das ist der Beweis.
				try (var stream = Files.newInputStream(file)) {
					byte[] buffer = new byte[16384];
					int read;

					while ((read = stream.read(buffer)) > 0) {
						digest.update(buffer, 0, read);
					}
				}

				return HexFormat.of().formatHex(digest.digest());
			}

			try (var channel = java.nio.channels.FileChannel.open(file,
					java.nio.file.StandardOpenOption.READ)) {
				// Der Anfang, die Mitte und das Ende der Datei.
				window(digest, channel, 0);
				window(digest, channel, (size - FINGERPRINT_BYTES) / 2);
				window(digest, channel, size - FINGERPRINT_BYTES);
			}

			return HexFormat.of().formatHex(digest.digest());
		} catch (IOException | NoSuchAlgorithmException e) {
			return "";
		}
	}

	/**
	 * Reads a window of the file into the fingerprint.
	 *
	 * @param digest the hash
	 * @param channel the file
	 * @param at where the window begins
	 * @throws IOException when the file cannot be read
	 */
	private static void window(MessageDigest digest, java.nio.channels.FileChannel channel, long at)
			throws IOException {
		channel.position(at);

		java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate(FINGERPRINT_BYTES);
		int total = 0;

		while (buffer.hasRemaining() && total < FINGERPRINT_BYTES) {
			int count = channel.read(buffer);

			if (count <= 0) {
				break;
			}

			total += count;
		}

		digest.update(buffer.array(), 0, total);
	}

	/**
	 * The hash of a file.
	 *
	 * @param file the file
	 * @return the hash, or an empty string
	 */
	public static String hash(Path file) {
		if (file == null || !Files.isRegularFile(file)) {
			return "";
		}

		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");

			try (var stream = Files.newInputStream(file)) {
				byte[] buffer = new byte[16384];
				int read;

				while ((read = stream.read(buffer)) > 0) {
					digest.update(buffer, 0, read);
				}
			}

			return HexFormat.of().formatHex(digest.digest());
		} catch (IOException | NoSuchAlgorithmException e) {
			return "";
		}
	}

	/** The key of a file in the cache. */
	private static String key(Path path) {
		try {
			return path.toRealPath().toString();
		} catch (IOException e) {
			return path.toAbsolutePath().toString();
		}
	}

	/** One entry of the cache. */
	private record Entry(String hash, long size, long time, String fingerprint) {
	}
}
