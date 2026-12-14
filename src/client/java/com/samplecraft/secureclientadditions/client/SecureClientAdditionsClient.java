package com.samplecraft.secureclientadditions.client;

import java.nio.file.Path;
import java.util.List;

import com.samplecraft.secureclientadditions.JvmInjection;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.ModPackRepository;
import com.samplecraft.secureclientadditions.config.NoRiskConfigWriter;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;
import com.samplecraft.secureclientadditions.net.BanPayload;
import com.samplecraft.secureclientadditions.net.CloseGamePayload;
import com.samplecraft.secureclientadditions.net.HelloPayload;
import com.samplecraft.secureclientadditions.net.InfoPayload;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/**
 * Client side of the mod.
 *
 * <p>The client checks the installed mods, resource packs and shaders against the allow list of
 * the mod pack repository, resets everything that is not allowed, replaces the "Mehrspieler"
 * button with a "Server Spielen" button and shows the ban screen the server sends.</p>
 */
public final class SecureClientAdditionsClient implements ClientModInitializer {
	/** Number of ticks the mod waits before the first check runs. */
	private static final int CHECK_DELAY_TICKS = 40;

	/** Number of ticks after which the configuration is fetched again. */
	private static final int REFRESH_INTERVAL_TICKS = 20 * 60;

	private static volatile boolean checksDone;
	private static volatile boolean artefactsChecked;
	private static volatile boolean missingReported;
	private static volatile boolean restartRequested;
	private static volatile boolean filesSynced;
	private static volatile String lastViolation;
	private static int startupTicks;
	private static int ticksSinceRefresh;
	private static int ticksSinceCheck;

	@Override
	public void onInitializeClient() {
		blockAttachMechanism();

		refreshConfiguration();

		registerReceivers();
		registerScreenHooks();

		ClientTickEvents.END_CLIENT_TICK.register(client -> onTick(client));

		SecureClientAdditions.LOGGER.info("Secure Client Additions client initialised");
	}

	/**
	 * Closes the socket that the attach mechanism of the virtual machine uses.
	 *
	 * <p>With the attach mechanism an agent can be loaded into a running process from the
	 * outside - that is the way a ghost client gets into a game that does not load it as a
	 * mod. The socket is removed, so the handshake fails and the agent cannot be loaded
	 * any more. The tools that use the attach mechanism as well - {@code jcmd} and
	 * {@code jstack} - do not work on the game any more.</p>
	 */
	private static void blockAttachMechanism() {
		try {
			boolean disabled = java.lang.management.ManagementFactory.getRuntimeMXBean()
					.getInputArguments()
					.stream()
					.anyMatch(argument -> argument.equalsIgnoreCase("-XX:+DisableAttachMechanism"));

			if (disabled) {
				SecureClientAdditions.LOGGER.info("The attach mechanism of the virtual machine is "
						+ "switched off by the launcher - no agent can be loaded into the game");
				return;
			}

			if (JvmInjection.blockRuntimeAttach()) {
				SecureClientAdditions.LOGGER.warn("The attach mechanism of the virtual machine was blocked - "
						+ "no agent can be loaded into the running game from the outside");
			} else {
				SecureClientAdditions.LOGGER.warn("The attach mechanism of the virtual machine could not "
						+ "be blocked - only injections that are named on the command line are found");
			}
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("The attach mechanism could not be closed: {}", t.toString());
		}
	}

	/** Fetches the configuration of the mod pack and applies it. */
	private void refreshConfiguration() {
		ScConfigService.get().refreshAsync().thenAccept(config -> {
			SecureClientAdditions.LOGGER.info("Configuration loaded from {}",
					ScConfigService.get().repository().baseUrl());
			applyConfiguration(config);
		});
	}

	/** Applies everything the mod pack defines: forced config files and the allowed files. */
	private void applyConfiguration(ScConfig.Data config) {
		ModPackRepository repository = ScConfigService.get().repository();

		if (config.forceConfigFilesEnabled()) {
			NoRiskConfigWriter.applyForcedConfigs(config, repository);
		}

		syncFiles(config, repository);

		// The artefacts are checked as soon as the configuration is available and not only
		// in the tick handler. A hack client is a mod that is loaded when the game starts -
		// it must be found before the player can use it, and not two seconds later.
		checkArtefacts(config);
	}

