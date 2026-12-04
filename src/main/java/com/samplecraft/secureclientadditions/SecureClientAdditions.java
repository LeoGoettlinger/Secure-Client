package com.samplecraft.secureclientadditions;

import com.samplecraft.secureclientadditions.config.ScConfigService;
import com.samplecraft.secureclientadditions.net.ScNetwork;
import com.samplecraft.secureclientadditions.server.ScServer;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entry point of the "Secure Client Additions" mod.
 *
 * <p>The mod is a NoRisk Client extension. Every piece of configuration lives in the external
 * mod pack repository (https://github.com/LeoGoettlinger/SC-ModPack) - neither the client nor
 * the server ships a local configuration file.</p>
 */
public final class SecureClientAdditions implements ModInitializer {
	public static final String MOD_ID = "secureclientadditions";
	public static final String MOD_NAME = "Secure Client Additions";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final String VERSION = readVersion();

	private static String readVersion() {
		try {
			return FabricLoader.getInstance().getModContainer(MOD_ID)
					.map(container -> container.getMetadata().getVersion().getFriendlyString())
					.orElse("unknown");
		} catch (Throwable t) {
			return "unknown";
		}
	}

	/** Version of the mod as declared in {@code fabric.mod.json}. */
	public static String version() {
		return VERSION;
	}

	@Override
	public void onInitialize() {
		ScNetwork.registerPayloads();

		// The server side is registered on a dedicated server and on the integrated server of
		// a singleplayer game, so that the commands are also available there.
		ScServer.register();

		ScConfigService.get().logSummary();

		LOGGER.info("{} {} initialised", MOD_NAME, VERSION);
	}
}
