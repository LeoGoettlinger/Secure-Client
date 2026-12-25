package com.samplecraft.secureclientadditions.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.samplecraft.secureclientadditions.AllowlistArtefacts;
import com.samplecraft.secureclientadditions.AllowlistWriter;
import com.samplecraft.secureclientadditions.OfficialPack;
import com.samplecraft.secureclientadditions.ArtefactAction;
import com.samplecraft.secureclientadditions.ArtefactOwner;
import com.samplecraft.secureclientadditions.ArtefactOwnership;
import com.samplecraft.secureclientadditions.FileBlocking;
import com.samplecraft.secureclientadditions.ModPackCompare;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.AdminSettings;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;

/**
 * The data that the admin menu shows.
 *
 * <p>The menu is meant for the administrator of the client: it shows what is installed,
 * where the files are and which links belong to the mod. Everything is read when the menu
 * is opened, so that the numbers are always the current ones.</p>
 */
public final class ScAdminData {
	/** A link of the menu. */
	public record Link(String name, String url) {
	}

	private final List<InstalledArtefacts.Artefact> mods;
	private final List<InstalledArtefacts.Artefact> instanceMods;
	private final ArtefactOwnership ownership;
	private final List<InstalledArtefacts.Artefact> resourcePacks;
	private final List<InstalledArtefacts.Artefact> shaders;
	private final List<InstalledArtefacts.Artefact> injections;
	private final Set<String> noriskpackFiles;
	private final ScConfig.Data config;
	private final AdminSettings settings;

	private ScAdminData(List<InstalledArtefacts.Artefact> mods,
			List<InstalledArtefacts.Artefact> instanceMods, ArtefactOwnership ownership,
			List<InstalledArtefacts.Artefact> resourcePacks, List<InstalledArtefacts.Artefact> shaders,
			List<InstalledArtefacts.Artefact> injections, Set<String> noriskpackFiles,
			ScConfig.Data config, AdminSettings settings) {
		this.mods = mods;
		this.instanceMods = instanceMods;
		this.ownership = ownership;
		this.resourcePacks = resourcePacks;
		this.shaders = shaders;
		this.injections = injections;
		this.noriskpackFiles = noriskpackFiles;
		this.config = config;
		this.settings = settings;
	}

	/**
	 * The empty data of the menu.
	 *
	 * <p>This is what the screen shows while the artefacts are read in the background.
	 * The numbers are zero and the lists are empty - nothing is invented.</p>
	 *
	 * @return the empty data
	 */
	public static ScAdminData empty() {
		return new ScAdminData(List.of(), List.of(), InstalledArtefacts.ownership(), List.of(),
				List.of(), List.of(), Set.of(), ScConfigService.get().config(),
				AdminSettings.get());
	}

	/**
	 * Reads the current state of the client.
	 *
	 * @return the data of the menu
	 */
	public static ScAdminData collect() {
		ArtefactOwnership ownership = InstalledArtefacts.ownership();

		return new ScAdminData(safe(InstalledArtefacts::mods),
				safe(InstalledArtefacts::instanceMods), ownership,
				safe(InstalledArtefacts::resourcePacks), safe(InstalledArtefacts::shaders),
				safe(InstalledArtefacts::injections), safeNoriskpack(),
				ScConfigService.get().config(), AdminSettings.get());
	}

	/** The file names of the {@code .noriskpack} in the game directory, if there is one. */
	private static Set<String> safeNoriskpack() {
		try {
			Set<String> files = InstalledArtefacts.noriskpackModFiles();

			return files == null ? Set.of() : files;
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("The .noriskpack could not be read: {}",
					t.toString());
			return Set.of();
		}
	}

	/** Reads a list of artefacts without ending the game in an error. */
	private static List<InstalledArtefacts.Artefact> safe(java.util.function.Supplier<List<InstalledArtefacts.Artefact>> source) {
		try {
			return source.get();
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("The installed artefacts could not be read: {}", t.toString());
			return List.of();
		}
	}