	/**
	 * Checks the installed artefacts once the configuration of the mod pack is available.
	 *
	 * <p>The tick handler checks again in a regular interval, so that a mod that is installed
	 * while the game is running is found as well.</p>
	 */
	private void checkArtefacts(ScConfig.Data config) {
		if (restartRequested || artefactsChecked) {
			return;
		}

		// The check only runs when the configuration was really loaded from the mod pack.
		// Otherwise the default values would be used and everything would look forbidden.
		if (ScConfigService.get().lastFetch() <= 0 || !filesSynced) {
			return;
		}

		Minecraft client = Minecraft.getInstance();

		if (client == null) {
			return;
		}

		String username;

		try {
			username = client.getGameProfile().name();
		} catch (Exception e) {
			return;
		}

		if (config.isAllowedUsername(username)) {
			// The player is on the allow list and is therefore not checked at all.
			return;
		}

		artefactsChecked = true;

		// The tick handler checks again after a moment, then the resource packs and the
		// shaders are checked as well - they are only fully loaded when the game runs.
		runChecks(client, config);
	}

	/**
	 * Downloads the allowed files of the mod pack, so that the client always uses the current
	 * version of them. When a file changed, the game is restarted, because the new version is
	 * only used after the restart.
	 */
	private void syncFiles(ScConfig.Data config, ModPackRepository repository) {
		if (!config.restoreMissingFiles()) {
			filesSynced = true;
			return;
		}

		List<Path> updated = ScResetter.syncAllowedFiles(config, repository);

		filesSynced = true;

		if (updated.isEmpty()) {
			return;
		}

		SecureClientAdditions.LOGGER.info("{} allowed files were updated, the game is restarted",
				updated.size());

		Minecraft client = Minecraft.getInstance();

		client.execute(() -> {
			SecureClientAdditionsClient.requestRestart();
			ScResetter.restart(client);
		});
	}

