package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import com.samplecraft.secureclientadditions.AllowlistArtefacts;
import com.samplecraft.secureclientadditions.AllowlistWriter;
import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the whole way of the allow list draft.
 *
 * <p>This is the way the administrator uses it: the draft is written into the
 * {@code allowlist.json} of the mod pack repository, the repository is read by the client
 * and by the server, and the server checks the report of the player against it. If the
 * draft loses something on the way, the mod pack is broken for every player.</p>
 */
public class DraftRoundTripTest {
	/** An allow list with the settings of the mod pack, as the repository has it. */
	private static final String ALLOWLIST_MIT_EINSTELLUNGEN = """
			{
			  "_comment": ["Allowlist des Secure Client Additions."],
			  "mods": [],
			  "resourcePacks": [],
			  "shaders": [],
			  "agents": [],
			  "blockedKeywords": ["wurst", "meteorclient"],
			  "restoreMissingFiles": true,
			  "kickOnNotAllowedMod": false
			}
			""";

	/** An allow list with a mod that has no owner. */
	private static final String ALLOWLIST_MIT_EINER_MOD_OHNE_BESITZER = """
			{
			  "mods": [{"id": "eigen", "name": "Eigen", "sha256": "abc",
			             "file": "files/mods/eigen.jar", "target": "eigen.jar"}],
			  "resourcePacks": [], "shaders": [], "agents": []
			}
			""";

	/** An allow list with one mod in it. */
	private static final String ALLOWLIST_MIT_EINER_MOD = """
			{
			  "mods": [{"id": "alt", "name": "Alt", "sha256": "abc"}],
			  "resourcePacks": [],
			  "shaders": [],
			  "agents": [],
			  "blockedKeywords": ["wurst"]
			}
			""";

	/** A file of the player. */
	private static AllowlistArtefacts.File datei(String name, String hash) {
		return new AllowlistArtefacts.File(name, hash, name);
	}

	/** Reads a draft as the configuration of the mod pack. */
	private static ScConfig.Data configOf(String draft) {
		return ScConfig.merge("{}", draft, "[]", "[]", "[]");
	}

	@Test
	public void derEntwurfWirdAlsAllowlistGelesen() {
		String draft = AllowlistArtefacts.toDraft(
				"[{\"id\":\"sodium\",\"name\":\"Sodium\",\"sha256\":\"abc\",\"target\":\"sodium.jar\"}]",
				AllowlistArtefacts.toJson(AllowlistArtefacts.resourcePacks(
						List.of(datei("gut.zip", "hash-pack")), List.of())),
				AllowlistArtefacts.toJson(AllowlistArtefacts.shaders(
						List.of(datei("gut-shader.zip", "hash-shader")), List.of())),
				AllowlistArtefacts.toJson(AllowlistArtefacts.agents(
						List.of(datei("gut-agent.jar", "hash-agent")), List.of())));

		ScConfig.Data config = configOf(draft);

		assertTrue(config.allowlistLoaded(), "der Entwurf muss als Allowlist gelesen werden");
		assertEquals(1, config.allowedMods().size(), "die Mod muss in der Allowlist stehen");
		assertEquals(1, config.allowedResourcePacks().size(), "der Pack muss in der Allowlist stehen");
		assertEquals(1, config.allowedShaders().size(), "der Shader muss in der Allowlist stehen");
		assertEquals(1, config.allowedAgents().size(), "die Injection muss in der Allowlist stehen");
	}

	@Test
	public void derEntwurfBehaeltDieEinstellungenDerAllowlist() {
		// Die Allowlist des ModPacks traegt nicht nur die vier Listen: sie traegt
		// auch die Blockliste und die Einstellungen des ModPacks. Ein Entwurf, der
		// nur die vier Listen traegt, wuerde beim Einfuegen alles andere loeschen -
		// und die Blockliste waere weg.
		String allowlist = ALLOWLIST_MIT_EINSTELLUNGEN;

		String draft = AllowlistArtefacts.toDraft(allowlist, "[]", "[]", "[]", "[]");

		ScConfig.Data config = configOf(draft);

		assertEquals(List.of("wurst", "meteorclient"), config.blockedKeywords(),
				"die Blockliste darf nicht verloren gehen");
		assertTrue(config.restoreMissingFiles(),
				"die Einstellung fuer die fehlenden Dateien muss bleiben");
		assertFalse(config.kickOnNotAllowedMod(),
				"die Einstellung fuer die Spieler mit einem Verstoss muss bleiben");
		assertTrue(draft.contains("_comment"),
				"der Kommentar der Datei muss erhalten bleiben");
	}

	@Test
	public void derEntwurfErsetztDieVierListenUndLaesstDenRestStehen() {
		String allowlist = ALLOWLIST_MIT_EINER_MOD;

		String draft = AllowlistArtefacts.toDraft(allowlist,
				"[{\"id\":\"neu\",\"name\":\"Neu\",\"sha256\":\"def\"}]", "[]", "[]", "[]");

		ScConfig.Data config = configOf(draft);

		assertEquals(1, config.allowedMods().size(), "der Entwurf hat die Mods ersetzt");
		assertEquals("neu", config.allowedMods().get(0).id(), "die neue Mod steht im Entwurf");
		assertEquals(List.of("wurst"), config.blockedKeywords(),
				"die Blockliste steht noch da");
	}