	/** The lines of the page "Übersicht". */
	public List<String> overview() {
		List<String> lines = new ArrayList<>();

		lines.add("Secure Client Additions " + SecureClientAdditions.version());
		lines.add("Minecraft " + clientVersion());
		lines.add("Java " + System.getProperty("java.version", "?"));
		lines.add("");
		lines.add("Konfiguration geladen: " + (ScConfigService.get().lastFetch() > 0 ? "ja" : "nein"));
		lines.add("Letzter Abruf: " + (ScConfigService.get().lastFetch() > 0
				? java.time.Instant.ofEpochMilli(ScConfigService.get().lastFetch()).toString()
				: "-"));
		lines.add("ModPack-Repository: " + ScConfigService.get().repository().baseUrl());
		lines.add("Ausgenommen von den Pruefungen: "
				+ (this.config.isAllowedUsername(username()) ? "ja" : "nein"));
		lines.add("Pruefungen auch fuer mich: " + (this.settings.checksForMe() ? "ja" : "nein"));
		lines.add("Nur melden, nichts sperren: " + (this.settings.dryRun() ? "ja" : "nein"));
		lines.add("");
		lines.add("Mods: " + this.mods.size()
				+ "  (Launcher " + count(ArtefactOwner.LAUNCHER)
				+ ", Spieler " + count(ArtefactOwner.PLAYER)
				+ ", ModPack " + count(ArtefactOwner.SECURE_CLIENT)
				+ ", Installation " + count(ArtefactOwner.INSTALLATION) + ")");
		lines.add("Resource Packs: " + this.resourcePacks.size());
		lines.add("Shader: " + this.shaders.size());
		lines.add("Injektionen: " + this.injections.size());
		lines.add("Gesperrte Dateien: " + blockedFiles().size());

		return lines;
	}

	/** The lines of the page "Daten". */
	public List<String> data() {
		List<String> lines = new ArrayList<>();

		lines.add("Spielverzeichnis: " + path(InstalledArtefacts.gameDirectory()));
		lines.add("Mods-Ordner des Loaders: " + path(InstalledArtefacts.modsDirectory()));
		lines.add("Mods-Ordner des Spiels: " + path(InstalledArtefacts.gameDirectory().resolve("mods")));
		lines.add("Konfiguration der Mod: " + path(AdminSettings.defaultFile()));
		lines.add("Log des Spiels: " + path(InstalledArtefacts.gameDirectory().resolve("logs")));
		lines.add("Cache der Mod: " + path(InstalledArtefacts.gameDirectory()
				.resolve("secure-client-additions").resolve("cache")));
		lines.add("");

		for (InstalledArtefacts.Artefact mod : this.mods) {
			lines.add("- " + mod.name() + " (" + mod.id() + ") " + mod.version()
					+ "  [" + ownerOf(mod) + ", Allowlist: " + allowlistOwner(mod) + "]");
		}

		return lines;
	}

	/**
	 * What the allow list says about a mod.
	 *
	 * <p>That is not the same as the place the file lies in: the official launcher puts the
	 * mods of the official pack into its mod cache - and the mods that the player installs
	 * with the built-in mod downloader into the very same cache. Only the allow list knows
	 * which of the two a mod is.</p>
	 *
	 * @param artefact the mod in question
	 * @return what the allow list says about the mod
	 */
	public String allowlistOwner(InstalledArtefacts.Artefact artefact) {
		ScConfig.AllowedEntry entry = ArtefactChecker.findEntry(this.config.allowedMods(), artefact);

		if (entry == null) {
			return "nicht erlaubt";
		}

		if (entry.isLauncherOwned()) {
			return "Launcher";
		}

		if (entry.isPlayerOwned()) {
			return "Spieler";
		}

		return "ModPack";
	}

	/** The links of the page "Links". */
	public List<Link> links() {
		List<Link> links = new ArrayList<>();

		links.add(new Link("Secure Client (dieses Repository)",
				"https://github.com/LeoGoettlinger/Secure-Client"));
		links.add(new Link("SC-ModPack (ModPack-Repository)",
				"https://github.com/LeoGoettlinger/SC-ModPack"));
		links.add(new Link("Secure Client Additions (Website)",
				"https://github.com/LeoGoettlinger/Secure-Client-Additions-WEB"));
		links.add(new Link("NoRisk Client (Launcher)",
				"https://github.com/NoRiskClient/noriskclient-launcher"));
		links.add(new Link("NoRisk Client (Server-API)",
				"https://github.com/NoRiskClient/Ultris"));

		return links;
	}

	/** The files that were blocked, with the path they would get back. */
	public List<Path> blockedFiles() {
		List<Path> files = new ArrayList<>();
		Path folder = InstalledArtefacts.gameDirectory().resolve("mods");

		if (!Files.isDirectory(folder)) {
			return files;
		}

		try (var stream = Files.list(folder)) {
			for (Path file : stream.toList()) {
				if (FileBlocking.isBlocked(file)) {
					files.add(file);
				}
			}
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("The blocked files could not be read: {}", e.toString());
		}

		return files;
	}

