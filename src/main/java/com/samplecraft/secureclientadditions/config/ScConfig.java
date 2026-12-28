package com.samplecraft.secureclientadditions.config;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * In memory representation of every configuration file that lives in the external mod pack
 * repository. The mod never writes a configuration file of its own, everything is fetched from
 * https://github.com/LeoGoettlinger/SC-ModPack at runtime.
 */
public final class ScConfig {
	/**
	 * The longest interval between two checks, in ticks.
	 *
	 * <p>Five minutes. The mod pack may ask for a shorter interval - a longer one does not
	 * make sense, because then a mod that is installed while the game is running would stay
	 * unnoticed for a long time.</p>
	 */
	public static final int MAX_CHECK_INTERVAL_TICKS = 20 * 300;

	/** The name of the owner that stands for the mod pack itself. */
	public static final String OWNER_MODPACK = "modpack";

	/** The name of the owner that stands for the launcher of the player. */
	public static final String OWNER_LAUNCHER = "launcher";

	/**
	 * The name of the owner that stands for the player himself.
	 *
	 * <p>Kept from older allow lists - the check no longer distinguishes owners, so the
	 * field only documents where an entry came from.</p>
	 */
	public static final String OWNER_PLAYER = "player";

	/**
	 * A single entry of the allow list (mod, resource pack, shader or java agent).
	 *
	 * <p>The file of an entry comes either from the mod pack repository ({@code file}) or from an
	 * absolute address ({@code url}). The NoRisk mods are not stored in the mod pack repository -
	 * they are downloaded once from the official NoRisk repositories, the same way the official
	 * launcher does it with its mod cache, and the mod pack only names them.</p>
	 *
	 * <p>{@code id} is the id that the official pack uses, {@code modId} is the Fabric mod id of
	 * the jar. They can be different - the pack calls the voice chat {@code simple-voice-chat},
	 * the mod itself calls itself {@code voicechat}. Both are compared.</p>
	 *
	 * <p>{@code owner} is kept from older allow lists and no longer decides anything: the
	 * check compares every installed file with the allow list, wherever it lies and whoever
	 * put it there, and a file that does not fit is reported - never touched, never
	 * downloaded. The field only documents where an entry came from. Originally it said who
	 * is in charge of the file. {@code modpack} means that the mod
	 * pack owns it. {@code launcher} means
	 * that the launcher of the player owns it - the official NoRisk launcher keeps the mods of
	 * a profile in its own mod cache and puts the mods of a mod pack into the mods folder of
	 * the instance. Such a file is never installed by the client: it would end up twice in the
	 * game, and the game refuses to start with two copies of the same mod. The client only
	 * checks it - the name, and the hash and the version when the allow list names them.</p>
	 *
	 * <p>{@code optional} says that the artefact may be missing. An entry that is not
	 * optional has to be installed - if it is not there, the check reports it as missing
	 * and the player may not join the server. An optional entry is only checked when it
	 * is there: installed, it has to fit - name, file, hash and version.</p>
	 *
	 * <p>{@code versionFromJar} says that the version of the entry was read from the
	 * {@code fabric.mod.json} of the jar. A version that comes from the official pack is a
	 * build number - the client does not know it and would call the mod a violation. The
	 * marker is kept as it is written in the allow list, so that a draft of the allow list
	 * does not change an entry behind the back of the administrator.</p>
	 */
	public record AllowedEntry(String name, String id, String modId, String sha256, String version, String file,
			String target, String url, String owner, boolean versionFromJar, boolean optional) {
		/**
		 * Creates an entry that belongs to the mod pack.
		 *
		 * <p>Without a named owner the mod pack is in charge of the file - that is the rule
		 * that was in force before the owners were introduced.</p>
		 */
		public AllowedEntry(String name, String id, String modId, String sha256, String version, String file,
				String target, String url) {
			this(name, id, modId, sha256, version, file, target, url, OWNER_MODPACK);
		}

		/**
		 * Creates an entry without a named owner.
		 *
		 * <p>Without a marker the version is assumed to come from the jar - that is the rule
		 * of the allow list: an entry that names a version must name a version that the
		 * client can read from the mod itself.</p>
		 */
		public AllowedEntry(String name, String id, String modId, String sha256, String version, String file,
				String target, String url, String owner) {
			this(name, id, modId, sha256, version, file, target, url, owner,
					version != null && !version.isBlank(), false);
		}

		/**
		 * Creates an entry without the optional marker.
		 *
		 * <p>Kept so that the older style of calling the entry keeps working - an entry
		 * that was written before the marker existed is not optional.</p>
		 */
		public AllowedEntry(String name, String id, String modId, String sha256, String version, String file,
				String target, String url, String owner, boolean versionFromJar) {
			this(name, id, modId, sha256, version, file, target, url, owner, versionFromJar, false);
		}

		public boolean hasHash() {
			return sha256 != null && !sha256.isBlank();
		}

		/**
		 * Whether the entry names the file of the artefact.
		 *
		 * <p>An entry that names a file allows exactly that file. An entry that names
		 * only the mod allows every file of that mod - the name of the file is then not
		 * part of the permission.</p>
		 *
		 * <p>The name of the file is the one that the client uses: a name with a path
		 * in it is not a file name and is not used at all.</p>
		 *
		 * @return whether the entry names a file
		 */
		public boolean hasTarget() {
			return !targetName().isEmpty();
		}

		/**
		 * Whether the entry of the allow list names a file that was delivered by the mod
		 * pack definition.
		 *
		 * <p>Originally this marker meant "the launcher owns the file, the client only
		 * reports it". The check does not look at that any more - it compares every file,
		 * wherever it lies and whoever installed it. The marker stays useful for the draft
		 * of the allow list: a mod that fits to an entry of the official pack is written
		 * with the address of the pack, because its hash is only known to the build of the
		 * pack.</p>
		 *
		 * @return whether the entry stands for a mod pack file
		 */
		public boolean usesModpack() {
			return owner != null && (OWNER_LAUNCHER.equalsIgnoreCase(owner.trim())
				|| "modpack".equalsIgnoreCase(owner.trim()));
		}

		/**
		 * Whether a file matches the hash of the entry.
		 *
		 * <p>An entry without a SHA-256 matches every file. That is the case for the files
		 * that are already installed in the game: the check compares what is installed with
		 * what the mod pack allows. If the mod pack names no hash, there is nothing to
		 * compare - the file stays as it is.</p>
		 *
		 * <p>An entry without a hash allows every file of the mod it names; the check then
		 * compares the name (and the file, when the entry names one) only.</p>
		 *
		 * @param hash the hash of the file
		 * @return whether the file matches
		 */
		public boolean matchesHash(String hash) {
			return !hasHash() || (hash != null && sha256.equalsIgnoreCase(hash));
		}

		public boolean matchesName(String other) {
			// Eine leere Angabe benennt keine Mod. Ohne diese Regel wuerde eine
			// leere ID auf jeden Eintrag mit leerer modId passen - also auf
			// fast jeden Eintrag - und eine Datei ohne ID gaelte als benannt.
			if (other == null || other.isBlank()) {
				return false;
			}

			if (name != null && name.equalsIgnoreCase(other)) {
				return true;
			}

			if (id != null && id.equalsIgnoreCase(other)) {
				return true;
			}

			return modId != null && modId.equalsIgnoreCase(other);
		}

		public boolean matchesVersion(String other) {
			return version == null || version.isBlank() || (other != null && version.equalsIgnoreCase(other));
		}

		/** Whether the entry names a file that can be downloaded at all. */
		public boolean hasSource() {
			return (url != null && !url.isBlank()) || (file != null && !file.isBlank());
		}

		/**
		 * The name of the file in the game directory.
		 *
		 * <p>The target comes from the mod pack. It must be a plain file name - a path with
		 * a {@code ..} in it or an absolute path would write the file outside of the mods
		 * folder, and a mod pack that names such a target is not used.</p>
		 */
		public String targetName() {
			if (target != null && !target.isBlank()) {
				return ConfigPaths.plainFileName(target);
			}

			if (file != null && !file.isBlank()) {
				try {
					return Path.of(file).getFileName().toString();
				} catch (InvalidPathException e) {
					return "";
				}
			}

			return "";
		}
	}

