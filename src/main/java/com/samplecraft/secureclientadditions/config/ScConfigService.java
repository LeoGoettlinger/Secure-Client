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

			ScConfig.Data merged = ScConfig.merge(main, allowlist, usernames, functions, bans);
			this.config = merged;
			this.lastFetch = System.currentTimeMillis();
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
		SecureClientAdditions.LOGGER.info("Allowed mods: {}, resource packs: {}, shaders: {}",
				data.allowedMods().size(), data.allowedResourcePacks().size(), data.allowedShaders().size());
	}
}
