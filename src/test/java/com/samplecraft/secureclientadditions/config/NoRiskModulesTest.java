package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
		assertTrue(NoRiskModules.ALL.contains("ZOOM"));
		assertTrue(NoRiskModules.ALL.contains("FREE_LOOK"));
		assertTrue(NoRiskModules.ALL.contains("FULL_BRIGHT"));
		assertTrue(NoRiskModules.ALL.contains("NO_FOG"));
	}

	/**
	 * The enum of the server API renamed four of its constants. The old names must not be sent
	 * over the network, because the client does not know them anymore.
	 */
	@Test
	void theOldNamesOfTheEnumAreNotSent() {
		assertFalse(NoRiskModules.ALL.contains("ZOOM_MODULE"));
		assertFalse(NoRiskModules.ALL.contains("FREE_LOOK_MODULE"));
		assertFalse(NoRiskModules.ALL.contains("FULL_BRIGHT_MODULE"));
		assertFalse(NoRiskModules.ALL.contains("NO_FOG_MODULE"));
	}

	@Test
	void theNamesOfTheEnumAreAccepted() {
		assertEquals("ZOOM", NoRiskModules.canonical("ZOOM").orElseThrow());
		assertEquals("ZOOM", NoRiskModules.canonical("zoom").orElseThrow());
	}

	/**
	 * A mod pack that was written for an older version of the server API uses the old names of
	 * the enum. They are still accepted, but they are normalised to the new names.
	 */
	@Test
	void theOldNamesOfTheEnumAreNormalised() {
		assertEquals("ZOOM", NoRiskModules.canonical("ZOOM_MODULE").orElseThrow());
		assertEquals("FREE_LOOK", NoRiskModules.canonical("FREE_LOOK_MODULE").orElseThrow());
		assertEquals("FULL_BRIGHT", NoRiskModules.canonical("FULL_BRIGHT_MODULE").orElseThrow());
		assertEquals("NO_FOG", NoRiskModules.canonical("NO_FOG_MODULE").orElseThrow());
	}

	@Test
	void theNamesOfTheModulesAreAccepted() {
		assertEquals("ZOOM", NoRiskModules.canonical("ZoomModule").orElseThrow());
		assertEquals("FREE_LOOK", NoRiskModules.canonical("FreeLookModule").orElseThrow());
		assertEquals("FULL_BRIGHT", NoRiskModules.canonical("FullBright").orElseThrow());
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

		assertEquals(List.of("ZOOM", "FREE_LOOK"), modules);
		assertEquals(List.of(), NoRiskModules.canonicalAll(null));
	}
}
