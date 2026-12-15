package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests the proof of the report of the client.
 *
 * <p>The proof is the hash of the random number of the server and the list of the mods.
 * A report that was recorded cannot be used a second time that way, and a list that was
 * changed after the fact does not have the right proof any more.</p>
 */
class ModReportProofTest {
	/** The mods of a report. */
	private static final List<ModReportPayload.ModInfo> MODS = List.of(
			new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER"),
			new ModReportPayload.ModInfo("hackclient", "Hack Client", "1.0.0", "bbb", "PLAYER"));

	@Test
	void theProofIsTheSameForTheSameList() {
		assertEquals(ModReportProof.compute("nonce", MODS), ModReportProof.compute("nonce", MODS));
	}

	@Test
	void theOrderOfTheModsDoesNotMatter() {
		List<ModReportPayload.ModInfo> reversed = List.of(MODS.get(1), MODS.get(0));

		assertEquals(ModReportProof.compute("nonce", MODS), ModReportProof.compute("nonce", reversed));
	}

	@Test
	void anotherNonceGivesAnotherProof() {
		assertNotEquals(ModReportProof.compute("nonce", MODS), ModReportProof.compute("other", MODS));
	}

	@Test
	void anotherListGivesAnotherProof() {
		List<ModReportPayload.ModInfo> changed = List.of(
				new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "ccc", "LAUNCHER"),
				MODS.get(1));

		assertNotEquals(ModReportProof.compute("nonce", MODS), ModReportProof.compute("nonce", changed));
	}

	@Test
	void theProofFitsTheListItWasMadeFor() {
		assertTrue(ModReportProof.matches("nonce", MODS, ModReportProof.compute("nonce", MODS)));
	}

	@Test
	void aRecordedProofDoesNotFitAnotherConnection() {
		String proof = ModReportProof.compute("nonce", MODS);

		assertFalse(ModReportProof.matches("other", MODS, proof));
	}

	@Test
	void anEmptyProofIsNeverRight() {
		assertFalse(ModReportProof.matches("nonce", MODS, ""));
		assertFalse(ModReportProof.matches("nonce", MODS, null));
	}
}
