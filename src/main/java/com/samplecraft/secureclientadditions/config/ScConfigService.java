package com.samplecraft.secureclientadditions.config;

import java.util.concurrent.CompletableFuture;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

/**
 * Central access point for the configuration that is stored in the external mod pack repository.
 *
 * <p>The configuration is fetched asynchronously so that neither the client nor the server is
 * blocked while the repository is contacted. Until the first fetch finished the defaults are used,
 * which keeps the game playable even when the repository cannot be reached.</p>
 */
public final class ScConfigService {
	private static final ScConfigService INSTANCE = new ScConfigService();

	private final ModPackRepository repository;
	private volatile ScConfig.Data config = ScConfig.DEFAULTS;
	private volatile long lastFetch;
	private volatile boolean loaded;

	/**
	 * The allow list of the mod pack, as it was read.
	 *
	 * <p>The text is needed for the draft of the allow list: the draft replaces the
	 * four lists of this file and keeps everything else - the comment of the file, the
	 * block list and the settings of the mod pack. Those cannot be rebuilt from the
	 * parsed lists.</p>
	 */
	private volatile String allowlistText;

	private ScConfigService() {
		this.repository = new ModPackRepository();
	}

	public static ScConfigService get() {
		return INSTANCE;
	}

	public ModPackRepository repository() {
		return repository;
	}

	public ScConfig.Data config() {
		return config;
	}

	public long lastFetch() {
		return lastFetch;
	}

	/**
	 * The allow list of the mod pack, as it was read.
	 *
	 * @return the text of the file, or {@code null} when it was not read
	 */
	public String allowlistText() {
		return allowlistText;
	}

	/**
	 * Whether the configuration was really read from the repository.
	 *
	 * <p>A fetch that failed leaves the standard values in place. Those are not the
	 * configuration of the administrator: an empty allow list means for the mods, the
	 * resource packs and the shaders that nothing is checked at all - otherwise a
	 * repository that cannot be reached would take every mod away. The injections are
	 * checked anyway, because an agent is a serious threat and an empty list of agents
	 * means that no agent is allowed.</p>
	 *
	 * @return whether the configuration was read
	 */
	public boolean loaded() {
		return loaded;
	}

	/** Starts a refresh in the background. */
	public CompletableFuture<ScConfig.Data> refreshAsync() {
		return CompletableFuture.supplyAsync(this::refreshBlocking);
	}

	/** Fetches all configuration files of the repository. */
	public ScConfig.Data refreshBlocking() {
		try {
			String main = repository.fetchText(ModPackRepository.MAIN_FILE).orElse(null);
			String allowlist = repository.fetchText(ModPackRepository.ALLOWLIST_FILE).orElse(null);
			String usernames = repository.fetchText(ModPackRepository.ALLOWED_USERNAMES_FILE).orElse(null);
			String functions = repository.fetchText(ModPackRepository.DISABLED_FUNCTIONS_FILE).orElse(null);
			String bans = repository.fetchText(ModPackRepository.BANS_FILE).orElse(null);
			String admins = repository.fetchText(ModPackRepository.ADMINS_FILE).orElse(null);

			ScConfig.Data merged = ScConfig.merge(main, allowlist, usernames, functions, bans, admins);
			this.config = merged;
			this.allowlistText = allowlist;
			this.lastFetch = System.currentTimeMillis();

			// Die Konfiguration gilt nur als gelesen, wenn wenigstens die Hauptdatei
			// oder die Allowlist wirklich da waren. Sonst sind die Standardwerte in
			// Gebrauch, und der Spieler und der Administrator muessen das sehen
			// koennen.
			this.loaded = main != null || allowlist != null;

			if (!loaded) {
				SecureClientAdditions.LOGGER.warn("The mod pack configuration could not be read - "
						+ "only the injections are checked");
			}

			if (loaded && !merged.allowlistLoaded()) {
				// Die Hauptdatei war da, die Allowlist nicht. Dann sind die Listen der
				// Shader und der Resource Packs leer - und eine leere Liste heisst
				// hier "nichts erlaubt". Das darf nicht passieren, solange die Allowlist
				// nicht gelesen wurde.
				SecureClientAdditions.LOGGER.warn("The allow list could not be read - the "
						+ "resource packs and the shaders are not checked");
			}

			return merged;
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.error("Could not read the mod pack configuration", e);
			return this.config;
		}
	}

	/** Writes a short summary into the log file. */
	public void logSummary() {
		ScConfig.Data data = config;

		SecureClientAdditions.LOGGER.info("Configuration source: {}", repository.baseUrl());
		SecureClientAdditions.LOGGER.info("Allowed usernames: {}", data.allowedUsernames().size());
		SecureClientAdditions.LOGGER.info("Administrators of the server: {}", data.admins().size());
		SecureClientAdditions.LOGGER.info("Allowed mods: {}, resource packs: {}, shaders: {}",
				data.allowedMods().size(), data.allowedResourcePacks().size(), data.allowedShaders().size());

		if (!loaded) {
			SecureClientAdditions.LOGGER.warn("The mod pack configuration was not read - the "
					+ "allowed lists are empty, so no mod, no resource pack and no shader is checked");
		} else if (!data.allowlistLoaded()) {
			SecureClientAdditions.LOGGER.warn("The allow list was not read - the resource packs "
					+ "and the shaders are not checked");
		}
	}
}
