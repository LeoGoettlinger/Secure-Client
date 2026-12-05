package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import org.junit.jupiter.api.Test;

/**
 * Tests for the payload of the official NoRisk Client server API.
 */
class NoRiskPayloadTest {
	@Test
	void thePayloadUsesTheFormatOfTheServerApi() {
		NoRiskPayload payload = NoRiskPayload.moduleDeactivate(List.of("ZOOM", "FREE_LOOK"));

		JsonObject json = JsonParser.parseString(payload.json()).getAsJsonObject();

		assertEquals("module_deactivate", json.get("type").getAsString());
		assertTrue(json.has("packetId"));
		assertTrue(json.has("payloadJson"));

		JsonObject inner = JsonParser.parseString(json.get("payloadJson").getAsString()).getAsJsonObject();

		assertEquals(2, inner.getAsJsonArray("modules").size());
		assertEquals("ZOOM", inner.getAsJsonArray("modules").get(0).getAsString());
		assertEquals("FREE_LOOK", inner.getAsJsonArray("modules").get(1).getAsString());
	}

	@Test
	void everyPacketHasItsOwnId() {
		String first = NoRiskPayload.moduleDeactivate(List.of("ZOOM")).json();
		String second = NoRiskPayload.moduleDeactivate(List.of("ZOOM")).json();

		assertTrue(!first.equals(second));
	}

	@Test
	void theChannelIsTheChannelOfTheNoRiskClient() {
		assertEquals("norisk", NoRiskPayload.CHANNEL.getNamespace());
		assertEquals("main", NoRiskPayload.CHANNEL.getPath());
	}

	/**
	 * The official server API writes the json of the packet directly into the payload. A codec
	 * that writes a length in front of the json would break the packet, because the client reads
	 * all remaining bytes and parses them as json.
	 */
	@Test
	void theCodecWritesTheJsonWithoutALengthInFront() {
		NoRiskPayload payload = NoRiskPayload.moduleDeactivate(List.of("ZOOM"));
		ByteBuf buffer = Unpooled.buffer();

		NoRiskPayload.CODEC.encode(buffer, payload);

		byte[] bytes = new byte[buffer.readableBytes()];
		buffer.readBytes(bytes);

		assertEquals(payload.json(), new String(bytes, StandardCharsets.UTF_8));
		assertEquals('{', (char) bytes[0]);
	}

	@Test
	void theCodecReadsAllRemainingBytes() {
		String json = "{\"type\":\"module_deactivate\"}";
		ByteBuf buffer = Unpooled.buffer();
		buffer.writeBytes(json.getBytes(StandardCharsets.UTF_8));

		NoRiskPayload payload = NoRiskPayload.CODEC.decode(buffer);

		assertEquals(json, payload.json());
		assertEquals(0, buffer.readableBytes());
	}
}
