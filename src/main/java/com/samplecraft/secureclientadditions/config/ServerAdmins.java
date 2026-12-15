package com.samplecraft.secureclientadditions.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * The list of the administrators of the server.
 *
 * <p>The administrators are named with their UUID - not with their name. A name can be
 * taken by another player: on a server that runs in offline mode every player may use
 * every name, and a name can also be given back by Mojang after a change. The UUID
 * belongs to the account and cannot be taken away.</p>
 *
 * <p>The file of the mod pack looks like this:</p>
 *
 * <pre>
 * {
 *   "admins": [
 *     { "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5", "username": "Sample_Craft" }
 *   ]
 * }
 * </pre>
 *
 * <p>The name is optional and is only used to show who the administrator is. An entry
 * that names only a player works as well - it is then matched by the name, and the
 * server writes a warning into its log, because that way the administrator can be
 * impersonated.</p>
 *
 * <p>The class is pure: it only reads a json and compares names and UUIDs. It can be
 * tested without a running server.</p>
 */
public final class ServerAdmins {
	/** One entry of the list of the administrators. */
	public record Entry(String uuid, String username) {
		/**
		 * Whether the entry names an account.
		 *
		 * @return whether the entry has a UUID
		 */
		public boolean hasUuid() {
			return uuid != null && !uuid.isBlank();
		}

		/**
		 * Whether the entry names a player by name.
		 *
		 * @return whether the entry has a name
		 */
		public boolean hasUsername() {
			return username != null && !username.isBlank();
		}

		/**
		 * The name of the administrator, or the UUID if the entry has no name.
		 *
		 * @return the text that is shown to the administrator
		 */
		public String label() {
			if (hasUsername()) {
				return username;
			}

			return uuid == null ? "" : uuid;
		}
	}

	private final List<Entry> entries;

	private ServerAdmins(List<Entry> entries) {
		this.entries = List.copyOf(entries);
	}

	/**
	 * Reads the list of the administrators.
	 *
	 * <p>Every shape that the mod pack may use is accepted: a list of objects, a list of
	 * strings (each one is a UUID or a name) and an object with an {@code admins} list.
	 * A file that cannot be read gives an empty list - an empty list means that nobody
	 * is an administrator, and not that everybody is.</p>
	 *
	 * @param json the content of the file
	 * @return the list of the administrators
	 */
	public static ServerAdmins parse(String json) {
		List<Entry> entries = new ArrayList<>();

		if (json == null || json.isBlank()) {
			return new ServerAdmins(entries);
		}

		try {
			JsonElement parsed = JsonParser.parseString(json);

			if (parsed instanceof JsonArray array) {
				readEntries(array, entries);
			} else if (parsed instanceof JsonObject object) {
				JsonElement list = object.get("admins");

				if (list == null) {
					list = object.get("administrators");
				}

				if (list instanceof JsonArray array) {
					readEntries(array, entries);
				} else {
					readEntries(new JsonArray(), entries);
				}
			}
		} catch (Exception e) {
			// A file that cannot be read gives an empty list.
		}

		return new ServerAdmins(entries);
	}

	private static void readEntries(JsonArray array, List<Entry> entries) {
		for (JsonElement element : array) {
			if (element == null) {
				continue;
			}

			if (element instanceof JsonObject object) {
				String uuid = string(object, "uuid");
				String username = string(object, "username");

				if (username.isBlank()) {
					username = string(object, "name");
				}

				if (uuid.isBlank() && username.isBlank()) {
					continue;
				}

				entries.add(new Entry(uuid, username));
				continue;
			}

			// A simple string is a UUID if it looks like one, and a name otherwise.
			String value = element.getAsString();

			if (value == null || value.isBlank()) {
				continue;
			}

			if (looksLikeUuid(value)) {
				entries.add(new Entry(value, ""));
			} else {
				entries.add(new Entry("", value));
			}
		}
	}

	private static String string(JsonObject object, String key) {
		JsonElement element = object.get(key);

		if (element == null || !element.isJsonPrimitive()) {
			return "";
		}

		String value = element.getAsString();
		return value == null ? "" : value.trim();
	}

	/**
	 * Whether the text looks like the UUID of an account.
	 *
	 * <p>The check is deliberately simple: 32 hexadecimal digits, with or without the
	 * dashes. A name that looks like that is not a realistic name.</p>
	 *
	 * @param value the text
	 * @return whether the text is a UUID
	 */
	public static boolean looksLikeUuid(String value) {
		if (value == null) {
			return false;
		}

		String text = value.trim();

		if (text.length() == 32) {
			return isHex(text);
		}

		if (text.length() == 36 && text.charAt(8) == '-' && text.charAt(13) == '-'
				&& text.charAt(18) == '-' && text.charAt(23) == '-') {
			return isHex(text.substring(0, 8)) && isHex(text.substring(9, 13))
					&& isHex(text.substring(14, 18)) && isHex(text.substring(19, 23))
					&& isHex(text.substring(24));
		}

		return false;
	}

	private static boolean isHex(String value) {
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);

			if ((c < '0' || c > '9') && (c < 'a' || c > 'f') && (c < 'A' || c > 'F')) {
				return false;
			}
		}

		return true;
	}

	/**
	 * The UUID without the dashes, in lower case.
	 *
	 * <p>The dashes are only a way of writing the UUID - a server may write them, and a
	 * player may not. The comparison is done without them.</p>
	 *
	 * @param value the UUID
	 * @return the UUID in the form that is compared
	 */
	public static String normalize(String value) {
		if (value == null) {
			return "";
		}

		StringBuilder builder = new StringBuilder(32);

		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);

			if (c == '-' || c == '{' || c == '}') {
				continue;
			}

			builder.append(Character.toLowerCase(c));
		}

		return builder.toString();
	}

	/**
	 * Whether the player with the given UUID is an administrator.
	 *
	 * @param uuid the UUID of the player
	 * @return whether the player is an administrator
	 */
	public boolean isAdmin(UUID uuid) {
		if (uuid == null) {
			return false;
		}

		String wanted = normalize(uuid.toString());

		for (Entry entry : entries) {
			if (!entry.hasUuid()) {
				continue;
			}

			if (normalize(entry.uuid()).equals(wanted)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Whether the player with the given name is an administrator.
	 *
	 * <p>This is only the fallback for a list that names the administrators by name.
	 * It is weaker than the UUID and the server writes a warning into its log when it
	 * is used.</p>
	 *
	 * @param username the name of the player
	 * @return whether the player is an administrator
	 */
	public boolean isAdminByName(String username) {
		if (username == null || username.isBlank()) {
			return false;
		}

		String wanted = username.trim().toLowerCase(Locale.ROOT);

		for (Entry entry : entries) {
			if (!entry.hasUsername()) {
				continue;
			}

			if (entry.username().trim().toLowerCase(Locale.ROOT).equals(wanted)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Whether the list names at least one administrator by name only.
	 *
	 * <p>The server uses this to write a warning: such an administrator can be
	 * impersonated.</p>
	 *
	 * @return whether the list is weak
	 */
	public boolean hasNameOnlyEntries() {
		for (Entry entry : entries) {
			if (!entry.hasUuid() && entry.hasUsername()) {
				return true;
			}
		}

		return false;
	}

	/** The entries of the list. */
	public List<Entry> entries() {
		return entries;
	}

	/** Whether the list is empty. */
	public boolean isEmpty() {
		return entries.isEmpty();
	}

	/** The number of the administrators. */
	public int size() {
		return entries.size();
	}
}
