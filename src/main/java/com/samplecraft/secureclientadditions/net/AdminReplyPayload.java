package com.samplecraft.secureclientadditions.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The answer of the server to a request of the administrator of a client.
 *
 * <p>The server does not write into the chat of the player: the chat of the server is not
 * under the control of the mod, and the answer of the server belongs to the admin menu.
 * The answer is therefore sent as a payload of its own and shown in the admin menu.</p>
 *
 * <p>The payload is backward compatible: a client that does not know it simply does not
 * show the answer. The server sends it only to clients that registered the channel.</p>
 *
 * @param message the text of the answer
 */
public record AdminReplyPayload(String message) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<AdminReplyPayload> TYPE =
			new CustomPacketPayload.Type<>(ScNetwork.ADMIN_REPLY_ID);
	public static final StreamCodec<FriendlyByteBuf, AdminReplyPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, AdminReplyPayload::message,
			AdminReplyPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
