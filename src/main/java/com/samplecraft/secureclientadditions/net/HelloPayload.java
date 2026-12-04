package com.samplecraft.secureclientadditions.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Sent by the client as soon as it joins a server. The server uses it to detect players that do
 * not have the mod installed and to learn the client side state of the mod.
 *
 * @param modVersion    version of the "Secure Client Additions" mod
 * @param clientVersion version of Minecraft the client is running
 * @param username      name of the joining player
 * @param state         short, human readable summary of the client side checks
 */
public record HelloPayload(String modVersion, String clientVersion, String username, String state)
		implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<HelloPayload> TYPE = new CustomPacketPayload.Type<>(ScNetwork.HELLO_ID);
	public static final StreamCodec<FriendlyByteBuf, HelloPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, HelloPayload::modVersion,
			ByteBufCodecs.STRING_UTF8, HelloPayload::clientVersion,
			ByteBufCodecs.STRING_UTF8, HelloPayload::username,
			ByteBufCodecs.STRING_UTF8, HelloPayload::state,
			HelloPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
