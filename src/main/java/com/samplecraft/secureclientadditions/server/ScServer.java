package com.samplecraft.secureclientadditions.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonObject;

import com.samplecraft.secureclientadditions.ArtefactOwner;
import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.NoRiskModules;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;
import com.samplecraft.secureclientadditions.net.AdminActionPayload;
import com.samplecraft.secureclientadditions.net.AdminReplyPayload;
import com.samplecraft.secureclientadditions.net.BanPayload;
import com.samplecraft.secureclientadditions.net.ChallengeLedger;
import com.samplecraft.secureclientadditions.net.ChallengePayload;
import com.samplecraft.secureclientadditions.net.ClientReport;
import com.samplecraft.secureclientadditions.net.CloseGamePayload;
import com.samplecraft.secureclientadditions.net.HelloPayload;
import com.samplecraft.secureclientadditions.net.InfoPayload;
import com.samplecraft.secureclientadditions.net.ModReportPayload;
import com.samplecraft.secureclientadditions.net.ServerArtefactAudit;
import com.samplecraft.secureclientadditions.net.ServerGate;
import com.samplecraft.secureclientadditions.net.ModReportProof;
import com.samplecraft.secureclientadditions.net.NoRiskPayload;
import com.samplecraft.secureclientadditions.net.ServerReportAudit;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Server side of the mod.
 *
 * <p>The server does not have a configuration file. It only talks to the client, removes players
 * that do not have the mod installed and offers the {@code /sc close} and {@code /sc info}
 * commands.</p>
 */
public final class ScServer {
	private static final Map<UUID, PlayerState> PLAYERS = new ConcurrentHashMap<>();

	/** The players that are online - the admin menu works with them. */
	private static final Map<UUID, ServerPlayer> ONLINE = new ConcurrentHashMap<>();

	/** The random numbers of the challenges - one ledger per player. */
	private static final Map<UUID, ChallengeLedger> LEDGERS = new ConcurrentHashMap<>();

	/** The audit of the server about the reports of the clients. */
	private static final ServerReportAudit AUDIT = new ServerReportAudit();

	private static final long CONFIG_WAIT_TICKS = 20L * 30L;

	/**
	 * How long the server waits before it asks again for a report.
	 *
	 * <p>The server asks the client when it joins and then in this interval. The client
	 * answers every challenge at once - a shorter interval would be a loop of questions
	 * and answers without a new reason.</p>
	 */
	private static final long REPORT_INTERVAL_MS = 30_000L;

	private static boolean configResolved;
	private static long startupTicks;

	private ScServer() {
	}

	/** State the server keeps for every player that is currently online. */
	public static final class PlayerState {
		private final UUID uuid;
		private final String name;
		private final long joinTime;
		private volatile boolean modInstalled;
		private volatile boolean modulesApplied;
		private volatile String modVersion = "";
		private volatile String clientVersion = "";
		private volatile String clientState = "";
		private volatile String reportStatus = "";
		private volatile String reportDetail = "";
		private volatile long reportAt;

		/** When the next challenge is sent. */
		private volatile long nextChallenge;

		PlayerState(UUID uuid, String name, long joinTime) {
			this.uuid = uuid;
			this.name = name;
			this.joinTime = joinTime;
		}

		public UUID uuid() {
			return uuid;
		}

		public String name() {
			return name;
		}

		public long joinTime() {
			return joinTime;
		}

		public boolean modInstalled() {
			return modInstalled;
		}

		public boolean modulesApplied() {
			return modulesApplied;
		}

		public String modVersion() {
			return modVersion;
		}

		public String clientVersion() {
			return clientVersion;
		}

		public String clientState() {
			return clientState;
		}

		/** The status of the last report of the client. */
		public String reportStatus() {
			return reportStatus;
		}

		/** What the audit found in the last report of the client. */
		public String reportDetail() {
			return reportDetail;
		}

		/** When the last report arrived. */
		public long reportAt() {
			return reportAt;
		}

		/** When the next challenge is sent. */
		public long nextChallenge() {
			return nextChallenge;
		}

		/** Sets the time of the next challenge. */
		public void nextChallenge(long time) {
			this.nextChallenge = time;
		}
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(HelloPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			PlayerState state = PLAYERS.computeIfAbsent(player.getUUID(),
					id -> new PlayerState(id, nameOf(player), System.currentTimeMillis()));

			state.modInstalled = true;
			state.modVersion = payload.modVersion();
			state.clientVersion = payload.clientVersion();
			state.clientState = payload.state();

			SecureClientAdditions.LOGGER.info("Secure Client detected for {} (mod {}, client {})",
					state.name, payload.modVersion(), payload.clientVersion());
		});