	private void registerReceivers() {
		ClientPlayNetworking.registerGlobalReceiver(BanPayload.TYPE, (payload, context) -> {
			SecureClientAdditions.LOGGER.warn("Deactivated by the server: {} ({})", payload.reason(), payload.duration());
			Minecraft client = context.client();

			client.execute(() -> client.gui.setScreen(new ScBanScreen(payload.mode(), payload.reason(),
					payload.duration(), payload.permanent())));
		});

		ClientPlayNetworking.registerGlobalReceiver(CloseGamePayload.TYPE, (payload, context) -> {
			SecureClientAdditions.LOGGER.info("The server asked the game to close: {}", payload.message());
			Minecraft client = context.client();

			client.execute(() -> {
				client.gui.setScreen(new ScBanScreen("closed", payload.message(), "permanent", false));
				client.stop();
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(InfoPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();

			client.execute(() -> client.gui.setScreen(new ScInfoScreen(payload.title(), payload.message())));
		});

		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
			String username = client.getGameProfile().name();

			if (!ClientPlayNetworking.canSend(HelloPayload.TYPE)) {
				return;
			}

			ClientPlayNetworking.send(new HelloPayload(
					SecureClientAdditions.version(),
					clientVersion(),
					username,
					checksDone ? "checks-ok" : "checks-pending"
			));
		});
	}

	/** The Minecraft version the client is running. */
	private static String clientVersion() {
		try {
			return net.minecraft.SharedConstants.getCurrentVersion().name();
		} catch (Throwable t) {
			return "unknown";
		}
	}

	private void registerScreenHooks() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof TitleScreen titleScreen)) {
				return;
			}

			ScTitleScreen.decorate(titleScreen);
		});
	}

	private void onTick(Minecraft client) {
		if (restartRequested) {
			return;
		}

		startupTicks++;
		ticksSinceRefresh++;
		ticksSinceCheck++;

		if (ticksSinceRefresh >= REFRESH_INTERVAL_TICKS) {
			ticksSinceRefresh = 0;
			refreshConfiguration();
		}

		ScConfig.Data config = ScConfigService.get().config();

		// The mod pack can name another version of this mod. The update happens once and
		// concerns the mod itself, not the player - it is done before every other check.
		ScSelfUpdate.check(config, client);

		String username = client.getGameProfile().name();

		if (config.isAllowedUsername(username)) {
			// The player is on the allow list and is therefore not checked at all. The server
			// does not deactivate these players either, so the client must not show the
			// deactivation screen to them.
			return;
		}

		if (config.deactivated() || config.globalDeactivated()) {
			if (!checksDone) {
				checksDone = true;
				client.execute(() -> client.gui.setScreen(new ScBanScreen("deactivated",
						config.deactivationReason(), config.deactivationDuration(), false)));
			}

			return;
		}

		ScConfig.BanEntry ban = config.banFor(username);

		if (ban != null && !checksDone) {
			checksDone = true;
			client.execute(() -> client.gui.setScreen(new ScBanScreen("ban", ban.reason(), ban.duration(),
					ban.permanent())));
			return;
		}

		// The check only runs when the configuration was fetched at all. If the mod pack
		// cannot be reached, the allowed lists are empty - and an empty list means for the
		// mods, the resource packs and the shaders that nothing is checked. The
		// injections are checked anyway, see ArtefactChecker.
		if (ScConfigService.get().lastFetch() <= 0) {
			if (startupTicks > CHECK_DELAY_TICKS * 30) {
				SecureClientAdditions.LOGGER.error(
						"The mod pack configuration is not available - no artefact is checked");
			}

			return;
		}

		// The check waits for the files of the mod pack, so that an old version of a mod is not
		// removed while it is being updated.
		if (!filesSynced) {
			return;
		}

		if (checksDone) {
			// The artefacts are checked again in a regular interval, so that mods that are
			// installed while the game is running are found as well. The mod pack decides
			// how often that happens - a shorter interval than the own one is used.
			if (ticksSinceCheck < config.checkIntervalTicks()) {
				return;
			}

			ticksSinceCheck = 0;
			runChecks(client, config);
			return;
		}

		// The first check runs a short moment after the game started, so that the resource packs
		// and shaders are fully loaded.
		if (startupTicks < CHECK_DELAY_TICKS) {
			return;
		}

		checksDone = true;
		ticksSinceCheck = 0;
		runChecks(client, config);
	}

	private void runChecks(Minecraft client, ScConfig.Data config) {
		ArtefactChecker.Result result = ArtefactChecker.check(config);

		reportMissingLauncherFiles(config);

		if (result.isClean()) {
			SecureClientAdditions.LOGGER.info("All installed artefacts are allowed ({} checked)", result.allowed().size());
			return;
		}

		for (ArtefactChecker.Violation violation : result.violations()) {
			SecureClientAdditions.LOGGER.warn("Not allowed {}: {}", violation.kind().label(), violation);
		}

		lastViolation = result.violations().get(0).toString();
		ScResetter.reset(client, config, result);
	}

	/**
	 * Says which files of the launcher are missing.
	 *
	 * <p>The client does not install a file of the launcher - the launcher has to deliver
	 * it. A missing one is therefore invisible for the player, and the mod pack cannot be
	 * fixed by the client either. The report is written once per session: the check runs
	 * again and again, and the same line would be in the log over and over again.</p>
	 */
	private static void reportMissingLauncherFiles(ScConfig.Data config) {
		if (missingReported) {
			return;
		}

		missingReported = true;

		List<ScConfig.AllowedEntry> missing = ArtefactChecker.missingLauncherFiles(config.allowedMods(),
				InstalledArtefacts.mods());

		for (ScConfig.AllowedEntry entry : missing) {
			SecureClientAdditions.LOGGER.warn("The mod {} belongs to the launcher, but it is not installed - "
					+ "the launcher has to deliver it, the client does not install it", entry.name());
		}
	}

	/** The last violation that was detected, used by the reset screen. */
	public static String lastViolation() {
		return lastViolation;
	}

	/** Marks the restart as requested so that the tick handler stops working on the client. */
	public static void requestRestart() {
		restartRequested = true;
	}

	/** The label of the button that replaces the multiplayer button. */
	public static Component serverButtonLabel(ScConfig.Data config) {
		return Component.literal(config.serverLabel().isBlank() ? "Server Spielen" : config.serverLabel());
	}

	/** Connects directly to the server of the mod pack. */
	public static void connectToServer(Minecraft client, ScConfig.Data config) {
		String address = config.serverHostPort();

		if (address.isBlank()) {
			SecureClientAdditions.LOGGER.warn("No server address is configured in the mod pack");
			return;
		}

		ServerData serverData = new ServerData(config.serverLabel().isBlank() ? "Secure Client" : config.serverLabel(),
				address, ServerData.Type.OTHER);
		ServerAddress serverAddress = ServerAddress.parseString(address);

		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(client.gui.screen(), client, serverAddress,
				serverData, false, null);
	}
}
