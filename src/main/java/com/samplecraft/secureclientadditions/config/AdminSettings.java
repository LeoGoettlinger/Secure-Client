package com.samplecraft.secureclientadditions.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.loader.api.FabricLoader;

/**
 * The settings of the administrator of the client.
 *
 * <p>They live in a file of their own next to the cache of the mod, so that the settings of
 * the administrator do not change the settings of the mod pack: the mod pack is the same for
 * every player, the settings of the administrator are not.</p>
 *
 * <p>The settings are meant for the administrator of the client. They make it possible to try
 * out the checks on a client that is exempt from them, to see what would happen without
 * changing anything, and to let a single mod pass or to forbid it by hand.</p>
 */
public final class AdminSettings {
	/** The name of the file with the settings. */
	public static final String FILE_NAME = "admin.json";

	private static AdminSettings instance;

	private final Path file;
	private boolean checksForMe;
	private boolean dryRun;
	private boolean applyBlocklist = true;
	private boolean reportToServer = true;
	private List<String> allowedIds = new ArrayList<>();
	private List<String> blockedIds = new ArrayList<>();

	private AdminSettings(Path file) {
		this.file = file;
	}

	/**
	 * The settings of this client.
	 *
	 * @return the settings
	 */
	public static synchronized AdminSettings get() {
		if (instance == null) {
			instance = load(defaultFile());
		}

		return instance;
	}

	/**
	 * The file with the settings.
	 *
	 * @return the file
	 */
	public static Path defaultFile() {
		try {
			return FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize()
					.resolve("secure-client-additions").resolve(FILE_NAME);
		} catch (Exception e) {
			return Path.of(FILE_NAME).toAbsolutePath().normalize();
		}
	}

	/**
	 * Reads the settings from a file.
	 *
	 * @param file the file with the settings
	 * @return the settings
	 */
	public static AdminSettings load(Path file) {
		AdminSettings settings = new AdminSettings(file);

		if (file == null || !Files.isRegularFile(file)) {
			return settings;
		}

		try {
			JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));

			if (!(parsed instanceof JsonObject object)) {
				return settings;
			}

