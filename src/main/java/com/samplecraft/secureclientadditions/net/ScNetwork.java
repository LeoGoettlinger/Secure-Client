package com.samplecraft.secureclientadditions.net;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.minecraft.resources.Identifier;

/**
 * Registration of all custom payloads used by the mod.
 *
 * <p>The client and the server run the very same jar, therefore every payload type is registered
 * on both sides (the registries are side independent).</p>
 */
public final class ScNetwork {
	public static final Identifier HELLO_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "hello");
	public static final Identifier BAN_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "ban");
	public static final Identifier CLOSE_GAME_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "close_game");
	public static final Identifier INFO_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "info");

	private ScNetwork() {
	}

	public static void registerPayloads() {
		PayloadTypeRegistry.serverboundPlay().register(HelloPayload.TYPE, HelloPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BanPayload.TYPE, BanPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CloseGamePayload.TYPE, CloseGamePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(InfoPayload.TYPE, InfoPayload.CODEC);

		// The channel of the official NoRisk Client server API.
		NoRiskPayload.register();
	}
}
