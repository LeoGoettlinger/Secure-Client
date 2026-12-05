package com.samplecraft.secureclientadditions.server;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.NoRiskModules;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;
import com.samplecraft.secureclientadditions.net.BanPayload;
import com.samplecraft.secureclientadditions.net.HelloPayload;
import com.samplecraft.secureclientadditions.net.NoRiskPayload;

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
	private static final long CONFIG_WAIT_TICKS = 20L * 30L;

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

		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
			ServerPlayer player = listener.getPlayer();

			if (player != null) {
				PLAYERS.put(player.getUUID(), new PlayerState(player.getUUID(), nameOf(player),
						System.currentTimeMillis()));
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
			ServerPlayer player = listener.getPlayer();

			if (player != null) {
				PLAYERS.remove(player.getUUID());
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