	/** A ban / deactivation entry. */
	public record BanEntry(String username, String reason, String duration, boolean permanent) {
	}

	/** A config file that is forced onto the client by the mod pack. */
	public record ForcedConfig(String path, String target, String sha256) {
	}

	/** The whole configuration of the mod, merged from all repository files. */
	public record Data(
			String serverAddress,
			int serverPort,
			String serverLabel,
			boolean modCheckEnabled,
			boolean resourcePackCheckEnabled,
			boolean shaderCheckEnabled,
			boolean injectionCheckEnabled,
			boolean forceConfigFilesEnabled,
			boolean noriskFunctionsEnabled,
			boolean requireModOnServer,
			int kickTimeoutSeconds,
			int checkIntervalSeconds,
		boolean deactivated,
		String deactivationReason,
		String deactivationDuration,
		boolean globalDeactivated,
		List<AllowedEntry> allowedMods,
		List<AllowedEntry> allowedResourcePacks,
		List<AllowedEntry> allowedShaders,
		List<AllowedEntry> allowedAgents,
		List<String> blockedKeywords,
		boolean restoreMissingFiles,
		List<String> allowedUsernames,
		List<String> disabledNoriskFunctions,
		List<BanEntry> bans,
		List<ForcedConfig> forcedConfigFiles,
		boolean allowlistLoaded,
		boolean kickOnNotAllowedMod,
		ServerAdmins admins
	) {
		/**
		 * The number of ticks between two checks of the installed artefacts.
		 *
		 * <p>The mod pack decides how often the client checks. A shorter interval than the
		 * own one is used - otherwise a shorter interval of the administrator would have no
		 * effect at all, because the own interval is always reached as well.</p>
		 *
		 * @return the number of ticks
		 */
		public int checkIntervalTicks() {
			return Math.min(MAX_CHECK_INTERVAL_TICKS, checkIntervalSeconds * 20);
		}

		public String serverHostPort() {
			if (serverAddress == null || serverAddress.isBlank()) {
				return "";
			}

			if (serverAddress.contains(":") && !serverAddress.startsWith("[")) {
				return serverAddress;
			}

			return serverAddress + ":" + serverPort;
		}

		/**
		 * Whether a player is removed from the server when the report of his client names a
		 * mod of the player that is not allowed.
		 *
		 * <p>The client blocks such a mod itself. The server removes the player as well,
		 * so that a client that lies about its mods does not get further than the first
		 * report.</p>
		 *
		 * @return whether the player is removed
		 */
		public boolean kickOnNotAllowedMod() {
			return kickOnNotAllowedMod;
		}

		public boolean isAllowedUsername(String username) {
			if (username == null || username.isBlank()) {
				return false;
			}

			for (String allowed : allowedUsernames) {
				if (allowed.equalsIgnoreCase(username)) {
					return true;
				}
			}

			return false;
		}

		/**
		 * Whether the player with the given UUID may use the powers of an administrator
		 * on the server.
		 *
		 * <p>The list of the administrators names the accounts by their UUID. A name
		 * can be taken by another player - on a server in offline mode every player may
		 * use every name - so the name alone is not enough for an action that reaches
		 * the other players.</p>
		 *
		 * @param uuid the UUID of the player
		 * @return whether the player is an administrator
		 */
		public boolean isAdmin(java.util.UUID uuid) {
			return admins != null && admins.isAdmin(uuid);
		}

		/**
		 * Whether the player with the given name may use the powers of an administrator.
		 *
		 * <p>This is the weak way: the name can be taken by another player. It is only
		 * used when the list of the administrators names its members by name and not by
		 * their UUID - the server writes a warning into its log when it happens.</p>
		 *
		 * @param username the name of the player
		 * @return whether the player is an administrator
		 */
		public boolean isAdminByName(String username) {
			return admins != null && admins.isAdminByName(username);
		}

		/** The list of the administrators of the server. */
		public ServerAdmins admins() {
			return admins == null ? ServerAdmins.parse(null) : admins;
		}

		public BanEntry banFor(String username) {
			if (username == null) {
				return null;
			}

			for (BanEntry ban : bans) {
				if (ban.username() != null && ban.username().equalsIgnoreCase(username)) {
					return ban;
				}
			}

			return null;
		}
	}

