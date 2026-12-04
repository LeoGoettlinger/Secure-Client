package com.samplecraft.secureclientadditions.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Sent by the server to show information about the server and the mod on the client
 * (server side {@code /sc info} command).
 *
 * @param title   headline of the information screen
 * @param message body of the information screen
 */
public record InfoPayload(String title, String message) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<InfoPayload> TYPE = new CustomPacketPayload.Type<>(ScNetwork.INFO_ID);
	public static final StreamCodec<FriendlyByteBuf, InfoPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, InfoPayload::title,
			ByteBufCodecs.STRING_UTF8, InfoPayload::message,
			InfoPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
