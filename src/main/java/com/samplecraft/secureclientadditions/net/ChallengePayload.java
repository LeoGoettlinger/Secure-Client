package com.samplecraft.secureclientadditions.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The challenge of the server.
 *
 * <p>The server sends it when the player joins. The client answers with its report about
 * its own installation and with the proof that belongs to this number - see
 * {@link ModReportProof}. A report that was recorded cannot be used a second time that
 * way.</p>
 *
 * @param nonce the random number of the server
 */
public record ChallengePayload(String nonce) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<ChallengePayload> TYPE =
			new CustomPacketPayload.Type<>(ScNetwork.CHALLENGE_ID);
	public static final StreamCodec<FriendlyByteBuf, ChallengePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, ChallengePayload::nonce,
			ChallengePayload::new
	);

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