	public static final Data DEFAULTS = new Data(
			"", 25565, "Secure Client",
			true, true, true, true, true, true, true,
			15, 300,
			false, "Die Nutzung wurde deaktiviert.", "permanent",
			false,
			List.of(), List.of(), List.of(), List.of(), List.of(),
			true,
			List.of(), List.of(), List.of(), List.of(),
			false,
			true,
			ServerAdmins.parse(null)
	);

	private ScConfig() {
	}

	/**
	 * Merges the raw repository files into a single configuration object. Every argument may be
	 * {@code null}, missing files simply fall back to the default values.
	 */
	public static Data merge(String mainJson, String allowlistJson, String allowedUsernamesJson,
			String disabledFunctionsJson, String bansJson) {
		return merge(mainJson, allowlistJson, allowedUsernamesJson, disabledFunctionsJson, bansJson, null);
	}

	/**
	 * Merges the raw repository files into a single configuration object. Every argument may be
	 * {@code null}, missing files simply fall back to the default values.
	 *
	 * @param adminsJson the file with the administrators of the server
	 */
	public static Data merge(String mainJson, String allowlistJson, String allowedUsernamesJson,
			String disabledFunctionsJson, String bansJson, String adminsJson) {
		JsonObject main = object(mainJson);
		JsonObject allow = object(allowlistJson);
		JsonObject functions = object(disabledFunctionsJson);
		JsonObject bans = object(bansJson);

		JsonObject server = sub(main, "server");
		JsonObject features = sub(main, "features");
		JsonObject deactivation = sub(main, "deactivation");

		// Die Allowlist wird gesondert betrachtet: nur wenn sie wirklich gelesen
		// wurde, ist eine leere Liste eine Positivliste, in der nichts erlaubt
		// ist. Ist sie nicht erreichbar, bleibt die Liste bedeutungslos - dann
		// darf keine Datei entfernt werden.
		boolean allowlistLoaded = parsedObject(allowlistJson) != null;

		String serverAddress = string(server, "address", string(main, "serverAddress", ""));
		int serverPort = integer(server, "port", integer(main, "serverPort", 25565));
		String serverLabel = string(server, "label", string(main, "serverLabel", "Secure Client"));

		boolean modCheck = bool(features, "modCheck", bool(main, "modCheck", true));
		boolean packCheck = bool(features, "resourcePackCheck", bool(main, "resourcePackCheck", true));
		boolean shaderCheck = bool(features, "shaderCheck", bool(main, "shaderCheck", true));
		boolean injectionCheck = bool(features, "injectionCheck", bool(main, "injectionCheck", true));
		boolean forceConfigs = bool(features, "forceConfigFiles", bool(main, "forceConfigFiles", true));
		boolean noriskFunctions = bool(features, "noriskFunctions", bool(main, "noriskFunctions", true));
		boolean requireMod = bool(features, "requireModOnServer", bool(main, "requireModOnServer", true));
		int kickTimeout = integer(features, "kickTimeoutSeconds", integer(main, "kickTimeoutSeconds", 15));
		int checkInterval = integer(features, "checkIntervalSeconds", integer(main, "checkIntervalSeconds", 300));

		boolean deactivated = bool(main, "deactivated", bool(deactivation, "deactivated", false));
		String deactivationReason = string(deactivation, "reason", string(main, "deactivationReason", "Die Nutzung wurde deaktiviert."));
		String deactivationDuration = string(deactivation, "duration", string(main, "deactivationDuration", "permanent"));

		boolean globalDeactivated = bool(bans, "deactivated",
				bool(main, "deactivated", bool(deactivation, "deactivated", false)));
		List<BanEntry> banEntries = bans(bans);

		return new Data(
				serverAddress,
				serverPort,
				serverLabel,
				modCheck,
				packCheck,
				shaderCheck,
				injectionCheck,
				forceConfigs,
				noriskFunctions,
				requireMod,
				Math.max(1, kickTimeout),
				Math.max(30, checkInterval),
				deactivated,
				deactivationReason,
				deactivationDuration,
				globalDeactivated,
				entries(allow, "mods"),
				entries(allow, "resourcePacks"),
				entries(allow, "shaders"),
				entries(allow, "agents"),
				strings(allow, "blockedKeywords"),
				bool(allow, "restoreMissingFiles", true),
			usernames(allowedUsernamesJson),
			functions(functions),
			banEntries,
			forcedConfigs(main),
			allowlistLoaded,
			bool(allow, "kickOnNotAllowedMod", true),
			ServerAdmins.parse(adminsJson)
		);
	}

