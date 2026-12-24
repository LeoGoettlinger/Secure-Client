package com.samplecraft.secureclientadditions.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.samplecraft.secureclientadditions.ArtefactAction;
import com.samplecraft.secureclientadditions.ArtefactOwner;
import com.samplecraft.secureclientadditions.ArtefactOwnership;
import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.JvmInjection;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.AdminSettings;
import com.samplecraft.secureclientadditions.config.ModPackRepository;
import com.samplecraft.secureclientadditions.config.NoRiskConfigWriter;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;
import com.samplecraft.secureclientadditions.net.AdminActionPayload;
import com.samplecraft.secureclientadditions.net.AdminReplyPayload;
import com.samplecraft.secureclientadditions.net.BanPayload;
import com.samplecraft.secureclientadditions.net.ChallengePayload;
import com.samplecraft.secureclientadditions.net.CloseGamePayload;
import com.samplecraft.secureclientadditions.net.HelloPayload;
import com.samplecraft.secureclientadditions.net.InfoPayload;
import com.samplecraft.secureclientadditions.net.ModReportPayload;
import com.samplecraft.secureclientadditions.net.ModReportProof;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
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
	private static volatile String nonce = "";

	/**
	 * Whether the current random number was already used for a report.
	 *
	 * <p>The server uses every number once. The client therefore remembers that it
	 * already answered with this number - a second report with the same number would be
	 * a replay and the server would reject it.</p>
	 */
	private static final java.util.concurrent.atomic.AtomicBoolean nonceUsed =
			new java.util.concurrent.atomic.AtomicBoolean();

	/**
	 * The thread that reads the files of the player.
	 *
	 * <p>Reading the files means hashing dozens of jars - that takes seconds. It
	 * happens here, so that the game does not freeze while the check runs.</p>
	 */
	private static final java.util.concurrent.ExecutorService CHECKER =
			java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
				Thread thread = new Thread(runnable, "secure-client-check");
				thread.setDaemon(true);
				return thread;
			});

	/**
	 * The moment the check of the installed artefacts started, or zero when no check
	 * runs right now.
	 *
	 * <p>The time is used instead of a simple flag: a check that hangs would keep the
	 * flag set for ever, and no further check would ever run. A player who installs a
	 * cheat while the game runs would then never be caught. A check that runs longer
	 * than {@link #CHECK_TIMEOUT_MILLIS} is therefore treated as if it had ended -
	 * the thread that hangs cannot be stopped safely, but the next check runs
	 * anyway.</p>
	 */
	private static final java.util.concurrent.atomic.AtomicLong checkStarted =
			new java.util.concurrent.atomic.AtomicLong();

	/** How long a check may run before it is treated as if it had ended. */
	private static final long CHECK_TIMEOUT_MILLIS = 60_000L;

	/** The result of the last check - the answer to the challenge of the server. */
	private static volatile ArtefactChecker.Result lastResult;

	private static int startupTicks;
	private static int ticksSinceRefresh;
	private static int ticksSinceCheck;

	@Override
	public void onInitializeClient() {
		blockAttachMechanism();

		ScAdminKeys.register();

		refreshConfiguration();

		registerReceivers();
		registerScreenHooks();

		ClientTickEvents.END_CLIENT_TICK.register(client -> onTick(client));

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> InstalledArtefacts.saveCache());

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

		if (config.isAllowedUsername(username) && !AdminSettings.get().checksForMe()) {
			// The player is on the allow list and is therefore not checked at all - the
			// administrator of the client can switch that off for himself.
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

			client.execute(() -> {
				// The answer of the server to the request for the list of the players is
				// shown in the admin menu, every other answer in its own screen.
				if (client.gui != null && client.gui.screen() instanceof ScAdminScreen admin) {
					admin.setOnlinePlayers(SecureClientAdditionsClient.onlinePlayers(payload.message()));
					return;
				}

				client.gui.setScreen(new ScInfoScreen(payload.title(), payload.message()));
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(ChallengePayload.TYPE, (payload, context) -> {
			// The server asks for the report about the installation of the client. The
			// random number belongs to this connection - the report answers it. Every
			// number is used once, so the client answers a new number only once.
			nonce = payload.nonce() == null ? "" : payload.nonce();
			nonceUsed.set(false);

			SecureClientAdditions.LOGGER.info("The server asked for the report of the client");

			Minecraft client = context.client();
			ScConfig.Data config = ScConfigService.get().config();

			client.execute(() -> sendReport(client, config, lastResult));
		});

		ClientPlayNetworking.registerGlobalReceiver(AdminReplyPayload.TYPE, (payload, context) -> {
			// The answer of the server to a request of the administrator. It belongs to
			// the admin menu - not into the chat of the game.
			String message = payload.message() == null ? "" : payload.message();

			SecureClientAdditions.LOGGER.info("The server answered: {}", message);

			Minecraft client = context.client();

			client.execute(() -> {
				if (client.gui != null && client.gui.screen() instanceof ScAdminScreen admin) {
					admin.setServerMessage(message);
					return;
				}

				client.gui.setScreen(new ScInfoScreen("Secure Client", message));
			});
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

		ScAdminKeys.tick(client);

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

		if (config.isAllowedUsername(username) && !AdminSettings.get().checksForMe()) {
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
		// Das Lesen der Dateien dauert Sekunden - es passiert im Hintergrund,
		// damit das Spiel nicht einfriert. Das Pruefen der Dateien selbst
		// braucht kein Minecraft und darf daher im Hintergrund laufen.
		long now = System.currentTimeMillis();
		long running = checkStarted.get();

		if (running != 0) {
			if (now - running < CHECK_TIMEOUT_MILLIS) {
				SecureClientAdditions.LOGGER.info("A check is already running - it is not started again");
				return;
			}

			// Der Thread der letzten Pruefung haengt. Er wird nicht beendet - ein
			// Thread laesst sich nicht sicher beenden - aber die Pruefung laeuft
			// weiter, sonst wuerde ein haengender Check die Spieler fuer immer
			// ungeschuetzt lassen.
			SecureClientAdditions.LOGGER.error(
					"The check of the installed artefacts still runs after {} ms - it is started again",
					now - running);
		}

		checkStarted.set(now);

		long started = now;

		SecureClientAdditions.LOGGER.info("The check of the installed artefacts starts");

		java.util.concurrent.CompletableFuture
				.supplyAsync(() -> ArtefactChecker.check(config), CHECKER)
				.thenAccept(result -> {
					// Die Dateien werden fuer den Report im Hintergrund gelesen.
					// Der Report, den der Server anfragt, muss sie nicht mehr hashen.
					AdminArtefacts.refresh();

					// Das Ergebnis wird hier verarbeitet, nicht ueber client.execute:
					// das Sperren der Dateien ist eine Arbeit auf der Platte, und
					// der Bildschirm wird von ScResetter selbst ueber client.execute
					// bedient. So passiert genau das, was vorher passiert ist -
					// nur ohne, dass der Thread, der das Spiel zeichnet, darauf
					// warten muss.
					applyCheck(client, config, result);
				})
				.whenComplete((result, error) -> {
					checkStarted.compareAndSet(started, 0L);

					if (error != null) {
						SecureClientAdditions.LOGGER.error(
								"The check failed after {} ms: {}", System.currentTimeMillis() - started,
								error.toString(), error);
					} else {
						SecureClientAdditions.LOGGER.info("The check of the installed artefacts took {} ms",
								System.currentTimeMillis() - started);
					}
				});
	}

	/**
	 * Takes the result of the check and does what it says.
	 *
	 * @param client the game
	 * @param config the configuration of the mod pack
	 * @param result what the check found
	 */
	private void applyCheck(Minecraft client, ScConfig.Data config, ArtefactChecker.Result result) {
		if (result == null) {
			return;
		}

		// The result is kept: the answer to the challenge of the server names the
		// findings of the last check, even when the check ran a while ago.
		lastResult = result;

		reportMissingLauncherFiles(config);

		if (result.isClean()) {
			SecureClientAdditions.LOGGER.info("All installed artefacts are allowed ({} checked)", result.allowed().size());
			sendReport(client, config, result);
			return;
		}

		SecureClientAdditions.LOGGER.info("The check found {} not allowed artefacts - they are blocked now",
				result.violations().size());

		for (ArtefactChecker.Violation violation : result.violations()) {
			SecureClientAdditions.LOGGER.warn("Not allowed {}: {}", violation.kind().label(), violation);
		}

		lastViolation = result.violations().get(0).toString();
		ScResetter.reset(client, config, result);
		sendReport(client, config, result);
	}

	/**
	 * Sends the report about the installation of the client to the server.
	 *
	 * <p>The report names every loaded mod with its version and its hash and answers the
	 * challenge of the server with the proof. The server can therefore tell that the
	 * report belongs to this connection - and it can compare the mods with the allow list
	 * of the mod pack.</p>
	 *
	 * <p>The random number of the server is used once. A report that was already sent
	 * with a number is not sent a second time - the server would reject it as a replay
	 * anyway. The next number comes with the next challenge of the server.</p>
	 *
	 * @param client the client
	 * @param config the configuration of the mod pack
	 * @param result the result of the check, or {@code null} if it did not run yet
	 */
	private static void sendReport(Minecraft client, ScConfig.Data config, ArtefactChecker.Result result) {
		String number = nonce;

		if (number.isEmpty()) {
			// The server did not ask - there is nothing to answer.
			return;
		}

		if (!AdminSettings.get().reportToServer()) {
			return;
		}

		if (!ClientPlayNetworking.canSend(ModReportPayload.TYPE)) {
			return;
		}

		List<ModReportPayload.ModInfo> mods = reportedMods(config);
		List<ModReportPayload.Finding> findings = result == null ? List.of() : reportedFindings(result);

		String username = client.getGameProfile().name();

		// Der Server soll die ganze Installation des Spielers pruefen koennen, nicht
		// nur die Mods. Die Packs, die Shader und die Injectionen kommen deshalb mit.
		//
		// Die Dateien, die schon im Hintergrund gelesen wurden, werden genommen: das
		// Hashen von Dutzenden Dateien dauert zu lange fuer den Thread, der das
		// Spiel zeichnet.
		ScAdminData known = AdminArtefacts.isReady() ? AdminArtefacts.current() : null;

		List<ModReportPayload.ArtefactInfo> packs = reportedArtefacts(config,
				known == null ? InstalledArtefacts.resourcePacks() : known.resourcePacks(),
				config.allowedResourcePacks());
		List<ModReportPayload.ArtefactInfo> shaders = reportedArtefacts(config,
				known == null ? InstalledArtefacts.shaders() : known.shaders(),
				config.allowedShaders());
		List<ModReportPayload.ArtefactInfo> agents = reportedArtefacts(config,
				known == null ? InstalledArtefacts.injections() : known.injections(),
				config.allowedAgents());

		// Der Beweis umfasst auch die drei Listen: eine Liste, die nicht im Beweis
		// steht, koennte auf dem Weg geaendert werden. Er umfasst ausserdem die
		// Version des Protokolls, den Status der Pruefung und die Version der Mod -
		// mit allen dreien entscheidet der Server.
		ModReportPayload.Status state = statusOf(result);
		String status = state.id();
		String modVersion = SecureClientAdditions.version();
		String proof = ModReportProof.compute(number, ModReportPayload.PROTOCOL_VERSION, status,
				modVersion, mods, packs, shaders, agents);

		// The number of the server is used once. Two threads could build a report at
		// the same time - the tick handler and the challenge of the server - and only
		// one of them may send it: a second report with the same number would be a
		// replay, and the server would throw the report of the player away.
		if (!nonceUsed.compareAndSet(false, true)) {
			// The number was already used for a report. The server uses every number
			// once, so a second report with it would be a replay.
			return;
		}

		ClientPlayNetworking.send(ModReportPayload.report(username, state, modVersion, clientVersion(),
				mods, findings, number, proof, packs, shaders, agents));

		SecureClientAdditions.LOGGER.info("The report of the client was sent ({} mods, status {})",
				mods.size(), status);
	}

	/** The mods that are loaded, with the owner of every file. */
	private static List<ModReportPayload.ModInfo> reportedMods(ScConfig.Data config) {
		List<ModReportPayload.ModInfo> mods = new ArrayList<>();
		ArtefactOwnership ownership = InstalledArtefacts.ownership();

		for (InstalledArtefacts.Artefact artefact : InstalledArtefacts.mods()) {
			ScConfig.AllowedEntry entry = ArtefactChecker.findEntry(config.allowedMods(), artefact);
			ArtefactOwner owner = ArtefactRules.ownerOf(entry, ownership.ownerOf(artefact.file()),
					false, artefact.fileName());

			// Der Name der Datei gehoert in den Report: die Allowlist kann eine Datei
			// benennen und nicht nur eine Mod. Nur mit dem Namen weiss der Server,
			// ob die Datei auf der Platte die erlaubte ist.
			mods.add(new ModReportPayload.ModInfo(artefact.id(), artefact.name(), artefact.version(),
					artefact.sha256(), owner.name(), artefact.fileName()));
		}

		return mods;
	}

	/**
	 * The resource packs, the shaders or the injections, with the owner of every file.
	 *
	 * <p>Only the files of the player are reported. A file of the launcher is not his and
	 * must not be held against him.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @param artefacts the files of the player
	 * @param allowList the entries of the mod pack for this kind of file
	 * @return the files for the report
	 */
	private static List<ModReportPayload.ArtefactInfo> reportedArtefacts(ScConfig.Data config,
			List<InstalledArtefacts.Artefact> artefacts, List<ScConfig.AllowedEntry> allowList) {
		List<ModReportPayload.ArtefactInfo> reported = new ArrayList<>();
		ArtefactOwnership ownership = InstalledArtefacts.ownership();

		for (InstalledArtefacts.Artefact artefact : artefacts == null
				? List.<InstalledArtefacts.Artefact>of() : artefacts) {
			ScConfig.AllowedEntry entry = ArtefactChecker.findEntry(allowList, artefact);
			ArtefactOwner owner = ArtefactRules.ownerOf(entry, ownership.ownerOf(artefact.file()),
					false, artefact.fileName());

			reported.add(new ModReportPayload.ArtefactInfo(artefact.kind().label(), artefact.name(),
					artefact.version(), artefact.sha256(), owner.name(), artefact.fileName()));
		}

		return reported;
	}

	/** The findings of the check. */
	private static List<ModReportPayload.Finding> reportedFindings(ArtefactChecker.Result result) {
		List<ModReportPayload.Finding> findings = new ArrayList<>();

		for (ArtefactChecker.Violation violation : result.violations()) {
			findings.add(new ModReportPayload.Finding(violation.kind().label(), violation.id(),
					violation.name(), violation.version(), violation.actualHash(), violation.owner().name(),
					violation.action().name(), violation.reason(),
					violation.file() == null ? "" : violation.file().toString()));
		}

		return findings;
	}

	/** The status of the check for the report. */
	private static ModReportPayload.Status statusOf(ArtefactChecker.Result result) {
		if (result == null || result.violations().isEmpty()) {
			return ModReportPayload.Status.OK;
		}

		boolean agent = false;

		for (ArtefactChecker.Violation violation : result.violations()) {
			if (violation.action() == ArtefactAction.BLOCK
					&& violation.kind() == InstalledArtefacts.Kind.AGENT) {
				agent = true;
			}
		}

		if (agent) {
			return ModReportPayload.Status.FAILED;
		}

		if (!result.blocks().isEmpty()) {
			return ModReportPayload.Status.BLOCKED;
		}

		return ModReportPayload.Status.REPORTED;
	}

	/**
	 * Starts the check again.
	 *
	 * <p>The administrator of the client uses it after he has changed something - a mod
	 * that was blocked and is now allowed, for example.</p>
	 */
	public static void requestRecheck() {
		checksDone = false;
		artefactsChecked = false;
		ticksSinceCheck = 0;

		SecureClientAdditions.LOGGER.info("The check was started again");
	}

	/** Loads the configuration of the mod pack again. */
	public static void requestRefresh() {
		SecureClientAdditions.LOGGER.info("The configuration is loaded again");
	}

	/**
	 * Asks the server for the players that are online.
	 *
	 * <p>The server answers with the list of the names - the answer is shown in the admin
	 * menu.</p>
	 */
	public static void requestOnlinePlayers() {
		if (!ClientPlayNetworking.canSend(AdminActionPayload.TYPE)) {
			return;
		}

		ClientPlayNetworking.send(new AdminActionPayload("list", ""));
	}

	/**
	 * Asks the server to do something for another player.
	 *
	 * @param action what should happen - see {@link AdminActionPayload.Action}
	 * @param target the name of the player
	 */
	public static void requestAdminAction(String action, String target) {
		if (!ClientPlayNetworking.canSend(AdminActionPayload.TYPE)) {
			SecureClientAdditions.LOGGER.warn("The server does not know the admin menu - the request was not sent");
			return;
		}

		ClientPlayNetworking.send(new AdminActionPayload(action, target));
	}

	/**
	 * The names of the players that the server has sent.
	 *
	 * @param message the answer of the server
	 * @return the names
	 */
	static List<String> onlinePlayers(String message) {
		List<String> names = new ArrayList<>();

		if (message == null) {
			return names;
		}

		for (String line : message.split("\n")) {
			String name = line.trim();

			if (name.isEmpty()) {
				continue;
			}

			if (name.startsWith("Online Spieler:")) {
				// The number of the players is not a name.
				continue;
			}

			names.add(name);
		}

		return names;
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
