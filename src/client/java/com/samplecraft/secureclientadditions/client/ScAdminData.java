package com.samplecraft.secureclientadditions.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.samplecraft.secureclientadditions.AllowlistWriter;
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
	private final ArtefactOwnership ownership;
	private final List<InstalledArtefacts.Artefact> resourcePacks;
	private final List<InstalledArtefacts.Artefact> shaders;
	private final List<InstalledArtefacts.Artefact> injections;
	private final ScConfig.Data config;
	private final AdminSettings settings;

	private ScAdminData(List<InstalledArtefacts.Artefact> mods, ArtefactOwnership ownership,
			List<InstalledArtefacts.Artefact> resourcePacks, List<InstalledArtefacts.Artefact> shaders,
			List<InstalledArtefacts.Artefact> injections, ScConfig.Data config, AdminSettings settings) {
		this.mods = mods;
		this.ownership = ownership;
		this.resourcePacks = resourcePacks;
		this.shaders = shaders;
		this.injections = injections;
		this.config = config;
		this.settings = settings;
	}

	/**
	 * Reads the current state of the client.
	 *
	 * @return the data of the menu
	 */
	public static ScAdminData collect() {
		ArtefactOwnership ownership = InstalledArtefacts.ownership();

		return new ScAdminData(safe(InstalledArtefacts::mods), ownership,
				safe(InstalledArtefacts::resourcePacks), safe(InstalledArtefacts::shaders),
				safe(InstalledArtefacts::injections), ScConfigService.get().config(),
				AdminSettings.get());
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
					+ "  [" + ownerOf(mod) + "]");
		}

		return lines;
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
	 * <p>The owner comes from the path of the file: a mod in the cache of the launcher
	 * belongs to the launcher, a mod in the mods folder of the instance belongs to the
	 * player. That is the difference that decides whether a new entry of the allow list
	 * gets a hash or not.</p>
	 *
	 * @return the loaded mods
	 */
	public List<ModPackCompare.LoadedMod> loadedMods() {
		List<ModPackCompare.LoadedMod> mods = new ArrayList<>();

		for (InstalledArtefacts.Artefact artefact : this.mods) {
			mods.add(new ModPackCompare.LoadedMod(
					artefact.id(),
					artefact.name(),
					artefact.version(),
					artefact.sha256(),
					artefact.fileName(),
					this.ownership.ownerOf(artefact.file()) == ArtefactOwner.LAUNCHER,
					InstalledArtefacts.isPlayerModFile(artefact.file())));
		}

		return mods;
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
				AllowlistWriter.entries(loadedMods(), this.config.allowedMods()));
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
