package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for the modules of the official NoRisk Client server API.
 */
class NoRiskModulesTest {
	@Test
	void everyModuleOfTheServerApiIsKnown() {
		assertEquals(13, NoRiskModules.ALL.size());
		assertTrue(NoRiskModules.ALL.contains("ZOOM_MODULE"));
		assertTrue(NoRiskModules.ALL.contains("FREE_LOOK_MODULE"));
		assertTrue(NoRiskModules.ALL.contains("FULL_BRIGHT_MODULE"));
		assertTrue(NoRiskModules.ALL.contains("NO_FOG_MODULE"));
	}

	@Test
	void theNamesOfTheEnumAreAccepted() {
		assertEquals("ZOOM_MODULE", NoRiskModules.canonical("ZOOM_MODULE").orElseThrow());
		assertEquals("ZOOM_MODULE", NoRiskModules.canonical("zoom_module").orElseThrow());
	}

	@Test
	void theNamesOfTheModulesAreAccepted() {
		assertEquals("ZOOM_MODULE", NoRiskModules.canonical("ZoomModule").orElseThrow());
		assertEquals("FREE_LOOK_MODULE", NoRiskModules.canonical("FreeLookModule").orElseThrow());
		assertEquals("FULL_BRIGHT_MODULE", NoRiskModules.canonical("FullBright").orElseThrow());
		assertEquals("TIME_CHANGER", NoRiskModules.canonical("time changer").orElseThrow());
	}

	@Test
	void unknownModulesAreIgnored() {
		assertTrue(NoRiskModules.canonical("KillAura").isEmpty());
		assertTrue(NoRiskModules.canonical("").isEmpty());
		assertTrue(NoRiskModules.canonical(null).isEmpty());
	}

	@Test
	void aListIsNormalisedAndKeepsTheOrder() {
		List<String> modules = NoRiskModules.canonicalAll(
				List.of("zoom", "ZoomModule", "unknown", "free look module"));

		assertEquals(List.of("ZOOM_MODULE", "FREE_LOOK_MODULE"), modules);
		assertEquals(List.of(), NoRiskModules.canonicalAll(null));
	}
}