	@Test
	public void eineKaputteListeNimmtDemEntwurfNichtsAnderes() {
		// Die Liste der Mods in der Datei ist kaputt. Der Entwurf darf sie nicht
		// durch eine leere Liste ersetzen: der Administrator wuerde es nicht
		// sehen, und die Blockliste des ModPacks waere auch weg.
		String allowlist = """
				{
				  "mods": "kaputt",
				  "resourcePacks": [], "shaders": [], "agents": [],
				  "blockedKeywords": ["wurst"],
				  "restoreMissingFiles": true
				}
				""";

		String draft = AllowlistArtefacts.toDraft(allowlist, "[]", "[]", "[]", "[]");

		ScConfig.Data config = configOf(draft);

		assertTrue(config.blockedKeywords().contains("wurst"),
				"die Blockliste des ModPacks bleibt erhalten");
		assertTrue(config.restoreMissingFiles(),
				"die Einstellung des ModPacks bleibt erhalten");
		assertTrue(draft.contains("\"mods\": \"kaputt\""),
				"die kaputte Liste steht unveraendert im Entwurf: " + draft);
	}

	@Test
	public void einEintragOhneBesitzerBleibtDemModPackGehoeren() {
		// Ein Eintrag ohne Besitzer gehoert dem ModPack - so liest der Client
		// ihn. Der Entwurf darf daraus keinen Launcher-Eintrag machen: der Client
		// wuerde die Datei dann nicht mehr installieren und nicht mehr pruefen.
		String allowlist = ALLOWLIST_MIT_EINER_MOD_OHNE_BESITZER;

		// So geht es im Client: der Entwurf der Mods wird aus der Allowlist
		// gebaut und ersetzt dann die Liste in der Datei.
		ScConfig.Data vorher = configOf(allowlist);

		String draft = AllowlistArtefacts.toDraft(allowlist,
				AllowlistWriter.toJson(AllowlistWriter.entries(List.of(), vorher.allowedMods())),
				"[]", "[]", "[]");

		ScConfig.Data config = configOf(draft);

		assertEquals(1, config.allowedMods().size(), "die Mod muss erhalten bleiben");
		assertTrue(config.allowedMods().get(0).isModPackOwned(),
				"ein Eintrag ohne Besitzer gehoert dem ModPack");
		assertEquals("files/mods/eigen.jar", config.allowedMods().get(0).file(),
				"die Datei im Repository muss erhalten bleiben");
	}