		// The challenge goes from the server to the client. The server therefore has no
		// receiver for it - a receiver would need a codec that is registered for the
		// other direction, and Fabric refuses that.
		ServerPlayNetworking.registerGlobalReceiver(ModReportPayload.TYPE, (payload, context) -> {
			handleReport(context.player(), payload);
		});

		ServerPlayNetworking.registerGlobalReceiver(AdminActionPayload.TYPE, (payload, context) -> {
			handleAdminAction(context.player(), payload);
		});

		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
			ServerPlayer player = listener.getPlayer();

			if (player != null) {
				PlayerState state = new PlayerState(player.getUUID(), nameOf(player),
						System.currentTimeMillis());

				PLAYERS.put(player.getUUID(), state);
				ONLINE.put(player.getUUID(), player);

				// The challenge of the server: the client answers it with the report
				// about its own installation and with the proof that belongs to it.
				// The number is used once and is rotated after every report, so that a
				// recorded report cannot be sent a second time.
				if (ServerPlayNetworking.canSend(player, ChallengePayload.TYPE)) {
					ChallengeLedger ledger = ledgerOf(player.getUUID());
					ServerPlayNetworking.send(player, new ChallengePayload(ledger.issue()));

					state.nextChallenge(System.currentTimeMillis() + REPORT_INTERVAL_MS);
				}
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
			ServerPlayer player = listener.getPlayer();

			if (player != null) {
				PLAYERS.remove(player.getUUID());
				ONLINE.remove(player.getUUID());
				LEDGERS.remove(player.getUUID());
				AUDIT.forget(player.getUUID().toString());
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(ScServer::onServerTick);

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			startupTicks = 0;
			configResolved = false;
			ScConfigService.get().refreshAsync().thenAccept(config -> {
				configResolved = true;
				SecureClientAdditions.LOGGER.info("Mod pack configuration loaded from {}",
						ScConfigService.get().repository().baseUrl());
			});
		});