	/**
	 * Parses a JSON object and reports whether the text was usable.
	 *
	 * <p>A missing text, an empty text and a text that is not a JSON object are all
	 * unusable. That difference matters for the allow list: an allow list that could not
	 * be read is not an allow list without entries - it is no allow list at all.</p>
	 *
	 * @param json the text
	 * @return the object, or {@code null} if the text could not be read
	 */
	private static JsonObject parsedObject(String json) {
		if (json == null || json.isBlank()) {
			return null;
		}

		try {
			JsonElement element = JsonParser.parseString(json);

			if (element.isJsonObject()) {
				return element.getAsJsonObject();
			}
		} catch (Exception e) {
			// Invalid JSON is treated like a missing file.
		}

		return null;
	}

	private static JsonObject object(String json) {
		if (json == null || json.isBlank()) {
			return new JsonObject();
		}

		try {
			JsonElement element = JsonParser.parseString(json);

			if (element.isJsonObject()) {
				return element.getAsJsonObject();
			}

			if (element.isJsonArray()) {
				JsonObject wrapper = new JsonObject();
				wrapper.add("entries", element);
				return wrapper;
			}
		} catch (Exception e) {
			// Invalid JSON is treated like a missing file.
		}

		return new JsonObject();
	}

	private static JsonObject sub(JsonObject parent, String key) {
		if (parent == null || !parent.has(key) || !parent.get(key).isJsonObject()) {
			return new JsonObject();
		}

		return parent.getAsJsonObject(key);
	}

