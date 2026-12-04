package com.samplecraft.secureclientadditions.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Sent by the server to close the game of a player (server side {@code /sc close} command).
 *
 * @param message message that is shown before the game is closed
 */
public record CloseGamePayload(String message) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<CloseGamePayload> TYPE = new CustomPacketPayload.Type<>(ScNetwork.CLOSE_GAME_ID);
	public static final StreamCodec<FriendlyByteBuf, CloseGamePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, CloseGamePayload::message,
			CloseGamePayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
