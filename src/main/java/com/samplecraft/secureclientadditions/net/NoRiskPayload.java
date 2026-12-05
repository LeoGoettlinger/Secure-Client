package com.samplecraft.secureclientadditions.net;

import java.util.List;
import java.util.UUID;

import io.netty.buffer.ByteBuf;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The payload of the official NoRisk Client server API.
 *
 * <p>The NoRisk Client listens on the channel {@code norisk:main}. Every packet on that channel
 * is a json object with the type, the id of the packet and the payload itself:</p>
 *
 * <pre>
 * { "type": "module_deactivate", "packetId": "…", "payloadJson": "{\"modules\":[\"ZOOM_MODULE\"]}" }
 * </pre>
 *
 * <p>The mod sends this packet to switch off the modules that the mod pack does not allow. The
 * payload is only sent to clients that registered the channel, so a Minecraft client without the
 * NoRisk Client is never affected.</p>
 *
 * @param json the complete json of the packet
 */
public record NoRiskPayload(String json) implements CustomPacketPayload {
	/** The channel of the NoRisk Client. */
	public static final Identifier CHANNEL = Identifier.fromNamespaceAndPath("norisk", "main");

	/** The type of the payload on the NoRisk channel. */
	public static final CustomPacketPayload.Type<NoRiskPayload> TYPE = new CustomPacketPayload.Type<>(CHANNEL);

	/** The codec writes the json as an utf8 string. */
	public static final StreamCodec<ByteBuf, NoRiskPayload> CODEC = ByteBufCodecs.STRING_UTF8
			.map(NoRiskPayload::new, NoRiskPayload::json);

	/**
	 * Builds the packet that switches off the given modules.
	 *
	 * @param modules the names of the modules in the notation of the official server API
	 */
	public static NoRiskPayload moduleDeactivate(List<String> modules) {
		StringBuilder names = new StringBuilder();

		for (int i = 0; i < modules.size(); i++) {
			if (i > 0) {
				names.append(',');
			}

			names.append('"').append(modules.get(i)).append('"');
		}

		String payloadJson = "{\"modules\":[" + names + "]}";
		String json = "{\"type\":\"module_deactivate\""
				+ ",\"packetId\":\"" + UUID.randomUUID() + "\""
				+ ",\"payloadJson\":\"" + payloadJson.replace("\"", "\\\"") + "\"}";

		return new NoRiskPayload(json);
	}

	/**
	 * Registers the payload on the NoRisk channel. The payload is sent by the server, the
	 * registration is needed on both sides because the client and the server run the same jar.
	 */
	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
	}

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