	/** The owner of a mod. */
	public ArtefactOwner ownerOf(InstalledArtefacts.Artefact artefact) {
		return this.ownership.ownerOf(artefact.file());
	}

	/** How many mods belong to the given owner. */
	public int count(ArtefactOwner owner) {
		int count = 0;

		for (InstalledArtefacts.Artefact artefact : this.mods) {
			if (ownerOf(artefact) == owner) {
				count++;
			}
		}

		return count;
	}

	/** The mods that are loaded. */
	public List<InstalledArtefacts.Artefact> mods() {
		return this.mods;
	}

	/**
	 * The mods that are loaded, in the form the comparison needs.
	 *
	 * <p>Whether a mod is an official mod of the launcher is decided by the allow list and
	 * not by the path of the file. The official launcher puts the mods of the official pack
	 * into its own mod cache - and it puts the mods that the player installs with the
	 * built-in mod downloader into the very same cache. Only the allow list knows which of
	 * the two a mod is: an official mod is named there with the owner {@code launcher}.</p>
	 *
	 * <p>The list also carries the jars of the instance that the loader did not load
	 * ({@code loaded() == false}): the comparison judges only the running mods, the
	 * draft writes the whole instance down.</p>
	 *
	 * <p>The owner of the path says something else: it says who delivers the file. A file
	 * of the mod cache of the launcher comes from the launcher, a file in the mods folder
	 * of the instance is the own mod of the administrator - the launcher delivers it out of
	 * the {@code .noriskpack}. That is the difference that decides whether a mod gets an
	 * entry in the allow list at all.</p>
	 *
	 * @return the loaded mods
	 */
	public List<ModPackCompare.LoadedMod> loadedMods() {
		List<ModPackCompare.LoadedMod> mods = new ArrayList<>();
		Map<String, Boolean> seen = new LinkedHashMap<>();

		for (InstalledArtefacts.Artefact artefact : this.mods) {
			ScConfig.AllowedEntry entry = ArtefactChecker.findEntry(this.config.allowedMods(), artefact);
			seen.put(keyOf(artefact), Boolean.TRUE);

			mods.add(loadedMod(artefact, entry, true));
		}

		// Die JARs der Instanz, die der Loader nicht geladen hat: sie gehoeren zur
		// Instanz und damit in den Entwurf - die Pruefung oben ("Geladene Mods")
		// sieht nur die laufenden. Gemischt wird ueber den Pfad der Datei, damit
		// eine geladene Mod nicht zweimal steht.
		for (InstalledArtefacts.Artefact artefact : this.instanceMods) {
			if (seen.containsKey(keyOf(artefact))) {
				continue;
			}

			seen.put(keyOf(artefact), Boolean.TRUE);
			ScConfig.AllowedEntry entry = ArtefactChecker.findEntry(this.config.allowedMods(), artefact);

			mods.add(loadedMod(artefact, entry, false));
		}

		return mods;
	}

	/** The key that tells the loaded mod and its jar in the instance apart. */
	private static String keyOf(InstalledArtefacts.Artefact artefact) {
		if (artefact.file() != null) {
			return artefact.file().toAbsolutePath().normalize().toString()
					.toLowerCase(Locale.ROOT);
		}

		String id = artefact.id() == null ? "" : artefact.id().toLowerCase(Locale.ROOT);
		String name = artefact.name() == null ? "" : artefact.name().toLowerCase(Locale.ROOT);

		return "ohne-datei:" + id + ":" + name;
	}

	/** One artefact of the instance as a loaded mod - or as a jar that is not loaded. */
	private ModPackCompare.LoadedMod loadedMod(InstalledArtefacts.Artefact artefact,
			ScConfig.AllowedEntry entry, boolean loaded) {
		return new ModPackCompare.LoadedMod(
				artefact.id(),
				artefact.name(),
				artefact.version(),
				artefact.sha256(),
				artefact.fileName(),
				entry != null && entry.isLauncherOwned(),
				InstalledArtefacts.isPlayerModFile(artefact.file()),
				this.ownership.ownerOf(artefact.file()),
				loaded);
	}

