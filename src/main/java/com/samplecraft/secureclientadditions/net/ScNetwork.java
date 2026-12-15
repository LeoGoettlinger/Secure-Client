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
	public static final Identifier MOD_REPORT_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "mod_report");
	public static final Identifier ADMIN_ACTION_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "admin_action");
	public static final Identifier CHALLENGE_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "challenge");
	public static final Identifier ADMIN_REPLY_ID = Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "admin_reply");

	private ScNetwork() {
	}

	public static void registerPayloads() {
		PayloadTypeRegistry.serverboundPlay().register(HelloPayload.TYPE, HelloPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BanPayload.TYPE, BanPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CloseGamePayload.TYPE, CloseGamePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(InfoPayload.TYPE, InfoPayload.CODEC);

		// The report of the client about its own installation and the requests of the
		// administrator of a client.
		ModReportPayload.register();
		PayloadTypeRegistry.serverboundPlay().register(AdminActionPayload.TYPE, AdminActionPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ChallengePayload.TYPE, ChallengePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(AdminReplyPayload.TYPE, AdminReplyPayload.CODEC);

		// The channel of the official NoRisk Client server API.
		NoRiskPayload.register();
	}
}
