package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the whole way of a report: the client builds it, the server reads it and checks
 * it.
 *
 * <p>The report is the only thing the server knows about the installation of the player.
 * If a part of it does not survive the way, the server would check something that the
 * client never said.</p>
 */
public class ReportRoundTripTest {
	/** A mod of the player. */
	private static ModReportPayload.ModInfo mod(String id, String hash, String file) {
		return new ModReportPayload.ModInfo(id, id, "1.0", hash, file);
	}

	/** A file of the player. */
	private static ModReportPayload.ArtefactInfo artefakt(String kind, String name, String hash,
			String file) {
		return new ModReportPayload.ArtefactInfo(kind, name, "", hash, file);
	}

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

	/** The proof of a report with the given mods and resource packs. */
	private static String proof(String nonce, List<ModReportPayload.ModInfo> mods,
			List<ModReportPayload.ArtefactInfo> packs) {
		return ModReportProof.compute(nonce, PROTOCOL, STATUS, VERSION, mods, packs, List.of(),
				List.of());
	}

	/** Whether a proof fits the given mods. */
	private static boolean matches(String nonce, String proof,
			List<ModReportPayload.ModInfo> mods) {
		return ModReportProof.matches(nonce, proof, PROTOCOL, STATUS, VERSION, mods, List.of(),
				List.of(), List.of());
	}

	/** Whether a proof fits the given mods and resource packs. */
	private static boolean matches(String nonce, String proof,
			List<ModReportPayload.ModInfo> mods, List<ModReportPayload.ArtefactInfo> packs) {
		return ModReportProof.matches(nonce, proof, PROTOCOL, STATUS, VERSION, mods, packs,
				List.of(), List.of());
	}

	@Test
	public void dieModsKommenBeimServerAn() {
		ModReportPayload payload = ModReportPayload.report("Spieler",
				ModReportPayload.Status.OK, "1.1.9", "26.3",
				List.of(mod("sodium", "abc", "sodium.jar")),
				List.of(), "nonce", proof("nonce", List.of(mod("sodium", "abc", "sodium.jar"))));

		JsonObject report = ClientReport.parse(payload.json());

		assertEquals(1, ClientReport.mods(report).size());
		assertEquals("sodium", ClientReport.mods(report).get(0).id());
		assertEquals("sodium.jar", ClientReport.mods(report).get(0).file());
	}

	@Test
	public void dieDreiListenKommenBeimServerAn() {
		ModReportPayload payload = ModReportPayload.report("Spieler",
				ModReportPayload.Status.OK, "1.1.9", "26.3",
				List.of(), List.of(), "nonce", "beweis",
				List.of(artefakt("Resource Pack", "pack.zip", "abc", "pack.zip")),
				List.of(artefakt("Shader", "shader.zip", "def", "shader.zip")),
				List.of(artefakt("Injection", "agent.jar", "ghi", "agent.jar")));

		JsonObject report = ClientReport.parse(payload.json());

		assertEquals(1, ClientReport.resourcePacks(report).size());
		assertEquals("pack.zip", ClientReport.resourcePacks(report).get(0).name());
		assertEquals("abc", ClientReport.resourcePacks(report).get(0).sha256());

		assertEquals(1, ClientReport.shaders(report).size());
		assertEquals("shader.zip", ClientReport.shaders(report).get(0).name());

		assertEquals(1, ClientReport.agents(report).size());
		assertEquals("agent.jar", ClientReport.agents(report).get(0).name());
	}

	@Test
	public void derBeweisPasstZuDenMods() {
		List<ModReportPayload.ModInfo> mods = List.of(mod("sodium", "abc", "sodium.jar"));
		String proof = proof("nonce", mods);

		assertTrue(matches("nonce", proof, mods), "der Beweis muss passen");
	}

	@Test
	public void derBeweisPasstZuDenArtefakten() {
		List<ModReportPayload.ModInfo> mods = List.of(mod("sodium", "abc", "sodium.jar"));
		List<ModReportPayload.ArtefactInfo> packs = List.of(artefakt("Resource Pack", "pack.zip",
				"abc", "pack.zip"));

		String proof = proof("nonce", mods, packs);

		assertTrue(matches("nonce", proof, mods, packs), "der Beweis muss passen");
	}

	@Test
	public void eineGeaenderteListePasstNichtMehr() {
		List<ModReportPayload.ModInfo> mods = List.of(mod("sodium", "abc", "sodium.jar"));
		List<ModReportPayload.ArtefactInfo> packs = List.of(artefakt("Resource Pack", "pack.zip",
				"abc", "pack.zip"));

		String proof = proof("nonce", mods, packs);

		// Die Liste wurde auf dem Weg geaendert - der Beweis passt nicht mehr.
		List<ModReportPayload.ArtefactInfo> geaendert = List.of(artefakt("Resource Pack",
				"pack.zip", "abc", "evil-pack.zip"));

		assertFalse(matches("nonce", proof, mods, geaendert),
				"eine geaenderte Liste darf nicht passen");
	}

	@Test
	public void eineGeaenderteListeMachtDenServerMisstrauisch() {
		// Der Server berechnet den Beweis aus dem Report, das er bekommen hat.
		// Stimmt er nicht, wird der Report nicht angenommen.
		List<ModReportPayload.ModInfo> mods = List.of(mod("sodium", "abc", "sodium.jar"));
		String proof = proof("nonce", mods);

		List<ModReportPayload.ArtefactInfo> erfunden = List.of(artefakt("Resource Pack",
				"evil.zip", "abc", "evil.zip"));

		assertFalse(matches("nonce", proof, mods, erfunden),
				"eine erfundene Liste darf nicht passen");
	}

	@Test
	public void derServerFindtDenNichtErlaubtenPack() {
		ModReportPayload payload = ModReportPayload.report("Spieler",
				ModReportPayload.Status.OK, "1.1.9", "26.3",
				List.of(), List.of(), "nonce", "beweis",
				List.of(artefakt("Resource Pack", "evil-pack.zip", "abc", "evil-pack.zip")),
				List.of(), List.of());

		JsonObject report = ClientReport.parse(payload.json());

		ScConfig.AllowedEntry erlaubt = new ScConfig.AllowedEntry("gut.zip", "gut.zip", "", "abc",
				"", "", "gut.zip", "", "modpack", false);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				ClientReport.resourcePacks(report), List.of(erlaubt));

		assertEquals(2, result.violations().size(),
				"der Server muss den nicht erlaubten Pack finden und den fehlenden "
						+ "erlaubten Pack melden");
	}

	@Test
	public void derServerFindtDieNichtErlaubteInjection() {
		ModReportPayload payload = ModReportPayload.report("Spieler",
				ModReportPayload.Status.OK, "1.1.9", "26.3",
				List.of(), List.of(), "nonce", "beweis",
				List.of(), List.of(), List.of(artefakt("Injection", "evil-agent.jar", "abc",
						"evil-agent.jar")));

		JsonObject report = ClientReport.parse(payload.json());

		ServerArtefactAudit.Result result = ServerArtefactAudit.agents(
				ClientReport.agents(report), List.of());

		assertEquals(1, result.violations().size(), "der Server muss die Injection finden");
	}
}