		CommandRegistrationCallback.EVENT.register(ScCommands::register);
	}

	private static void onServerTick(MinecraftServer server) {
		startupTicks++;

		if (!configResolved) {
			if (ScConfigService.get().lastFetch() > 0) {
				configResolved = true;
			} else if (startupTicks > CONFIG_WAIT_TICKS) {
				// The repository is not reachable - continue with the defaults.
				configResolved = true;
				SecureClientAdditions.LOGGER.warn("Mod pack configuration is not available, using defaults");
			} else {
				return;
			}
		}

		ScConfig.Data config = ScConfigService.get().config();

		if (config.deactivated() || config.globalDeactivated()) {
			deactivateEveryone(server, config, "deactivated", config.deactivationReason(),
					config.deactivationDuration());
			return;
		}

		long timeout = config.kickTimeoutSeconds() * 1000L;
		long now = System.currentTimeMillis();

		for (PlayerState state : PLAYERS.values()) {
			askForReport(state, now);

			if (config.isAllowedUsername(state.name())) {
				continue;
			}

			ScConfig.BanEntry ban = config.banFor(state.name());

			if (ban != null) {
				ServerPlayer player = findPlayer(server, state.uuid());

				if (player != null) {
					deactivate(player, "ban", ban.reason(), ban.duration(), ban.permanent());
				}

				PLAYERS.remove(state.uuid());
				continue;
			}

			if (!config.requireModOnServer() || state.modInstalled()) {
				applyModuleRestrictions(server, state);

				// Die Mod ist da, aber sie hat nicht geantwortet - oder sie hat
				// geantwortet, aber der Report wurde nicht angenommen. Ein Client,
				// der nicht geprueft werden kann, darf nicht mitspielen.
				//
				// Das Gate entscheidet das: es kennt einen Report nur dann an,
				// wenn er wirklich angenommen wurde. Ein Report, dessen Beweis
				// nicht passt, und eine Wiederholung zaehlen nicht.
				ServerGate.Result report = ServerGate.missingReport(state.reportStatus(),
						state.reportAt(), now, state.joinTime(), (int) (timeout / 1000L));

				if (report.isAllowed()) {
					// Ein alter Report gilt nicht mehr: der Client muss auf jede
					// Frage des Servers antworten. Tut er das nicht mehr, kann
					// seine Installation nicht mehr geprueft werden.
					report = ServerGate.staleReport(state.reportStatus(), state.reportAt(),
							now, (int) (REPORT_INTERVAL_MS * 3 / 1000L) + config.kickTimeoutSeconds());
				}

				if (config.requireModOnServer() && !report.isAllowed()) {
					ServerPlayer player = findPlayer(server, state.uuid());

					if (player != null) {
						SecureClientAdditions.LOGGER.info("Removing {} - {}", state.name(),
								report.message());
						player.connection.disconnect(Component.literal(report.message()));
					}

					PLAYERS.remove(state.uuid());
				}

				continue;
			}

			if (now - state.joinTime() < timeout) {
				continue;
			}

			ServerPlayer player = findPlayer(server, state.uuid());

			if (player != null) {
				SecureClientAdditions.LOGGER.info(
						"Removing {} - the Secure Client Additions mod is not installed", state.name());
				player.connection.disconnect(Component.literal(
						"Secure Client Additions ist auf diesem Server Pflicht. Bitte installiere die Mod und verbinde dich erneut."));
			}

			PLAYERS.remove(state.uuid());
		}
	}

	/**
	 * Switches off the NoRisk Client modules that the mod pack does not allow.
	 *
	 * <p>The modules are switched off with the payload of the official NoRisk Client server API.
	 * It is only sent to players that registered the channel of the NoRisk Client, so players
	 * without the NoRisk Client are not affected. This is the only place where the modules are
	 * switched off - the client does not read a list of its own.</p>
	 */
	private static void applyModuleRestrictions(MinecraftServer server, PlayerState state) {
		if (state.modulesApplied()) {
			return;
		}

		if (ScConfigService.get().lastFetch() <= 0) {
			// The configuration of the mod pack is not loaded yet, the modules are switched off
			// as soon as it is available.
			return;
		}

		ScConfig.Data config = ScConfigService.get().config();

		if (!config.noriskFunctionsEnabled()) {
			state.modulesApplied = true;
			return;
		}

		List<String> modules = NoRiskModules.canonicalAll(config.disabledNoriskFunctions());

		if (modules.isEmpty()) {
			state.modulesApplied = true;
			return;
		}

		ServerPlayer player = findPlayer(server, state.uuid());

		if (player == null) {
			return;
		}

		if (!ServerPlayNetworking.canSend(player, NoRiskPayload.TYPE)) {
			// The player does not use the NoRisk Client, so there is nothing to switch off.
			state.modulesApplied = true;
			return;
		}

		ServerPlayNetworking.send(player, NoRiskPayload.moduleDeactivate(modules));

		SecureClientAdditions.LOGGER.info("Switched off the NoRisk modules {} for {}",
				String.join(", ", modules), state.name);

		state.modulesApplied = true;
	}

	/** Sends the deactivation screen to every player that is online. */
	private static void deactivateEveryone(MinecraftServer server, ScConfig.Data config, String mode,
			String reason, String duration) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (config.isAllowedUsername(nameOf(player))) {
				continue;
			}

			deactivate(player, mode, reason, duration, "permanent".equalsIgnoreCase(duration));
		}
	}

	/**
	 * Sends a ban / deactivation notice to a client. The client shows a full screen with the
	 * reason and the duration of the deactivation.
	 */
	public static boolean deactivate(ServerPlayer player, String mode, String reason, String duration,
			boolean permanent) {
		if (!ServerPlayNetworking.canSend(player, BanPayload.TYPE)) {
			return false;
		}

		ServerPlayNetworking.send(player, new BanPayload(mode, reason, duration, permanent));
		return true;
	}


	/**
	 * Reads the report of the client and checks the mods that are really loaded.
	 *
	 * <p>The report is only accepted when the proof fits: the proof is the hash of the
	 * random number of this connection and the list of the mods. A report that was
	 * recorded for another connection is therefore worthless.</p>
	 *
	 * <p>The random number is used <em>once</em>. A report that carries a number that was
	 * already spent is a replay and is rejected. After a report was accepted the server
	 * asks again with a new number, so that the client has to prove again that it is
	 * there now.</p>
	 *
	 * <p>The mods of the player are compared with the allow list of the mod pack. A mod
	 * of the player that is not allowed is a violation - the player is removed from the
	 * server.</p>
	 *
	 * @param player the player that sent the report
	 * @param payload the report
	 */
	private static void handleReport(ServerPlayer player, ModReportPayload payload) {
		PlayerState state = PLAYERS.computeIfAbsent(player.getUUID(),
				id -> new PlayerState(id, nameOf(player), System.currentTimeMillis()));

		JsonObject report = parse(payload.json());

		if (report == null) {
			SecureClientAdditions.LOGGER.warn("The report of {} could not be read", state.name);
			state.reportStatus = "unreadable";
			state.reportAt = 0L;
			deny(player, state, "Der Report war nicht lesbar.");
			return;
		}

		// Der Report muss vollstaendig sein und die Version des Protokolls sprechen,
		// das der Server kennt. Ein alter Client meldet die Packs, die Shader und
		// die Injectionen nicht - der Server koennte die Installation dann nicht
		// vollstaendig pruefen.
		ServerGate.Result shape = ServerGate.reportOf(report);

		if (!shape.isAllowed()) {
			SecureClientAdditions.LOGGER.warn("The report of {} was not accepted - {}", state.name,
					shape.message());
			state.reportStatus = shape.decision() == ServerGate.Decision.WRONG_PROTOCOL
					? "wrong-protocol"
					: "incomplete";
			state.reportAt = 0L;
			deny(player, state, shape.message());
			return;
		}

		String nonce = string(report, "nonce");
		String proof = string(report, "proof");
		String status = string(report, "status");
		String protocol = string(report, "protocol");
		String modVersion = string(report, "modVersion");
		List<ModReportPayload.ModInfo> mods = mods(report);
		List<ModReportPayload.ArtefactInfo> packs = ClientReport.resourcePacks(report);
		List<ModReportPayload.ArtefactInfo> shaders = ClientReport.shaders(report);
		List<ModReportPayload.ArtefactInfo> agents = ClientReport.agents(report);

		// Der Beweis umfasst die Version des Protokolls, den Status der Pruefung
		// und die Version der Mod: mit allen dreien entscheidet der Server. Ein
		// Feld, das nicht im Beweis steht, koennte auf dem Weg geaendert werden.
		if (!ModReportProof.matches(nonce, proof, protocol, status, modVersion, mods, packs,
				shaders, agents)) {
			// The proof does not fit - the report was made up or belongs to another
			// connection. It is not used.
			//
			// A report that was accepted before does not help now: the client has to
			// prove again that it is there, and a client that cannot prove it may not
			// play. The old state is thrown away, so that it cannot be used later on.
			SecureClientAdditions.LOGGER.warn("The report of {} was not accepted - the proof does not fit",
					state.name);
			state.reportStatus = "proof-unfit";
			state.reportAt = 0L;
			deny(player, state,
					"Secure Client: Der Report war nicht richtig und das Spiel wurde nicht freigegeben.");
			return;
		}

		ChallengeLedger ledger = ledgerOf(player.getUUID());

		if (!ledger.consume(nonce)) {
			// The number was spent already or it is not the number that is expected.
			// A report that was recorded and sent again ends up here.
			SecureClientAdditions.LOGGER.warn("The report of {} was not accepted - the number is {}",
					state.name, ledger.isSpent(nonce) ? "already spent" : "not the expected one");
			state.reportStatus = "replay";
			state.reportAt = 0L;
			deny(player, state,
					"Secure Client: Der Report war eine Wiederholung und das Spiel wurde nicht freigegeben.");
			return;
		}

		state.reportStatus = status;
		state.reportAt = System.currentTimeMillis();
		state.modInstalled = true;

		String clientVersion = string(report, "clientVersion");

		if (!modVersion.isBlank()) {
			state.modVersion = modVersion;
		}

		if (!clientVersion.isBlank()) {
			state.clientVersion = clientVersion;
		}

		SecureClientAdditions.LOGGER.info("The report of {} arrived ({} mods, status {})",
				state.name, mods.size(), status);

		// The audit compares the report with the allow list and watches the behaviour
		// of the player over the time.
		ScConfig.Data config = ScConfigService.get().config();
		ServerReportAudit.Result audit = AUDIT.check(player.getUUID().toString(), mods,
				config.allowedMods(), config.blockedKeywords(), config.allowlistLoaded());

		state.reportDetail = audit.detail();

		if (audit.verdict() == ServerReportAudit.Verdict.REJECTED) {
			SecureClientAdditions.LOGGER.warn("The report of {} was rejected - {}", state.name, audit.detail());
			state.reportStatus = "rejected";
		} else if (audit.verdict() == ServerReportAudit.Verdict.VIOLATION) {
			SecureClientAdditions.LOGGER.warn("The report of {} names something that is not allowed - {}",
					state.name, audit.detail());
			state.reportStatus = "violation";
		}

		checkReportedMods(player, state, mods, findings(report));
		checkReportedArtefacts(player, state, report);
		checkGate(player, state, status, modVersion);

		// The number is spent: the client has to prove again that it is there now.
		// The next challenge comes after the interval - not at once, or the client and
		// the server would only ask and answer each other.
		state.nextChallenge(System.currentTimeMillis() + REPORT_INTERVAL_MS);
	}

	/**
	 * Removes a player from the server.
	 *
	 * <p>The server never touches a file of the player. It only says that the game of
	 * the player is not released for this server - the player has to fix the game and
	 * to connect again.</p>
	 *
	 * @param player the player that shall leave
	 * @param state the state of the player
	 * @param message what the player is told
	 */
	private static void deny(ServerPlayer player, PlayerState state, String message) {
		if (player == null) {
			return;
		}

		ScConfig.Data config = ScConfigService.get().config();

		if (!config.requireModOnServer()) {
			// Der Server prueft die Clients nicht - dann ist auch ein kaputter
			// Report kein Grund, einen Spieler zu entfernen.
			return;
		}

		if (state != null && (config.isAllowedUsername(state.name)
				|| isAdministrator(config, player))) {
			// Die Administratoren werden nicht geprueft - das gilt fuer jede
			// Pruefung, auch fuer diese.
			return;
		}

		player.connection.disconnect(Component.literal(message));

		if (state != null) {
			// Der alte Zustand darf nicht weiterleben - ein Report, der nicht
			// angenommen wurde, ist kein Report.
			state.reportAt = 0L;
		}

		PLAYERS.remove(player.getUUID());
	}

	/**
	 * Asks the client for a new report with a new random number.
	 *
	 * @param player the player that shall report again
	 */
	private static void rotateChallenge(ServerPlayer player) {
		if (player == null || !ServerPlayNetworking.canSend(player, ChallengePayload.TYPE)) {
			return;
		}

		ChallengeLedger ledger = ledgerOf(player.getUUID());
		ServerPlayNetworking.send(player, new ChallengePayload(ledger.issue()));
	}

	/**
	 * Asks the player for a report, if the time for it has come.
	 *
	 * <p>The challenge is sent when the player joins and then in this interval. The
	 * client answers every challenge at once - a shorter interval would be a loop of
	 * questions and answers without a new reason.</p>
	 *
	 * @param state the state of the player
	 * @param now the current time
	 */
	private static void askForReport(PlayerState state, long now) {
		if (state.nextChallenge() <= 0 || now < state.nextChallenge()) {
			return;
		}

		ServerPlayer player = ONLINE.get(state.uuid());

		if (player == null) {
			return;
		}

		state.nextChallenge(now + REPORT_INTERVAL_MS);

		rotateChallenge(player);
	}

	/**
	 * The ledger with the random numbers of a player.
	 *
	 * @param uuid the UUID of the player
	 * @return the ledger
	 */
	private static ChallengeLedger ledgerOf(UUID uuid) {
		return LEDGERS.computeIfAbsent(uuid, id -> new ChallengeLedger());
	}

	/**
	 * The gate: decides whether the player may stay on the server.
	 *
	 * <p>This is the fallback for everything that cannot be fixed while the game runs: a
	 * file that the client could not block, a client in the wrong version, or a client
	 * that does not answer at all. The server never touches a file of the player - it
	 * removes the player from the server.</p>
	 *
	 * @param player the player that sent the report
	 * @param state the state of the player
	 * @param status the status of the report
	 * @param modVersion the version of the mod that the player runs
	 */
	private static void checkGate(ServerPlayer player, PlayerState state, String status,
			String modVersion) {
		ScConfig.Data config = ScConfigService.get().config();

		if (!config.allowlistLoaded()) {
			// Without the allow list nothing is checked - a repository that cannot be
			// reached must not throw players out of the server.
			return;
		}

		if (config.isAllowedUsername(state.name) || isAdministrator(config, player)) {
			// The administrators are not checked.
			return;
		}

		ServerGate.Result result = ServerGate.statusOf(status);

		if (result.isAllowed()) {
			result = ServerGate.versionOf(config, modVersion);
		}

		if (result.isAllowed()) {
			return;
		}

		SecureClientAdditions.LOGGER.warn("{} is removed from the server - {}",
				state.name, result.message());

		player.connection.disconnect(Component.literal(result.message()));

		PLAYERS.remove(player.getUUID());
	}

	/**
	 * Compares the reported resource packs, shaders and injections with the allow list.
	 *
	 * <p>The client checks these files itself and blocks them. The server checks them a
	 * second time, so that a client that skips its own check cannot play with a file that
	 * the administrator does not allow.</p>
	 *
	 * <p>The server never touches a file of the player. It reads the report and compares
	 * it with the allow list - the decision is: the player may play or he may not.</p>
	 *
	 * @param player the player that sent the report
	 * @param state the state of the player
	 * @param report the report of the client
	 */
	private static void checkReportedArtefacts(ServerPlayer player, PlayerState state,
			JsonObject report) {
		ScConfig.Data config = ScConfigService.get().config();

		// Ohne Allowlist wird nichts geprueft - mit einer Ausnahme: die
		// Injectionen. Der Client prueft sie auch dann, wenn er die Allowlist
		// nicht lesen konnte, weil eine Injection laeuft, bevor man sie stoppen
		// kann. Der Server muss dasselbe tun.

		if (config.isAllowedUsername(state.name) || isAdministrator(config, player)) {
			// The administrators are not checked.
			return;
		}

		// Der Server prueft genau das, was der Client prueft - mit denselben
		// Schaltern. Ein Administrator, der die Pruefung der Resource Packs
		// abgeschaltet hat, erwartet nicht, dass der Server trotzdem einen Spieler
		// wegen eines Pack wegschickt.
		List<ServerArtefactAudit.Violation> violations = ServerArtefactAudit.all(config,
				ClientReport.resourcePacks(report), ClientReport.shaders(report),
				ClientReport.agents(report)).violations();

		if (violations.isEmpty()) {
			return;
		}

		for (ServerArtefactAudit.Violation violation : violations) {
			SecureClientAdditions.LOGGER.warn("{} has the not allowed {} {} - {}",
					state.name, violation.kind().label(), violation.name(), violation.reason());
		}

		state.reportStatus = "artefact-violation";

		if (!config.kickOnNotAllowedMod()) {
			return;
		}

		ServerArtefactAudit.Violation first = violations.get(0);

		player.connection.disconnect(Component.literal(
				"Secure Client: " + first.kind().label() + " \"" + first.name() + "\" "
						+ first.reason() + ". Bitte entferne die Datei aus dem Spiel und verbinde dich erneut."));

		PLAYERS.remove(player.getUUID());
	}

	/**
	 * Compares the reported mods with the allow list of the mod pack.
	 *
	 * <p>Only the mods of the player are compared: the files of the launcher are the
	 * business of the launcher and may be updated at any time.</p>
	 *
	 * @param player the player that sent the report
	 * @param state the state of the player
	 * @param mods the mods that are loaded
	 */
	private static void checkReportedMods(ServerPlayer player, PlayerState state,
			List<ModReportPayload.ModInfo> mods, List<ModReportPayload.Finding> findings) {
		ScConfig.Data config = ScConfigService.get().config();

		// Der Server prueft genau das, was der Client prueft: eine leere Allowlist
		// heisst "noch nichts konfiguriert" - der Client sperrt dann nichts, und
		// der Server darf den Spieler dafuer auch nicht entfernen.
		if (!ArtefactRules.checksMods(config)) {
			return;
		}

		if (config.isAllowedUsername(state.name) || isAdministrator(config, player)) {
			// The administrators are not checked.
			return;
		}

		for (ModReportPayload.ModInfo mod : mods) {
			ScConfig.AllowedEntry entry = ArtefactRules.findEntry(config.allowedMods(), mod.id(),
					mod.name(), mod.file());

			// Der Besitz wird vom Server berechnet, nicht aus der Angabe des Clients
			// uebernommen: die Angabe kann von einem gefaelschten Client stammen.
			ArtefactOwner owner = ServerReportAudit.effectiveOwner(entry, mod);

			if (owner != ArtefactOwner.PLAYER) {
				continue;
			}

			boolean allowed = entry != null && ArtefactRules.allowsArtefact(entry, mod.file());
			boolean blocked = ArtefactRules.isBlocked(config.blockedKeywords(), mod.id(), mod.name());

			if (allowed && !blocked) {
				continue;
			}

			SecureClientAdditions.LOGGER.warn("{} has the not allowed mod {} in the game", state.name,
					mod.name() == null || mod.name().isBlank() ? mod.id() : mod.name());

			if (config.kickOnNotAllowedMod()) {
				// Der Client hat die Datei nur umbenannt, wenn sie ihm gehoert. Eine
				// Datei, die der Launcher verwaltet, hat er nur gemeldet - dort ist
				// nichts gesperrt worden. Die Meldung muss die Wahrheit sagen,
				// sonst verbindet sich der Spieler wieder und bekommt dieselbe
				// Meldung noch einmal, ohne dass sich etwas geaendert hat.
				boolean renamed = wasBlocked(findings, mod.id(), mod.name());

				String hint = renamed
						? "Sie wurde gesperrt und das Spiel startet neu - bitte verbinde dich danach erneut."
						: "Sie konnte nicht gesperrt werden, weil der Launcher die Datei verwaltet. "
								+ "Bitte entferne sie ueber den Mod-Installer des Launchers.";

				player.connection.disconnect(Component.literal(
						"Secure Client: Die Mod \"" + (mod.name() == null ? mod.id() : mod.name())
								+ "\" ist auf diesem Server nicht erlaubt. " + hint));

				PLAYERS.remove(player.getUUID());
			}

			return;
		}
	}

	/**
	 * Carries out a request of an administrator.
	 *
	 * <p>Only a player who is on the list of the administrators may send such a request,
	 * and only for another player. The check happens here, on the server - a client that
	 * fakes the request has no effect.</p>
	 *
	 * <p>The list of the administrators names the accounts by their UUID. A name can be
	 * taken by another player - on a server in offline mode every player may use every
	 * name - so a request that reaches the other players needs the account, not only the
	 * name. A list that names its members by name alone still works, but the server
	 * writes a warning into its log.</p>
	 *
	 * @param player the player that sent the request
	 * @param payload the request
	 */
	private static void handleAdminAction(ServerPlayer player, AdminActionPayload payload) {
		ScConfig.Data config = ScConfigService.get().config();
		String name = player.getGameProfile().name();

		if (!isAdministrator(config, player)) {
			SecureClientAdditions.LOGGER.warn("{} tried to use the admin menu - but is not an administrator",
					name);
			reply(player, "Du bist auf diesem Server kein Administrator.");
			return;
		}

		AdminActionPayload.Action action = AdminActionPayload.Action.of(payload.action());

		if (action == null) {
			reply(player, "Die Aktion \"" + payload.action() + "\" gibt es nicht.");
			return;
		}

		String targetName = payload.target() == null ? "" : payload.target().trim();

		if (action == AdminActionPayload.Action.LIST) {
			reply(player, listOfOnlinePlayers());
			return;
		}

		if (targetName.isEmpty()) {
			reply(player, "Es muss ein Spieler angegeben werden.");
			return;
		}

		ServerPlayer target = findPlayer(targetName);

		if (target == null) {
			reply(player, "Der Spieler \"" + targetName + "\" ist nicht online.");
			return;
		}

		switch (action) {
			case CLOSE -> {
				if (closePlayer(target)) {
					reply(player, "Das Spiel von " + targetName + " wird geschlossen.");
				} else {
					reply(player, targetName
							+ " hat die Secure Client Additions Mod nicht installiert - das Spiel kann nicht "
							+ "geschlossen werden.");
				}
			}
			case DEACTIVATE -> {
				if (deactivate(target, "deactivated", "Vom Administrator deaktiviert", "permanent", true)) {
					reply(player, "Das ModPack wurde fuer " + targetName + " deaktiviert.");
				} else {
					reply(player, targetName
							+ " hat die Secure Client Additions Mod nicht installiert - der Spieler kann nicht "
							+ "deaktiviert werden.");
				}
			}
			case INFO -> {
				String message = infoOf(target);

				if (ServerPlayNetworking.canSend(target, InfoPayload.TYPE)) {
					ServerPlayNetworking.send(target, new InfoPayload("Secure Client", message));
				}

				reply(player, message);
			}
			default -> {
			}
		}
	}

	/**
	 * Whether the player may use the powers of an administrator.
	 *
	 * <p>The UUID is the proof. A name is only used when the list of the administrators
	 * names its members by name and not by their UUID.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @param player the player
	 * @return whether the player is an administrator
	 */
	public static boolean isAdministrator(ScConfig.Data config, ServerPlayer player) {
		if (config == null || player == null) {
			return false;
		}

		if (config.isAdmin(player.getUUID())) {
			return true;
		}

		if (!config.admins().hasNameOnlyEntries()) {
			return false;
		}

		// The list names its members by name. That is weaker - the name can be taken
		// by another player - but it is what the administrator of the mod pack wrote
		// down. The server says so in its log.
		return config.isAdminByName(player.getGameProfile().name());
	}

	/**
	 * The names of the players that are online.
	 *
	 * @return the names, one per line
	 */
	private static String listOfOnlinePlayers() {
		StringBuilder names = new StringBuilder();

		for (String online : onlinePlayers()) {
			names.append(online).append('\n');
		}

		return names.toString();
	}

	/**
	 * Sends the answer of the server to the administrator.
	 *
	 * <p>The answer does not go into the chat of the player: it belongs to the admin
	 * menu of the client. A client that does not know the payload simply does not see
	 * the answer - the action itself is carried out either way.</p>
	 *
	 * @param player the administrator
	 * @param message the answer
	 */
	private static void reply(ServerPlayer player, String message) {
		if (player == null || message == null) {
			return;
		}

		if (ServerPlayNetworking.canSend(player, AdminReplyPayload.TYPE)) {
			ServerPlayNetworking.send(player, new AdminReplyPayload(message));
			return;
		}

		SecureClientAdditions.LOGGER.info("The answer for {}: {}", player.getGameProfile().name(), message);
	}

	/**
	 * Closes the game of a player.
	 *
	 * @param player the player whose game is closed
	 * @return whether the player could be reached
	 */
	public static boolean closePlayer(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, CloseGamePayload.TYPE)) {
			return false;
		}

		ServerPlayNetworking.send(player, new CloseGamePayload("Das Spiel wird auf Befehl des Servers geschlossen."));
		return true;
	}


	/**
	 * The information about the installation of a player.
	 *
	 * <p>The text is shown in the chat of the server and on the screen of the player - the
	 * admin menu of the client asks for it.</p>
	 *
	 * @param player the player
	 * @return the information
	 */
	public static String infoOf(ServerPlayer player) {
		String name = player.getGameProfile().name();
		Optional<PlayerState> state = state(player.getUUID());

		boolean installed = state.map(PlayerState::modInstalled).orElse(false);
		String modVersion = state.map(PlayerState::modVersion).orElse("-");
		String clientVersion = state.map(PlayerState::clientVersion).orElse("-");
		String clientState = state.map(PlayerState::clientState).orElse("-");
		String reportStatus = state.map(PlayerState::reportStatus).orElse("-");
		String reportDetail = state.map(PlayerState::reportDetail).orElse("");

		ScConfig.Data config = ScConfigService.get().config();
		boolean exempt = config.isAllowedUsername(name);
		boolean admin = isAdministrator(config, player);

		StringBuilder builder = new StringBuilder();
		builder.append("=== Secure Client ===");
		builder.append("\nSpieler: ").append(name);
		builder.append("\nUUID: ").append(player.getUUID());
		builder.append("\nSecure Client installiert: ").append(installed ? "Ja" : "Nein");
		builder.append("\nMod Version: ").append(modVersion);
		builder.append("\nClient Version: ").append(clientVersion);
		builder.append("\nClient Status: ").append(clientState);
		builder.append("\nLetzter Report: ").append(reportStatus);

		if (!reportDetail.isBlank()) {
			builder.append("\nBefund: ").append(reportDetail);
		}

		builder.append("\nAusgenommen von Pruefungen: ").append(exempt ? "Ja" : "Nein");
		builder.append("\nAdministrator: ").append(admin ? "Ja" : "Nein");
		builder.append("\nReports: ").append(AUDIT.reportCount(player.getUUID().toString()));
		builder.append("\nAbgelehnte Reports: ").append(AUDIT.rejectedReports(player.getUUID().toString()));
		builder.append("\nOnline Spieler: ").append(PLAYERS.size());
		builder.append("\nMod Version (Server): ").append(SecureClientAdditions.version());

		return builder.toString();
	}

	/** The player with the given name, if he is online. */
	private static ServerPlayer findPlayer(String name) {
		if (name == null || name.isBlank()) {
			return null;
		}

		for (ServerPlayer player : ONLINE.values()) {
			if (player.getGameProfile().name().equalsIgnoreCase(name.trim())) {
				return player;
			}
		}

		return null;
	}

	/** The names of the players that are online. */
	public static List<String> onlinePlayers() {
		List<String> names = new java.util.ArrayList<>();

		for (ServerPlayer player : ONLINE.values()) {
			names.add(player.getGameProfile().name());
		}

		java.util.Collections.sort(names);
		return List.copyOf(names);
	}

	/** Reads the report of the client. */
	private static JsonObject parse(String json) {
		return ClientReport.parse(json);
	}

	/** Reads a text out of the report. */
	private static String string(JsonObject object, String key) {
		return ClientReport.string(object, key);
	}

	/** Reads the list of the mods out of the report. */
	private static List<ModReportPayload.ModInfo> mods(JsonObject report) {
		return ClientReport.mods(report);
	}

	/**
	 * The findings of the check, as the client reported them.
	 *
	 * <p>They say what the client did with every file: a file of the player that is not
	 * allowed was renamed ({@code BLOCK}), a file that the launcher manages was only
	 * reported ({@code REPORT}). The server needs that to tell the player the truth: a
	 * file that was only reported was <em>not</em> blocked.</p>
	 *
	 * @param report the report of the client
	 * @return the findings of the check
	 */
	private static List<ModReportPayload.Finding> findings(JsonObject report) {
		return ClientReport.findings(report);
	}

	/**
	 * Whether the client has blocked the given mod.
	 *
	 * <p>A mod that the client only reported - because the launcher manages the place it
	 * lies in - was <em>not</em> blocked. The server must not tell the player the
	 * opposite: the file would still be there the next time the game starts, and the
	 * player would not understand why the same message appears again.</p>
	 *
	 * @param findings the findings of the check
	 * @param id the id of the mod
	 * @param name the name of the mod
	 * @return whether the file was renamed by the client
	 */
	private static boolean wasBlocked(List<ModReportPayload.Finding> findings, String id, String name) {
		for (ModReportPayload.Finding finding : findings) {
			if (finding == null) {
				continue;
			}

			if (!"BLOCK".equalsIgnoreCase(finding.action())) {
				continue;
			}

			if (id != null && id.equals(finding.id())) {
				return true;
			}

			if (name != null && !name.isBlank() && name.equals(finding.name())) {
				return true;
			}
		}

		return false;
	}

	public static Optional<PlayerState> state(UUID uuid) {
		return Optional.ofNullable(PLAYERS.get(uuid));
	}

	public static Map<UUID, PlayerState> players() {
		return Map.copyOf(PLAYERS);
	}

	public static String nameOf(ServerPlayer player) {
		return player.getGameProfile().name();
	}

	private static ServerPlayer findPlayer(MinecraftServer server, UUID uuid) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.getUUID().equals(uuid)) {
				return player;
			}
		}

		return null;
	}
}
