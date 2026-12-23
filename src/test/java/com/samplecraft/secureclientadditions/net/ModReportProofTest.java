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
			new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER",
					"sodium-WpLMZKBh.jar"),
			new ModReportPayload.ModInfo("hackclient", "Hack Client", "1.0.0", "bbb", "PLAYER",
					"hackclient.jar"));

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
				new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "ccc", "LAUNCHER",
						"sodium-WpLMZKBh.jar"),
				MODS.get(1));

		assertNotEquals(ModReportProof.compute("nonce", MODS), ModReportProof.compute("nonce", changed));
	}

	/**
	 * The name of the file belongs to the proof.
	 *
	 * <p>The allow list may name a file and not only a mod. The server decides with the
	 * name of the file whether the file on the disk is the file that the allow list
	 * allows. A name that is not covered by the proof could be changed on the way - the
	 * server would then check a file that the client never reported.</p>
	 */
	@Test
	void anotherFileNameGivesAnotherProof() {
		List<ModReportPayload.ModInfo> changed = List.of(
				new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER",
						"evil.jar"),
				MODS.get(1));

		assertNotEquals(ModReportProof.compute("nonce", MODS), ModReportProof.compute("nonce", changed),
				"der Name der Datei gehoert in den Beweis");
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