			settings.checksForMe = bool(object, "checksForMe", false);
			settings.dryRun = bool(object, "dryRun", false);
			settings.applyBlocklist = bool(object, "applyBlocklist", true);
			settings.reportToServer = bool(object, "reportToServer", true);
			settings.allowedIds = strings(object, "allowedIds");
			settings.blockedIds = strings(object, "blockedIds");
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("The settings of the administrator could not be read: {}",
					e.toString());
		}

		return settings;
	}

	/** Reads a boolean out of an object. */
	private static boolean bool(JsonObject object, String key, boolean fallback) {
		JsonElement element = object.get(key);

		if (element == null) {
			return fallback;
		}

		try {
			return element.getAsBoolean();
		} catch (Exception e) {
			return fallback;
		}
	}

	/** Reads a list of strings out of an object. */
	private static List<String> strings(JsonObject object, String key) {
		List<String> values = new ArrayList<>();
		JsonElement element = object.get(key);

		if (element == null) {
			return values;
		}

		try {
			JsonArray array = element.getAsJsonArray();

			if (array == null) {
				return values;
			}

			for (int i = 0; i < array.size(); i++) {
				JsonElement entry = array.get(i);

				if (entry == null) {
					continue;
				}

				String value = entry.getAsString();

				if (value != null && !value.isBlank()) {
					values.add(value.trim());
				}
			}
		} catch (Exception e) {
			return values;
		}

		return values;
	}

	/**
	 * Writes the settings into the file.
	 *
	 * @return whether the file could be written
	 */
	public boolean save() {
		if (this.file == null) {
			return false;
		}

		try {
			Files.createDirectories(this.file.getParent());
			Files.writeString(this.file, toJson(), StandardCharsets.UTF_8);
			return true;
		} catch (IOException e) {
			SecureClientAdditions.LOGGER.warn("The settings of the administrator could not be written: {}",
					e.toString());
			return false;
		}
	}

	/**
	 * The settings as json.
	 *
	 * @return the json of the settings
	 */
	public String toJson() {
		StringBuilder builder = new StringBuilder();
		builder.append("{\n");
		builder.append("  \"checksForMe\": ").append(this.checksForMe).append(",\n");
		builder.append("  \"dryRun\": ").append(this.dryRun).append(",\n");
		builder.append("  \"applyBlocklist\": ").append(this.applyBlocklist).append(",\n");
		builder.append("  \"reportToServer\": ").append(this.reportToServer).append(",\n");
		builder.append("  \"allowedIds\": ").append(list(this.allowedIds)).append(",\n");
		builder.append("  \"blockedIds\": ").append(list(this.blockedIds)).append("\n");
		builder.append("}\n");
		return builder.toString();
	}

	/** A list of strings as json. */
	private static String list(List<String> values) {
		StringBuilder builder = new StringBuilder("[");

		for (int i = 0; i < values.size(); i++) {
			if (i > 0) {
				builder.append(", ");
			}

			builder.append('"').append(values.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
		}

		builder.append(']');
		return builder.toString();
	}

	/**
	 * Whether the checks also run for a player who is exempt from them.
	 *
	 * @return whether the checks run for the administrator
	 */
	public boolean checksForMe() {
		return this.checksForMe;
	}

	public void setChecksForMe(boolean value) {
		this.checksForMe = value;
	}

	/**
	 * Whether the findings are only reported and nothing is blocked.
	 *
	 * @return whether the client only reports
	 */
	public boolean dryRun() {
		return this.dryRun;
	}

	public void setDryRun(boolean value) {
		this.dryRun = value;
	}

	/**
	 * Whether the block list of the mod pack is applied.
	 *
	 * @return whether the block list is applied
	 */
	public boolean applyBlocklist() {
		return this.applyBlocklist;
	}

	public void setApplyBlocklist(boolean value) {
		this.applyBlocklist = value;
	}

	/**
	 * Whether the findings are sent to the server.
	 *
	 * @return whether the server is told about the findings
	 */
	public boolean reportToServer() {
		return this.reportToServer;
	}

	public void setReportToServer(boolean value) {
		this.reportToServer = value;
	}

	/**
	 * The ids of the mods that are allowed by hand.
	 *
	 * @return the ids
	 */
	public List<String> allowedIds() {
		return List.copyOf(this.allowedIds);
	}

	public void setAllowedIds(List<String> values) {
		this.allowedIds = values == null ? new ArrayList<>() : new ArrayList<>(values);
	}

	/**
	 * The ids of the mods that are forbidden by hand.
	 *
	 * @return the ids
	 */
	public List<String> blockedIds() {
		return List.copyOf(this.blockedIds);
	}

	public void setBlockedIds(List<String> values) {
		this.blockedIds = values == null ? new ArrayList<>() : new ArrayList<>(values);
	}

	/**
	 * Whether the given id is allowed by hand.
	 *
	 * @param id the id of the mod
	 * @return whether the mod is allowed
	 */
	public boolean isAllowedByHand(String id) {
		return contains(this.allowedIds, id);
	}

	/**
	 * Whether the given id is forbidden by hand.
	 *
	 * @param id the id of the mod
	 * @return whether the mod is forbidden
	 */
	public boolean isBlockedByHand(String id) {
		return contains(this.blockedIds, id);
	}

	/** Whether the list contains the id - the name and the id of a mod are the same here. */
	private static boolean contains(List<String> values, String id) {
		if (id == null || id.isBlank()) {
			return false;
		}

		String wanted = id.toLowerCase(Locale.ROOT);

		for (String value : values) {
			if (value != null && value.toLowerCase(Locale.ROOT).equals(wanted)) {
				return true;
			}
		}

		return false;
	}

	/** The file with the settings. */
	public Path file() {
		return this.file;
	}
}
