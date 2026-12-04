package com.samplecraft.secureclientadditions.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Sent by the server to deactivate a client. The client shows a full screen "ban / deactivated"
 * screen that contains the reason and the duration of the deactivation.
 *
 * @param mode      {@code ban} or {@code deactivation}
 * @param reason    human readable reason
 * @param duration  human readable duration, e.g. {@code permanent} or {@code 7d}
 * @param permanent {@code true} when the deactivation never expires
 */
public record BanPayload(String mode, String reason, String duration, boolean permanent)
		implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BanPayload> TYPE = new CustomPacketPayload.Type<>(ScNetwork.BAN_ID);
	public static final StreamCodec<FriendlyByteBuf, BanPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, BanPayload::mode,
			ByteBufCodecs.STRING_UTF8, BanPayload::reason,
			ByteBufCodecs.STRING_UTF8, BanPayload::duration,
			ByteBufCodecs.BOOL, BanPayload::permanent,
			BanPayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
