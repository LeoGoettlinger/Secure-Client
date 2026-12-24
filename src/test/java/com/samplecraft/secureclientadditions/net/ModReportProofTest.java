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
 * <p>The proof is the hash of the random number of the server and of everything the
 * server decides on. A report that was recorded cannot be used a second time that way,
 * and a list that was changed after the fact does not have the right proof any more.</p>
 */
class ModReportProofTest {
	/** The mods of a report. */
	private static final List<ModReportPayload.ModInfo> MODS = List.of(
			new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "aaa", "LAUNCHER",
					"sodium-WpLMZKBh.jar"),
			new ModReportPayload.ModInfo("hackclient", "Hack Client", "1.0.0", "bbb", "PLAYER",
					"hackclient.jar"));

	/** The version of the protocol that the client speaks. */
	private static final String PROTOCOL = ModReportPayload.PROTOCOL_VERSION;

	/** The status of the check of the client. */
	private static final String STATUS = ModReportPayload.Status.OK.id();

	/** The version of the mod that the player runs. */
	private static final String VERSION = "1.1.9";

	/** The proof of a report with the given mods. */
	private static String proof(String nonce, List<ModReportPayload.ModInfo> mods) {
		return ModReportProof.compute(nonce, PROTOCOL, STATUS, VERSION, mods, List.of(), List.of(),
				List.of());
	}

	/** Whether a proof fits the given mods. */
	private static boolean matches(String nonce, String proof,
			List<ModReportPayload.ModInfo> mods) {
		return ModReportProof.matches(nonce, proof, PROTOCOL, STATUS, VERSION, mods, List.of(),
				List.of(), List.of());
	}

	@Test
	void theProofIsTheSameForTheSameList() {
		assertEquals(proof("nonce", MODS), proof("nonce", MODS));
	}

	@Test
	void theOrderOfTheModsDoesNotMatter() {
		List<ModReportPayload.ModInfo> reversed = List.of(MODS.get(1), MODS.get(0));

		assertEquals(proof("nonce", MODS), proof("nonce", reversed));
	}

	@Test
	void anotherNonceGivesAnotherProof() {
		assertNotEquals(proof("nonce", MODS), proof("other", MODS));
	}

	@Test
	void anotherListGivesAnotherProof() {
		List<ModReportPayload.ModInfo> changed = List.of(
				new ModReportPayload.ModInfo("sodium", "Sodium", "0.6.0", "ccc", "LAUNCHER",
						"sodium-WpLMZKBh.jar"),
				MODS.get(1));

		assertNotEquals(proof("nonce", MODS), proof("nonce", changed));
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

		assertNotEquals(proof("nonce", MODS), proof("nonce", changed),
				"der Name der Datei gehoert in den Beweis");
	}

	@Test
	void theProofFitsTheListItWasMadeFor() {
		assertTrue(matches("nonce", proof("nonce", MODS), MODS));
	}

	@Test
	void aRecordedProofDoesNotFitAnotherConnection() {
		String proof = proof("nonce", MODS);

		assertFalse(matches("other", proof, MODS));
	}

	@Test
	void anEmptyProofIsNeverRight() {
		assertFalse(matches("nonce", "", MODS));
		assertFalse(matches("nonce", null, MODS));
	}

	/**
	 * The version of the protocol belongs to the proof.
	 *
	 * <p>The server decides with it: a report of an old client does not name the
	 * resource packs, the shaders and the injections. A version that could be changed on
	 * the way would let such a report pass as a new one.</p>
	 */
	@Test
	void anotherProtocolGivesAnotherProof() {
		String proof = proof("nonce", MODS);

		assertNotEquals(proof, ModReportProof.compute("nonce", "1", STATUS, VERSION, MODS,
				List.of(), List.of(), List.of()),
				"die Version des Protokolls gehoert in den Beweis");

		assertFalse(ModReportProof.matches("nonce", proof, "1", STATUS, VERSION, MODS, List.of(),
				List.of(), List.of()),
				"eine geaenderte Version des Protokolls darf nicht passen");
	}

	/**
	 * The status of the check belongs to the proof.
	 *
	 * <p>The server lets a player play only when the status says that the client passed
	 * its own checks. A status that could be changed on the way would turn a report
	 * that says that something could not be blocked into one that says the opposite.</p>
	 */
	@Test
	void anotherStatusGivesAnotherProof() {
		String proof = proof("nonce", MODS);

		assertNotEquals(proof, ModReportProof.compute("nonce", PROTOCOL,
				ModReportPayload.Status.FAILED.id(), VERSION, MODS, List.of(), List.of(), List.of()),
				"der Status der Pruefung gehoert in den Beweis");

		assertFalse(ModReportProof.matches("nonce", proof, PROTOCOL,
				ModReportPayload.Status.FAILED.id(), VERSION, MODS, List.of(), List.of(), List.of()),
				"ein geaenderter Status darf nicht passen");
	}

	/**
	 * The version of the mod belongs to the proof.
	 *
	 * <p>The mod pack names the version of the mod that it wants. A version that could be
	 * changed on the way would let an old client pass the check of the version.</p>
	 */
	@Test
	void anotherModVersionGivesAnotherProof() {
		String proof = proof("nonce", MODS);

		assertNotEquals(proof, ModReportProof.compute("nonce", PROTOCOL, STATUS, "1.0.0", MODS,
				List.of(), List.of(), List.of()),
				"die Version der Mod gehoert in den Beweis");

		assertFalse(ModReportProof.matches("nonce", proof, PROTOCOL, STATUS, "1.0.0", MODS,
				List.of(), List.of(), List.of()),
				"eine geaenderte Version der Mod darf nicht passen");
	}
}
