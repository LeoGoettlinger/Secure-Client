package com.samplecraft.secureclientadditions;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.samplecraft.secureclientadditions.config.ModPackRepository;

/**
 * Resolves the mods of an official NoRisk pack - the same resolution the script
 * {@code scripts/generate_allowlist.py} does, inside the running game.
 *
 * <p>The in-game generator of the allow list meets mods in the cache of the launcher
 * that the allow list does not name yet. Two of the three things such a mod can be
 * are decided by the official pack: a mod of the official pack has its address there,
 * and only there. This class loads the pack that the game is running - for the
 * Minecraft version and the loader of the game - and turns every mod of it into the
 * entry the allow list uses for it: the id of the pack, the address, and the file
 * name the launcher delivers.</p>
 *
 * <p>The resolution is the one of the launcher, copied from the script: the parent
 * packs come first, later parents overwrite earlier ones, the mods of the pack itself
 * overwrite the inherited ones, and the excluded mods are removed last. The address
 * of a mod is built from its source - a direct address, a Maven repository or
 * Modrinth.</p>
 *
 * <p>Everything here fails quietly: without a network, without a pack, or without a
 * build for this Minecraft version the result is empty, and the generator falls back
 * to the pinned entry from the instance. A lookup that cannot be done must never
 * block the game or the draft.</p>
 *
 * <p>The class is pure where it parses: {@link #resolve(String, Map, String, String, String)}
 * takes the texts of the pack files and can therefore be tested without a network.</p>
 */
public final class OfficialPack {
	/** The address of the official NoRisk configurations. */
	public static final String CONFIGS_URL = "https://raw.githubusercontent.com/NoRiskClient/nrc-configs/main";

	/** The system property that points the lookup at another configuration repository. */
	public static final String PROPERTY_CONFIGS_URL = "secureclientadditions.noriskConfigsUrl";

	/** The production pack of the official launcher. */
	public static final String DEFAULT_PACK = "norisk-prod";

	/** The loader of this client. */
	public static final String DEFAULT_LOADER = "fabric";

	/** The Maven address of Modrinth, as the script builds it. */
	private static final String MODRINTH_MAVEN_URL = "https://api.modrinth.com/maven";

	/** The result of the last successful lookup, kept for the rest of the game. */
	private static volatile String cachedKey = "";

	/** The result of the last successful lookup. */
	private static volatile List<Entry> cached = List.of();

	private OfficialPack() {
	}

	/**
	 * One mod of an official pack, resolved for one Minecraft version and one loader.
	 *
	 * @param id the id that the pack uses for the mod
	 * @param name the display name that the pack uses for the mod
	 * @param url the address the launcher downloads the mod from
	 * @param target the name of the file the launcher delivers
	 */
	public record Entry(String id, String name, String url, String target) {
	}

	/**
	 * Resolves the mods of one pack for one Minecraft version and one loader.
	 *
	 * @param repositoriesJson the text of {@code repositories.json}, may be empty
	 * @param packJsonById the texts of the pack files, by the id of the pack
	 * @param packId the pack to resolve
	 * @param minecraft the Minecraft version, for example {@code 26.3}
	 * @param loader the loader, for example {@code fabric}
	 * @return the resolved mods, in the order of the pack
	 */
	public static List<Entry> resolve(String repositoriesJson, Map<String, String> packJsonById,
			String packId, String minecraft, String loader) {
		if (packJsonById == null || packJsonById.isEmpty() || packId == null || packId.isBlank()
				|| minecraft == null || minecraft.isBlank() || loader == null || loader.isBlank()) {
			return List.of();
		}

		Map<String, String> repositories = repositories(repositoriesJson);
		Map<String, JsonObject> mods = resolveMods(packJsonById, packId, new LinkedHashSet<>());
		Set<String> excluded = new LinkedHashSet<>();

		collectExcluded(packJsonById, packId, excluded);

		for (String excludedMod : excluded) {
			mods.remove(excludedMod);
		}
		List<Entry> entries = new ArrayList<>();

		for (JsonObject mod : mods.values()) {
			JsonObject compatibility = objectOf(mod, "compatibility");
			JsonObject target = compatibility == null ? null
					: objectOf(objectOf(compatibility, minecraft), loader);

			if (target == null) {
				// Kein Build fuer diese Spielversion und diesen Loader.
				continue;
			}

			JsonObject source = objectOf(target, "source");

			if (source == null) {
				source = objectOf(mod, "source");
			}

			String[] download = download(source, target, repositories);

			if (download == null) {
				continue;
			}

			String id = stringOf(mod, "id");
			String name = stringOf(mod, "displayName");

			entries.add(new Entry(id, name.isBlank() ? id : name, download[0], download[1]));
		}

		return List.copyOf(entries);
	}