	@Test
	public void einEintragDesEntwurfsErlaubtDieDateiDesSpielers() {
		// Das ist der Sinn des Entwurfs: der Pack des Spielers steht danach in
		// der Allowlist und wird nicht mehr gesperrt.
		String draft = AllowlistArtefacts.toDraft("[]",
				AllowlistArtefacts.toJson(AllowlistArtefacts.resourcePacks(
						List.of(datei("gut.zip", "hash-pack")), List.of())),
				"[]", "[]");

		ScConfig.Data config = configOf(draft);

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "",
						"hash-pack", "player", "gut.zip")),
				config.allowedResourcePacks());

		assertTrue(result.isClean(), "der Pack des Entwurfs muss erlaubt sein");
	}

	@Test
	public void einVorhandenerEintragBleibtImEntwurfErlaubt() {
		// Der Administrator hat einen Pack des ModPacks in der Allowlist. Der
		// Entwurf muss ihn unveraendert uebernehmen - mit der Datei im Repository,
		// damit der Client sie weiterhin holen kann.
		ScConfig.AllowedEntry imRepo = new ScConfig.AllowedEntry("gut.zip", "", "", "hash-pack",
				"", "files/resourcepacks/gut.zip", "gut.zip", "", "modpack", false);

		String draft = AllowlistArtefacts.toDraft("[]",
				AllowlistArtefacts.toJson(AllowlistArtefacts.resourcePacks(
						List.of(datei("gut.zip", "hash-pack")), List.of(imRepo))),
				"[]", "[]");

		ScConfig.Data config = configOf(draft);

		assertEquals(1, config.allowedResourcePacks().size(), "der Eintrag darf nicht doppelt kommen");
		assertEquals("files/resourcepacks/gut.zip", config.allowedResourcePacks().get(0).file(),
				"die Datei im Repository muss erhalten bleiben");

		ServerArtefactAudit.Result result = ServerArtefactAudit.resourcePacks(
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "",
						"hash-pack", "player", "gut.zip")),
				config.allowedResourcePacks());

		assertTrue(result.isClean(), "der Pack muss erlaubt bleiben");
	}

	@Test
	public void eineInjectionDesEntwurfsBleibtVerboten() {
		// Die Injectionen sind eine Negativliste: ein Eintrag im Entwurf heisst
		// "diese Injection ist erlaubt". Ohne Eintrag ist jede Injection ein
		// Verstoss.
		String draft = AllowlistArtefacts.toDraft("[]", "[]", "[]", "[]");

		ScConfig.Data config = configOf(draft);

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				List.of(), List.of(),
				List.of(new ModReportPayload.ArtefactInfo("Injection", "agent.jar", "",
						"hash", "player", "agent.jar")));

		assertEquals(1, result.violations().size(), "ohne Eintrag ist jede Injection verboten");
	}

	@Test
	public void eineInjectionDesEntwurfsIstErlaubt() {
		String draft = AllowlistArtefacts.toDraft("[]", "[]", "[]",
				AllowlistArtefacts.toJson(AllowlistArtefacts.agents(
						List.of(datei("agent.jar", "hash")), List.of())));

		ScConfig.Data config = configOf(draft);

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				List.of(), List.of(),
				List.of(new ModReportPayload.ArtefactInfo("Injection", "agent.jar", "",
						"hash", "player", "agent.jar")));

		assertTrue(result.isClean(), "die Injection des Entwurfs muss erlaubt sein");
	}

	@Test
	public void derEntwurfBehaeltDieEintraegeDesModpacks() {
		// Der Entwurf baut die Allowlist des ModPacks um. Was drin steht, muss
		// drin bleiben - der Administrator verliert sonst die Eintraege des
		// offiziellen Packs.
		ScConfig.Data vorher = configOf("{\"mods\":[{\"id\":\"nrc-mini\",\"name\":\"nrc-mini\","
				+ "\"owner\":\"launcher\",\"url\":\"https://example.org/nrc-mini.jar\"}],"
				+ "\"resourcePacks\":[{\"name\":\"gut.zip\",\"sha256\":\"hash-pack\","
				+ "\"target\":\"gut.zip\",\"owner\":\"modpack\","
				+ "\"file\":\"files/resourcepacks/gut.zip\"}]}");

		String draft = AllowlistArtefacts.toDraft(
				"[{\"id\":\"nrc-mini\",\"name\":\"nrc-mini\",\"owner\":\"launcher\","
						+ "\"url\":\"https://example.org/nrc-mini.jar\"}]",
				AllowlistArtefacts.toJson(AllowlistArtefacts.resourcePacks(
						List.of(), vorher.allowedResourcePacks())),
				"[]", "[]");

		ScConfig.Data nachher = configOf(draft);

		assertEquals(1, nachher.allowedMods().size(), "die Mod des ModPacks muss bleiben");
		assertEquals("https://example.org/nrc-mini.jar", nachher.allowedMods().get(0).url(),
				"die Adresse der Mod muss bleiben");
		assertEquals(1, nachher.allowedResourcePacks().size(), "der Pack muss bleiben");
		assertEquals("files/resourcepacks/gut.zip",
				nachher.allowedResourcePacks().get(0).file(),
				"die Datei im Repository muss bleiben");
	}

	@Test
	public void derReportDesClientsPasstZurAllowlistDesEntwurfs() {
		// Der ganze Weg: der Entwurf wird die Allowlist, der Client meldet
		// seine Dateien, und der Server darf keinen Verstoss finden.
		String draft = AllowlistArtefacts.toDraft("[]",
				AllowlistArtefacts.toJson(AllowlistArtefacts.resourcePacks(
						List.of(datei("gut.zip", "hash-pack")), List.of())),
				"[]", "[]");

		ScConfig.Data config = configOf(draft);

		ModReportPayload payload = ModReportPayload.report("Spieler", ModReportPayload.Status.OK,
				"1.1.9", "26.3", List.of(), List.of(), "nonce", "beweis",
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "gut.zip", "",
						"hash-pack", "player", "gut.zip")),
				List.of(), List.of());

		JsonObject report = ClientReport.parse(payload.json());

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				ClientReport.resourcePacks(report), ClientReport.shaders(report),
				ClientReport.agents(report));

		assertTrue(result.isClean(), "der Report des Clients passt zur Allowlist des Entwurfs");
	}

	@Test
	public void einFremderPackWirdVomServerGefunden() {
		// Und umgekehrt: ein Pack, der nicht im Entwurf steht, ist ein Verstoss.
		String draft = AllowlistArtefacts.toDraft("[]",
				AllowlistArtefacts.toJson(AllowlistArtefacts.resourcePacks(
						List.of(datei("gut.zip", "hash-pack")), List.of())),
				"[]", "[]");

		ScConfig.Data config = configOf(draft);

		ServerArtefactAudit.Result result = ServerArtefactAudit.all(config,
				List.of(new ModReportPayload.ArtefactInfo("Resource Pack", "fremd.zip", "",
						"hash", "player", "fremd.zip")),
				List.of(), List.of());

		assertFalse(result.isClean(), "ein fremder Pack muss gefunden werden");
	}
}