	private static String string(JsonObject object, String key, String fallback) {
		if (object == null || !object.has(key)) {
			return fallback;
		}

		JsonElement element = object.get(key);

		if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
			return fallback;
		}

		String value = element.getAsString();
		return value.isBlank() ? fallback : value;
	}

	private static boolean bool(JsonObject object, String key, boolean fallback) {
		if (object == null || !object.has(key)) {
			return fallback;
		}

		JsonElement element = object.get(key);

		if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
			return fallback;
		}

		try {
			return element.getAsBoolean();
		} catch (Exception e) {
			return fallback;
		}
	}

	private static int integer(JsonObject object, String key, int fallback) {
		if (object == null || !object.has(key)) {
			return fallback;
		}

		JsonElement element = object.get(key);

		if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
			return fallback;
		}

		try {
			return element.getAsInt();
		} catch (Exception e) {
			return fallback;
		}
	}

	private static List<String> strings(JsonObject object, String key) {
		List<String> values = new ArrayList<>();

		if (object == null || !object.has(key)) {
			return values;
		}

		JsonElement element = object.get(key);

		if (element == null || !element.isJsonArray()) {
			return values;
		}

		for (JsonElement entry : element.getAsJsonArray()) {
			if (entry != null && entry.isJsonPrimitive()) {
				values.add(entry.getAsString());
			}
		}

		return values;
	}

	private static List<String> usernames(String json) {
		List<String> values = new ArrayList<>();

		if (json == null || json.isBlank()) {
			return values;
		}

		try {
			JsonElement element = JsonParser.parseString(json);

			if (element.isJsonArray()) {
				for (JsonElement entry : element.getAsJsonArray()) {
					if (entry != null && entry.isJsonPrimitive()) {
						// Ein Name aus der Datei wird von beiden Seiten her beschnitten -
						// sonst wuerde ein Name mit einem Leerzeichen am Ende nicht passen.
						values.add(entry.getAsString().trim());
					}
				}
			} else if (element.isJsonObject()) {
				JsonObject object = element.getAsJsonObject();
				JsonArray array = object.has("usernames") && object.get("usernames").isJsonArray()
						? object.getAsJsonArray("usernames")
						: null;

				if (array != null) {
					for (JsonElement entry : array) {
						if (entry != null && entry.isJsonPrimitive()) {
							values.add(entry.getAsString().trim());
						}
					}
				}
			}
		} catch (Exception e) {
			// ignore
		}

		return values;
	}

	private static List<String> functions(JsonObject object) {
		List<String> values = new ArrayList<>(strings(object, "functions"));
		values.addAll(strings(object, "disabledFunctions"));
		return values;
	}

	private static List<BanEntry> bans(JsonObject object) {
		List<BanEntry> entries = new ArrayList<>();

		if (object == null) {
			return entries;
		}

		JsonElement array = object.has("entries") ? object.get("entries") : object.get("bans");

		if (array == null || !array.isJsonArray()) {
			return entries;
		}

		for (JsonElement element : array.getAsJsonArray()) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}

			JsonObject entry = element.getAsJsonObject();
			String duration = string(entry, "duration", "permanent");
			boolean permanent = bool(entry, "permanent", "permanent".equalsIgnoreCase(duration));

			entries.add(new BanEntry(
					string(entry, "username", ""),
					string(entry, "reason", "Kein Grund angegeben."),
					duration,
					permanent
			));
		}

		return entries;
	}

	private static List<ForcedConfig> forcedConfigs(JsonObject object) {
		List<ForcedConfig> configs = new ArrayList<>();

		if (object == null || !object.has("forcedConfigFiles")) {
			return configs;
		}

		JsonElement element = object.get("forcedConfigFiles");

		if (element == null || !element.isJsonArray()) {
			return configs;
		}

		for (JsonElement entry : element.getAsJsonArray()) {
			if (entry == null || !entry.isJsonObject()) {
				continue;
			}

			JsonObject config = entry.getAsJsonObject();
			String path = string(config, "path", string(config, "file", ""));
			String target = string(config, "target", path);

			if (path.isBlank()) {
				continue;
			}

			configs.add(new ForcedConfig(path, target, string(config, "sha256", "")));
		}

		return configs;
	}

	private static List<AllowedEntry> entries(JsonObject object, String key) {		List<AllowedEntry> entries = new ArrayList<>();

		if (object == null || !object.has(key)) {
			return entries;
		}

		JsonElement array = object.get(key);

		if (array == null || !array.isJsonArray()) {
			return entries;
		}

		for (JsonElement element : array.getAsJsonArray()) {
			if (element == null || !element.isJsonObject()) {
				continue;
			}

			JsonObject entry = element.getAsJsonObject();
			entries.add(new AllowedEntry(
					string(entry, "name", ""),
					string(entry, "id", ""),
					string(entry, "modId", ""),
					string(entry, "sha256", ""),
					string(entry, "version", ""),
					string(entry, "file", ""),
					string(entry, "target", ""),
					string(entry, "url", ""),
					string(entry, "owner", OWNER_MODPACK),
					bool(entry, "versionFromJar", !string(entry, "version", "").isBlank()),
					bool(entry, "optional", false)
			));
		}

		return entries;
	}

	/** Normalises a function or feature name so that {@code Kill Aura}, {@code kill_aura} and {@code kill-aura} match. */
	public static String normalize(String value) {
		if (value == null) {
			return "";
		}

		StringBuilder builder = new StringBuilder(value.length());

		for (char c : value.toLowerCase(Locale.ROOT).toCharArray()) {
			if (Character.isLetterOrDigit(c)) {
				builder.append(c);
			}
		}

		return builder.toString();
	}
}