	/**
	 * The resolved mods of the official pack for this game - loaded once, then kept.
	 *
	 * <p>The draft of the allow list is written against the pack that the launcher
	 * delivers: a mod of the official pack gets the address of the pack instead of
	 * the hash of this one instance. Without a network the list is empty, and the
	 * mods of the pack stay pinned entries - the draft must come out either way.</p>
	 *
	 * @return the resolved mods of the official pack
	 */
	public List<OfficialPack.Entry> officialPack() {
		try {
			return OfficialPack.fetch(clientVersion(), OfficialPack.DEFAULT_LOADER);
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("The official pack could not be resolved: {}",
					t.toString());
			return List.of();
		}
	}

	/** The file names that the {@code .noriskpack} in the game directory names. */
	public Set<String> noriskpackModFiles() {
		return this.noriskpackFiles == null ? Set.of() : this.noriskpackFiles;
	}

	/**
	 * The comparison of the loaded mods with the allow list of the mod pack.
	 *
	 * @return the comparison
	 */
	public ModPackCompare.Report modPackReport() {
		return ModPackCompare.compare(loadedMods(), this.config.allowedMods(),
				this.config.blockedKeywords());
	}

	/**
	 * The allow list entries of the loaded mods, as the text of a JSON file.
	 *
	 * @return the text
	 */
	public String allowlistDraft() {
		return AllowlistWriter.toJson(
				AllowlistWriter.entries(loadedMods(), this.config.allowedMods(), noriskpackModFiles(),
					officialPack()));
	}

	/**
	 * The entries of the resource packs for the allow list.
	 *
	 * @return the entries
	 */
	public List<AllowlistArtefacts.Entry> allowlistDraftResourcePacks() {
		return AllowlistArtefacts.resourcePacks(resourcePackFiles(), this.config.allowedResourcePacks());
	}

	/**
	 * The entries of the shaders for the allow list.
	 *
	 * @return the entries
	 */
	public List<AllowlistArtefacts.Entry> allowlistDraftShaders() {
		return AllowlistArtefacts.shaders(shaderFiles(), this.config.allowedShaders());
	}

	/**
	 * The entries of the injections for the allow list.
	 *
	 * @return the entries
	 */
	public List<AllowlistArtefacts.Entry> allowlistDraftAgents() {
		return AllowlistArtefacts.agents(agentFiles(), this.config.allowedAgents());
	}

	/** The resource packs of the player, as files for the allow list. */
	private List<AllowlistArtefacts.File> resourcePackFiles() {
		return files(this.resourcePacks);
	}

	/** The shaders of the player, as files for the allow list. */
	private List<AllowlistArtefacts.File> shaderFiles() {
		return files(this.shaders);
	}

	/** The injections of the player, as files for the allow list. */
	private List<AllowlistArtefacts.File> agentFiles() {
		return files(this.injections);
	}

	/** The artefacts of the player, as files for the allow list. */
	private static List<AllowlistArtefacts.File> files(List<InstalledArtefacts.Artefact> artefacts) {
		List<AllowlistArtefacts.File> files = new ArrayList<>();

		for (InstalledArtefacts.Artefact artefact : artefacts == null
				? List.<InstalledArtefacts.Artefact>of() : artefacts) {
			files.add(new AllowlistArtefacts.File(artefact.name(), artefact.sha256(),
					artefact.fileName()));
		}

		return files;
	}

	/**
	 * The hints for the entries that the draft adds.
	 *
	 * <p>They say what the administrator still has to do: the address of a mod of the
	 * official pack comes from the official pack, and the jar of an own mod of the
	 * administrator belongs into the {@code .noriskpack} and not into the repository of
	 * the mod pack.</p>
	 *
	 * @return the hints
	 */
	public List<String> allowlistDraftHints() {
		List<String> hints = new ArrayList<>();

		for (AllowlistWriter.Entry entry : AllowlistWriter.newEntries(loadedMods(),
				this.config.allowedMods(), noriskpackModFiles(), officialPack())) {
			String hint = entry.hint();

			if (hint.isEmpty()) {
				continue;
			}

			hints.add(entry.name() + ": " + hint);
		}

		return hints;
	}

	/**
	 * The mods of the instance that the draft does not write into the allow list.
	 *
	 * <p>Those are the mods that cannot be pinned: the mod itself, a mod without a
	 * file or without a hash, a mod without an id, and the mods of the installation.
	 * Everything else stands in the draft - the mods of the launcher cache that the
	 * allow list does not name yet as pinned launcher entries that are not finished,
	 * and the jars that are not loaded with the hint that they do not run.</p>
	 *
	 * @return the mods that were not written down
	 */
	public List<AllowlistWriter.Skipped> allowlistDraftSkipped() {
		return AllowlistWriter.skipped(loadedMods(), this.config.allowedMods(), noriskpackModFiles(),
				officialPack());
	}

