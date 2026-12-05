package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/**
 * Tests for the payload of the official NoRisk Client server API.
 */
class NoRiskPayloadTest {
	@Test
	void thePayloadUsesTheFormatOfTheServerApi() {
		NoRiskPayload payload = NoRiskPayload.moduleDeactivate(List.of("ZOOM_MODULE", "FREE_LOOK_MODULE"));

		JsonObject json = JsonParser.parseString(payload.json()).getAsJsonObject();

		assertEquals("module_deactivate", json.get("type").getAsString());
		assertTrue(json.has("packetId"));
		assertTrue(json.has("payloadJson"));

		JsonObject inner = JsonParser.parseString(json.get("payloadJson").getAsString()).getAsJsonObject();

		assertEquals(2, inner.getAsJsonArray("modules").size());
		assertEquals("ZOOM_MODULE", inner.getAsJsonArray("modules").get(0).getAsString());
		assertEquals("FREE_LOOK_MODULE", inner.getAsJsonArray("modules").get(1).getAsString());
	}

	@Test
	void everyPacketHasItsOwnId() {
		String first = NoRiskPayload.moduleDeactivate(List.of("ZOOM_MODULE")).json();
		String second = NoRiskPayload.moduleDeactivate(List.of("ZOOM_MODULE")).json();

		assertTrue(!first.equals(second));
	}

	@Test
	void theChannelIsTheChannelOfTheNoRiskClient() {
		assertEquals("norisk", NoRiskPayload.CHANNEL.getNamespace());
		assertEquals("main", NoRiskPayload.CHANNEL.getPath());
	}
}
