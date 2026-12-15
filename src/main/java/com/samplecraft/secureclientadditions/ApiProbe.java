package com.samplecraft.secureclientadditions;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Temporary probe that finds out which chat API of the server exists in this version of
 * Minecraft. Every call that does not exist produces a compiler error, so one build shows
 * the whole picture.
 */
public final class ApiProbe {
	private ApiProbe() {
	}

	public static void probe(ServerPlayer player) {
		player.sendSystemMessage(Component.literal("probe"));
		player.sendChatMessage(Component.literal("probe"));
		player.sendMessage(Component.literal("probe"));
		player.displayClientMessage(Component.literal("probe"), false);
		player.connection.sendSystemMessage(Component.literal("probe"));
	}
}