	/**
	 * The resource packs, shaders and injections that are present in the instance but
	 * are not written into the draft - the ones that cannot be pinned.
	 *
	 * @return the artefacts that were not written down, with the kind in the name
	 */
	public List<AllowlistArtefacts.Skipped> allowlistDraftSkippedArtefacts() {
		List<AllowlistArtefacts.Skipped> skipped = new ArrayList<>();

		addSkipped(skipped, "Resource Pack", resourcePackFiles(), this.config.allowedResourcePacks());
		addSkipped(skipped, "Shader", shaderFiles(), this.config.allowedShaders());
		addSkipped(skipped, "Injection", agentFiles(), this.config.allowedAgents());

		return skipped;
	}

	/** Adds the files of one list that stay out of the draft. */
	private static void addSkipped(List<AllowlistArtefacts.Skipped> skipped, String kind,
			List<AllowlistArtefacts.File> files, List<ScConfig.AllowedEntry> allowList) {
		for (AllowlistArtefacts.Skipped file : AllowlistArtefacts.skipped(files, allowList)) {
			skipped.add(new AllowlistArtefacts.Skipped(kind + ": " + file.name(), file.reason()));
		}
	}

	/**
	 * The allow list of the mod pack, as it was read.
	 *
	 * <p>The draft is built from this text: the four lists are replaced, everything
	 * else stays as it is. Without the text the draft would only carry the four lists
	 * - and a paste into the repository would throw away the settings of the mod
	 * pack.</p>
	 *
	 * @return the text of the file, or an empty text when it was not read
	 */
	public String allowlistText() {
		String text = ScConfigService.get().allowlistText();

		return text == null ? "" : text;
	}

	/**
	 * Whether the allow list of the mod pack was really read.
	 *
	 * <p>This is important for the draft: the draft is built from the allow list that
	 * the client has. If the client could not read the allow list - the repository was
	 * not reachable, or the file is broken - then the draft would only have the files
	 * of the player. Pasting that into the repository would throw away every entry of
	 * the mod pack.</p>
	 *
	 * @return whether the allow list was read
	 */
	public boolean allowlistLoaded() {
		return this.config != null && this.config.allowlistLoaded();
	}

	/**
	 * The number of entries that the draft adds to the allow list.
	 *
	 * @return the number of new entries
	 */
	public int allowlistDraftNewCount() {
		return AllowlistWriter.newEntries(loadedMods(), this.config.allowedMods(),
				noriskpackModFiles(), officialPack()).size();
	}

	/**
	 * The file the draft of the allow list is written to.
	 *
	 * <p>The draft stands in the folder of the mod itself - it belongs to the game of the
	 * player and to nothing else.</p>
	 *
	 * @return the path of the draft
	 */
	public static Path allowlistDraftFile() {
		return InstalledArtefacts.gameDirectory()
				.resolve("secure-client-additions")
				.resolve("allowlist-entwurf.json");
	}

	/** The resource packs of the player. */
	public List<InstalledArtefacts.Artefact> resourcePacks() {
		return this.resourcePacks;
	}

	/** The shaders of the player. */
	public List<InstalledArtefacts.Artefact> shaders() {
		return this.shaders;
	}

	/** The injections that were found. */
	public List<InstalledArtefacts.Artefact> injections() {
		return this.injections;
	}

	/** The settings of the administrator. */
	public AdminSettings settings() {
		return this.settings;
	}

	/** The configuration of the mod pack. */
	public ScConfig.Data config() {
		return this.config;
	}

	/** The name of the player. */
	public static String username() {
		try {
			return net.minecraft.client.Minecraft.getInstance().getGameProfile().name();
		} catch (Exception e) {
			return "";
		}
	}

	/** The version of the game. */
	public static String clientVersion() {
		try {
			return net.minecraft.SharedConstants.getCurrentVersion().name();
		} catch (Throwable t) {
			return "unknown";
		}
	}

	/** A path as text. */
	private static String path(Path path) {
		return path == null ? "-" : path.toString();
	}

	/** The action that was taken with a file - used by the report. */
	public static String actionOf(ArtefactAction action) {
		return action == null ? "" : action.name();
	}
}