	/**
	 * The mods of one pack with their inheritance, as the launcher sees them.
	 *
	 * @param packJsonById the texts of the pack files, by the id of the pack
	 * @param packId the pack to resolve
	 * @param visited the packs on the way down, against a pack that inherits itself
	 * @return the mods by their id, in the order the launcher applies them
	 */
	private static Map<String, JsonObject> resolveMods(Map<String, String> packJsonById,
			String packId, Set<String> visited) {
		Map<String, JsonObject> resolved = new LinkedHashMap<>();

		if (packId == null || !visited.add(packId)) {
			return resolved;
		}

		JsonObject pack = parseObject(packJsonById.get(packId));

		if (pack == null) {
			return resolved;
		}

		for (String parent : stringsOf(pack, "inheritsFrom")) {
			// Spaetere Eltern ueberschreiben fruehere.
			resolved.putAll(resolveMods(packJsonById, parent, visited));
		}

		for (JsonObject mod : objectsOf(pack, "mods")) {
			String id = stringOf(mod, "id");

			if (!id.isBlank()) {
				resolved.put(id, mod);
			}
		}

		// No exclusion here: an exclusion in one parent pack applies to the whole
		// tree, even to a mod another parent brings in. The exclusions are applied
		// once, at the end (see {@link #collectExcluded}).
		return resolved;
	}

	/**
	 * The mod ids that a pack excludes over its whole inheritance tree.
	 *
	 * <p>An exclusion in one parent pack applies to the whole tree - even to a mod a
	 * sibling pack brings in. That is why the exclusions are applied once, at the end
	 * of the whole tree, and not inside one parent.</p>
	 *
	 * @param packJsonById the texts of the pack files, by the id of the pack
	 * @param packId the pack to collect the exclusions of
	 * @param excluded the collected exclusions
	 */
	private static void collectExcluded(Map<String, String> packJsonById, String packId,
			Set<String> excluded) {
		collectExcluded(packJsonById, packId, excluded, new LinkedHashSet<>());
	}

	/**
	 * The exclusions of one pack and of its parents, collected once per pack.
	 *
	 * @param packJsonById the texts of the pack files, by the id of the pack
	 * @param packId the pack to collect the exclusions of
	 * @param excluded the collected exclusions
	 * @param visited the packs already seen, against a pack tree that loops
	 */
	private static void collectExcluded(Map<String, String> packJsonById, String packId,
			Set<String> excluded, Set<String> visited) {
		if (packId == null || !visited.add(packId)) {
			return;
		}

		JsonObject pack = parseObject(packJsonById.get(packId));

		if (pack == null) {
			return;
		}

		excluded.addAll(stringsOf(pack, "excludeMods"));

		for (String parent : stringsOf(pack, "inheritsFrom")) {
			collectExcluded(packJsonById, parent, excluded, visited);
		}
	}

	/**
	 * The download address and the file name of one mod, from its source.
	 *
	 * @param source the source object of the mod or of its build
	 * @param target the build for this Minecraft version and loader
	 * @param repositories the Maven repositories of the configuration
	 * @return the address and the file name, or {@code null} when the source cannot be resolved
	 */
	private static String[] download(JsonObject source, JsonObject target,
			Map<String, String> repositories) {
		if (source == null || target == null) {
			return null;
		}

		String kind = stringOf(source, "type");
		String identifier = stringOf(target, "identifier");
		String filename = stringOf(target, "filename");

		if ("url".equals(kind)) {
			// Bei einer direkten Adresse steht sie selbst im Feld identifier.
			return filename.isBlank() ? null : new String[] { identifier, filename };
		}

		if ("maven".equals(kind)) {
			String repository = repositories.get(stringOf(source, "repositoryRef"));

			if (repository == null) {
				return null;
			}

			String artifact = stringOf(source, "artifactId");
			String file = filename.isBlank() ? artifact + "-" + identifier + ".jar" : filename;

			return new String[] { mavenUrl(repository, stringOf(source, "groupId"), artifact,
					identifier, file), file };
		}

		if ("modrinth".equals(kind)) {
			String slug = stringOf(source, "projectSlug");
			String file = filename.isBlank() ? slug + "-" + identifier + ".jar" : filename;

			return new String[] { mavenUrl(MODRINTH_MAVEN_URL, "maven.modrinth", slug, identifier,
					file), file };
		}

		return null;
	}

	/** Builds the address of a file in a Maven repository, as the launcher does. */
	private static String mavenUrl(String repository, String groupId, String artifactId,
			String version, String filename) {
		String base = repository == null ? "" : repository.replaceAll("/+$", "");
		String group = groupId == null ? "" : groupId.replace(".", "/");

		return base + "/" + group + "/" + artifactId + "/" + version + "/" + filename;
	}

	/** The Maven repositories of the configuration, by their reference. */
	private static Map<String, String> repositories(String json) {
		Map<String, String> repositories = new HashMap<>();
		JsonObject object = parseObject(json);

		if (object == null) {
			return repositories;
		}

		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			if (entry.getValue() != null && entry.getValue().isJsonPrimitive()) {
				repositories.put(entry.getKey(), entry.getValue().getAsString());
			}
		}

