package com.samplecraft.secureclientadditions.server;

import java.util.Optional;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.net.CloseGamePayload;
import com.samplecraft.secureclientadditions.net.InfoPayload;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;

/**
 * The only two commands of the mod: {@code /sc close} and {@code /sc info}.
 *
 * <p>There is deliberately no configuration command - every setting lives in the external mod pack
 * repository.</p>
 */
public final class ScCommands {
	private ScCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext,
			Commands.CommandSelection selection) {
		dispatcher.register(
				Commands.literal("sc")
						.then(Commands.literal("close")
								.executes(context -> close(context.getSource(), null))
								.then(Commands.argument("player", EntityArgument.player())
										.executes(context -> close(context.getSource(), EntityArgument.getPlayer(context, "player")))))
						.then(Commands.literal("info")
								.executes(context -> info(context.getSource(), null))
								.then(Commands.argument("player", EntityArgument.player())
										.executes(context -> info(context.getSource(), EntityArgument.getPlayer(context, "player")))))
		);
	}

	private static int close(CommandSourceStack source, ServerPlayer target) throws CommandSyntaxException {
		ServerPlayer player = target;

		if (player == null) {
			ServerPlayer self = source.getPlayer();

			if (self == null) {
				source.sendFailure(Component.literal("Es muss ein Spieler angegeben werden: /sc close <Spieler>"));
				return 0;
			}

			player = self;
		} else if (!isOperator(source) && !isSelf(source, player)) {
			source.sendFailure(Component.literal("Dafuer fehlen dir die Rechte."));
			return 0;
		}

		if (!ServerPlayNetworking.canSend(player, CloseGamePayload.TYPE)) {
			source.sendFailure(Component.literal(player.getGameProfile().name()
					+ " hat die Secure Client Additions Mod nicht installiert - das Spiel kann nicht geschlossen werden."));
			return 0;
		}

		ServerPlayNetworking.send(player, new CloseGamePayload("Das Spiel wird auf Befehl des Servers geschlossen."));

		String name = player.getGameProfile().name();
		source.sendSuccess(() -> Component.literal("Das Spiel von " + name + " wird geschlossen."), true);

		return 1;
	}

	private static int info(CommandSourceStack source, ServerPlayer target) throws CommandSyntaxException {
		ServerPlayer player = target;

		if (player == null) {
			ServerPlayer self = source.getPlayer();

			if (self == null) {
				source.sendFailure(Component.literal("Es muss ein Spieler angegeben werden: /sc info <Spieler>"));
				return 0;
			}

			player = self;
		} else if (!isOperator(source) && !isSelf(source, player)) {
			source.sendFailure(Component.literal("Dafuer fehlen dir die Rechte."));
			return 0;
		}

		String message = buildInfo(source.getServer(), player);
		source.sendSuccess(() -> Component.literal(message), false);

		if (ServerPlayNetworking.canSend(player, InfoPayload.TYPE)) {
			ServerPlayNetworking.send(player, new InfoPayload("Secure Client", message));
		}

		return 1;
	}

	/** Builds the information text that is shown in the chat and on the client screen. */
	public static String buildInfo(MinecraftServer server, ServerPlayer player) {
		String name = player.getGameProfile().name();
		Optional<ScServer.PlayerState> state = ScServer.state(player.getUUID());

		boolean installed = state.map(ScServer.PlayerState::modInstalled).orElse(false);
		String modVersion = state.map(ScServer.PlayerState::modVersion).orElse("-");
		String clientVersion = state.map(ScServer.PlayerState::clientVersion).orElse("-");
		String clientState = state.map(ScServer.PlayerState::clientState).orElse("-");

		int online = server.getPlayerList() == null ? 0 : server.getPlayerList().getPlayers().size();
		boolean exempt = com.samplecraft.secureclientadditions.config.ScConfigService.get().config().isAllowedUsername(name);

		return "=== Secure Client ==="
				+ "\nSpieler: " + name
				+ "\nUUID: " + player.getUUID()
				+ "\nSecure Client installiert: " + (installed ? "Ja" : "Nein")
				+ "\nMod Version: " + modVersion
				+ "\nClient Version: " + clientVersion
				+ "\nClient Status: " + clientState
				+ "\nAusgenommen von Pruefungen: " + (exempt ? "Ja" : "Nein")
				+ "\nOnline Spieler: " + online
				+ "\nMod Version (Server): " + SecureClientAdditions.version();
	}

	private static boolean isSelf(CommandSourceStack source, ServerPlayer player) {
		ServerPlayer self = source.getPlayer();
		return self != null && self.getUUID().equals(player.getUUID());
	}

	/**
	 * Whether the source has the permission level of a game master (operator level 2).
	 */
	private static boolean isOperator(CommandSourceStack source) {
		return source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS));
	}
}