		return repositories;
	}

	/**
	 * Loads the official pack for this Minecraft version and loader from the
	 * configuration repository of NoRisk - once per game, and only when it is asked for.
	 *
	 * <p>A result that could not be loaded is not kept: the next opening of the admin
	 * menu tries again, because a network that was down at the start is often back.</p>
	 *
	 * @param minecraft the Minecraft version of the game
	 * @param loader the loader of the game
	 * @return the resolved mods of the pack, empty when the lookup fails
	 */
	public static List<Entry> fetch(String minecraft, String loader) {
		String configs = configsUrl();
		String key = configs + "|" + minecraft + "|" + loader;

		if (key.equals(cachedKey) && !cached.isEmpty()) {
			return cached;
		}

		if (ModPackRepository.downloadsDisabled()) {
			return List.of();
		}

		HttpClient http = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(5))
				.followRedirects(HttpClient.Redirect.NORMAL)
				.build();

		Optional<String> repositories = fetchText(http, configs + "/repositories.json");
		Map<String, String> packs = new HashMap<>();
		Set<String> wanted = new LinkedHashSet<>();
		wanted.add(DEFAULT_PACK);

		// Die Elternpacks kommen erst dazu, wenn ein Pack sie nennt - sie werden
		// beim Laden entdeckt und in dieselbe Runde mitgenommen.
		for (int round = 0; round < 8; round++) {
			Set<String> missing = new LinkedHashSet<>(wanted);
			missing.removeAll(packs.keySet());

			if (missing.isEmpty()) {
				break;
			}

			for (String packId : missing) {
				Optional<String> text = fetchText(http, configs + "/packs/" + packId + ".json");

				if (text.isEmpty()) {
					continue;
				}

				packs.put(packId, text.get());
				JsonObject pack = parseObject(text.get());

				if (pack != null) {
					wanted.addAll(stringsOf(pack, "inheritsFrom"));
				}
			}
		}

		List<Entry> resolved = resolve(repositories.orElse(""), packs, DEFAULT_PACK, minecraft, loader);

		if (!resolved.isEmpty()) {
			cachedKey = key;
			cached = resolved;
			SecureClientAdditions.LOGGER.info(
					"The official pack {} was resolved for {}/{}: {} mods",
					DEFAULT_PACK, minecraft, loader, resolved.size());
		}

		return resolved;
	}

	/** The base address of the official configurations. */
	private static String configsUrl() {
		String property = System.getProperty(PROPERTY_CONFIGS_URL);

		if (property != null && !property.isBlank()) {
			return property.trim().replaceAll("/+$", "");
		}

		return CONFIGS_URL;
	}

	/** Downloads one text file, or nothing when it cannot be reached. */
	private static Optional<String> fetchText(HttpClient http, String url) {
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(url))
					.timeout(Duration.ofSeconds(10))
					.header("User-Agent", "SecureClientAdditions/" + SecureClientAdditions.version())
					.GET()
					.build();

			HttpResponse<String> response = http.send(request,
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

			if (response.statusCode() == 200 && response.body() != null) {
				return Optional.of(response.body());
			}

			SecureClientAdditions.LOGGER.warn("The official pack answered {} for {}",
					response.statusCode(), url);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			SecureClientAdditions.LOGGER.warn("The download of {} was interrupted", url);
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("Could not download {}: {}", url, e.toString());
		}

		return Optional.empty();
	}

	/** Reads a JSON text as an object, or {@code null} when it is not one. */
	private static JsonObject parseObject(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}

		try {
			JsonElement parsed = JsonParser.parseString(text);

			return parsed != null && parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
		} catch (Exception e) {
			return null;
		}
	}

	/** One field of an object as a text - an empty text when it has none. */
	private static String stringOf(JsonObject object, String field) {
		if (object == null || !object.has(field)) {
			return "";
		}

		JsonElement value = object.get(field);

		return value == null || value.isJsonNull() || !value.isJsonPrimitive() ? ""
				: value.getAsString();
	}

	/** One field of an object as an object - {@code null} when it has none. */
	private static JsonObject objectOf(JsonObject object, String field) {
		if (object == null || !object.has(field)) {
			return null;
		}

		JsonElement value = object.get(field);

		return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
	}

	/** One field of an object as a list of texts. */
	private static List<String> stringsOf(JsonObject object, String field) {
		List<String> values = new ArrayList<>();

		if (object == null || !object.has(field) || !object.get(field).isJsonArray()) {
			return values;
		}

		JsonArray array = object.getAsJsonArray(field);

		for (JsonElement element : array) {
			if (element != null && element.isJsonPrimitive()) {
				values.add(element.getAsString());
			}
		}

		return values;
	}

	/** One field of an object as a list of objects. */
	private static List<JsonObject> objectsOf(JsonObject object, String field) {
		List<JsonObject> values = new ArrayList<>();

		if (object == null || !object.has(field) || !object.get(field).isJsonArray()) {
			return values;
		}

		JsonArray array = object.getAsJsonArray(field);

		for (JsonElement element : array) {
			if (element != null && element.isJsonObject()) {
				values.add(element.getAsJsonObject());
			}
		}

		return values;
	}
}
