package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.samplecraft.secureclientadditions.config.ScConfig;

import org.junit.jupiter.api.Test;

/**
 * Tests the check of the installed artefacts against the allow list.
 *
 * <p>The check changes nothing: a file that does not fit is reported with the reason and with
 * the instruction how the player changes it himself. Where a file lies and who put it there
 * does not matter - only whether it fits the allow list. An entry that is optional may be
 * missing; installed, it has to fit like every other entry.</p>
 */
class ArtefactCheckerTest {
	/** A mod that is not in the allow list is reported - and its file stays untouched. */
	@Test
	void aModThatIsNotAllowedIsReportedAndNotTouched() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("hack-client.jar");
		Files.write(file, "hack".getBytes(StandardCharsets.UTF_8));

		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "optional": true } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config,
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Hack Client", "hackclient", "1.0.0",
						"", file)),
				List.of(), List.of(), List.of());

		assertEquals(1, result.violations().size());
		ArtefactChecker.Violation violation = result.violations().get(0);
		assertEquals(InstalledArtefacts.Kind.MOD, violation.kind());
		assertEquals("hackclient", violation.id());
		assertTrue(violation.reason().contains("Allowlist"), violation.reason());
		assertTrue(violation.fix().contains("hack-client.jar"), violation.fix());
		assertTrue(Files.exists(file), "The check touched the file");
		assertEquals("hack", Files.readString(file, StandardCharsets.UTF_8));
	}

	/** A mod that fits the allow list - name, version and hash - is no violation. */
	@Test
	void anAllowedModPasses() {
		String hash = "a".repeat(64);

		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "version": "0.6.0",
					"sha256": "%s", "target": "sodium-0.6.0.jar" } ] }
				""".formatted(hash));

		ArtefactChecker.Result result = ArtefactChecker.check(config,
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", "0.6.0", hash,
						Path.of("sodium-0.6.0.jar"))),
				List.of(), List.of(), List.of());

		assertTrue(result.isClean(), result.violations().toString());
		assertEquals(List.of("Sodium"), result.allowed());
	}

	/** A file whose hash does not fit the entry is reported as changed. */
	@Test
	void aChangedFileIsReported() {
		String expected = "a".repeat(64);
		String actual = "b".repeat(64);

		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "sha256": "%s" } ] }
				""".formatted(expected));

		ArtefactChecker.Result result = ArtefactChecker.check(config,
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", "0.6.0", actual,
						Path.of("sodium-0.6.0.jar"))),
				List.of(), List.of(), List.of());

		assertEquals(1, result.violations().size());
		ArtefactChecker.Violation violation = result.violations().get(0);
		assertEquals(expected, violation.expectedHash());
		assertEquals(actual, violation.actualHash());
		assertTrue(violation.reason().contains("veraendert"), violation.reason());
		assertTrue(violation.fix().contains("wieder her"), violation.fix());
	}

	/** A mod in the wrong version is reported with the version it has to be. */
	@Test
	void aWrongVersionIsReported() {
		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "version": "0.6.0" } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config,
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", "0.5.0", "",
						Path.of("sodium-0.5.0.jar"))),
				List.of(), List.of(), List.of());

		assertEquals(1, result.violations().size());
		ArtefactChecker.Violation violation = result.violations().get(0);
		assertEquals("falsche Version", violation.reason());
		assertEquals("0.6.0", violation.expectedVersion());
		assertTrue(violation.fix().contains("0.6.0"), violation.fix());
	}

	/** A name on the block list is a violation even when the allow list names the mod. */
	@Test
	void aBlockedNameIsReported() {
		ScConfig.Data config = config("""
				{ "mods": [ { "id": "cheatclient", "name": "Cheat Client" } ],
				  "blockedKeywords": [ "cheat" ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config,
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Cheat Client", "cheatclient", "1.0.0",
						"", Path.of("cheat-client.jar"))),
				List.of(), List.of(), List.of());

		assertEquals(1, result.violations().size());
		assertTrue(result.violations().get(0).reason().contains("Blockliste"),
				result.violations().get(0).reason());
	}

	/** A required entry that is not installed is reported as missing. */
	@Test
	void aMissingRequiredModIsReported() {
		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "version": "0.6.0",
					"target": "sodium-0.6.0.jar" } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(), List.of(),
				List.of(), List.of());

		assertEquals(1, result.violations().size());
		ArtefactChecker.Violation violation = result.violations().get(0);
		assertEquals("fehlt", violation.reason());
		assertNull(violation.file());
		assertTrue(violation.fix().contains("sodium-0.6.0.jar"), violation.fix());
		assertTrue(violation.fix().contains("0.6.0"), violation.fix());
	}

	/** An optional entry may be missing - that is not a problem. */
	@Test
	void aMissingOptionalModIsNoViolation() {
		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "optional": true } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(), List.of(),
				List.of(), List.of());

		assertTrue(result.isClean(), result.violations().toString());
	}

	/** An optional entry that is installed has to fit like every other entry. */
	@Test
	void anInstalledOptionalModHasToFit() {
		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "optional": true,
					"sha256": "%s" } ] }
				""".formatted("a".repeat(64)));

		ArtefactChecker.Result result = ArtefactChecker.check(config,
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Sodium", "sodium", "0.6.0",
						"b".repeat(64), Path.of("sodium-0.6.0.jar"))),
				List.of(), List.of(), List.of());

		assertEquals(1, result.violations().size());
		assertTrue(result.violations().get(0).reason().contains("veraendert"),
				result.violations().get(0).reason());
	}

	/**
	 * Every file in the resource pack folder counts - activated or not.
	 *
	 * <p>The check gets the whole folder as its list (that is what
	 * {@code InstalledArtefacts.resourcePacks()} delivers), so a pack that is only lying
	 * there is checked exactly like the active one.</p>
	 */
	@Test
	void aResourcePackThatIsNotAllowedIsReported() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path file = directory.resolve("fancy.zip");
		Files.write(file, "pack".getBytes(StandardCharsets.UTF_8));

		ScConfig.Data config = config("{ }");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(),
				List.of(artefact(InstalledArtefacts.Kind.RESOURCE_PACK, "Fancy Pack", "", "",
						"", file)),
				List.of(), List.of());

		assertEquals(1, result.violations().size());
		ArtefactChecker.Violation violation = result.violations().get(0);
		assertEquals(InstalledArtefacts.Kind.RESOURCE_PACK, violation.kind());
		assertTrue(violation.fix().contains("resourcepacks"), violation.fix());
		assertTrue(Files.exists(file), "The check touched the file");
	}

	/**
	 * A shader that the allow list names passes - by the name of its file.
	 *
	 * <p>For the packs and the shaders the name of the entry is the name of the file:
	 * that is the only name a file in the folder has.</p>
	 */
	@Test
	void anAllowedShaderPasses() {
		ScConfig.Data config = config("""
				{ "shaders": [ { "name": "complementary.zip",
					"target": "complementary.zip" } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(), List.of(),
				List.of(artefact(InstalledArtefacts.Kind.SHADER, "complementary.zip", "", "", "",
						Path.of("complementary.zip"))),
				List.of());

		assertTrue(result.isClean(), result.violations().toString());
	}

	/** An injection that the allow list does not permit is reported. */
	@Test
	void anInjectionThatIsNotAllowedIsReported() {
		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "optional": true } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(), List.of(),
				List.of(),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "evil-agent.jar", "evil-agent.jar",
						"", "", Path.of("evil-agent.jar"))));

		assertEquals(1, result.violations().size());
		ArtefactChecker.Violation violation = result.violations().get(0);
		assertEquals(InstalledArtefacts.Kind.AGENT, violation.kind());
		assertTrue(violation.fix().contains("-javaagent"), violation.fix());
	}

	/** The logging configuration option of the launcher is allowed by name. */
	@Test
	void theLog4jConfigurationOfTheLauncherIsAllowed() {
		ScConfig.Data config = config("""
				{ "agents": [ { "name": "log4j" } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(), List.of(),
				List.of(),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "log4j",
						"-Dlog4j2.configurationFile=/launcher/log4j2.xml", "", "", null)));

		assertTrue(result.isClean(), result.violations().toString());
	}

	/**
	 * A name-only entry names the option - not an agent file of the same stem. Without
	 * this rule {@code log4j.jar} would slip through the entry {@code log4j} that
	 * permits the launcher option.
	 */
	@Test
	void anAgentFileNamedLikeTheLog4jOptionIsReported() {
		ScConfig.Data config = config("""
				{ "agents": [ { "name": "log4j" } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(), List.of(),
				List.of(),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "log4j.jar",
						"/spiel/log4j.jar", "", "abc123", Path.of("log4j.jar"))));

		assertEquals(1, result.violations().size(), result.violations().toString());
	}

	/** A name-only entry with the full file name still allows exactly that file. */
	@Test
	void aNamedAgentFileIsAllowedByItsFullName() {
		ScConfig.Data config = config("""
				{ "agents": [ { "name": "erlaubter-agent.jar" } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config, List.of(), List.of(),
				List.of(),
				List.of(artefact(InstalledArtefacts.Kind.AGENT, "erlaubter-agent.jar",
						"/spiel/erlaubter-agent.jar", "", "abc123",
						Path.of("erlaubter-agent.jar"))));

		assertTrue(result.isClean(), result.violations().toString());
	}

	/** The mod itself is never a violation, whatever the allow list says. */
	@Test
	void theModItselfIsNeverReported() {
		ScConfig.Data config = config("""
				{ "mods": [ { "id": "sodium", "name": "Sodium", "optional": true } ] }
				""");

		ArtefactChecker.Result result = ArtefactChecker.check(config,
				List.of(artefact(InstalledArtefacts.Kind.MOD, "Secure Client Additions",
						"secureclientadditions", "1.0.0", "", Path.of("secure-client.jar"))),
				List.of(), List.of(), List.of());

		assertTrue(result.isClean(), result.violations().toString());
		assertEquals(List.of("Secure Client Additions"), result.allowed());
	}

	/**
	 * Only the packs of the player are reported.
	 *
	 * <p>Die Packs, die der Server schickt, liegen im Download-Ordner des Spiels und
	 * gehoeren dem Server. Ein Server, der ein Pack schickt, darf nicht durch die
	 * Pruefung eines Clients kaputtgemacht werden. Kopiert der Spieler ein solches
	 * Pack in den Resource-Pack-Ordner, ist es eine Datei des Spielers - und dann
	 * wird sie geprueft wie jede andere.</p>
	 */
	@Test
	void onlyThePacksOfThePlayerAreReported() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path pack = directory.resolve("complement.zip");
		Files.write(pack, "pack".getBytes(StandardCharsets.UTF_8));

		List<InstalledArtefacts.Artefact> artefacts = InstalledArtefacts.resourcePacksIn(directory);

		assertEquals(1, artefacts.size());
		assertEquals("complement.zip", artefacts.get(0).name());
		assertEquals(pack.toAbsolutePath().normalize(), artefacts.get(0).file());
	}

	/** A file that is not a resource pack is not a resource pack. */
	@Test
	void aFileThatIsNoZipIsNoResourcePack() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Files.write(directory.resolve("notes.txt"), "text".getBytes(StandardCharsets.UTF_8));

		assertTrue(InstalledArtefacts.resourcePacksIn(directory).isEmpty());
	}

	/** Every file in the shader folder is a shader - the name of the file is used. */
	@Test
	void everyFileInTheShaderFolderIsAShader() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path shader = directory.resolve("complementary.zip");
		Files.write(shader, "shader".getBytes(StandardCharsets.UTF_8));

		List<InstalledArtefacts.Artefact> artefacts = InstalledArtefacts.shadersIn(directory);

		assertEquals(1, artefacts.size());
		assertEquals(InstalledArtefacts.Kind.SHADER, artefacts.get(0).kind());
		assertEquals("complementary.zip", artefacts.get(0).name());
	}

	/** Builds the configuration of the mod pack from the text of its allow list. */
	private static ScConfig.Data config(String allowlistJson) {
		return ScConfig.merge(null, allowlistJson, null, null, null);
	}

	/** An installed artefact, as the game reads it. */
	private static InstalledArtefacts.Artefact artefact(InstalledArtefacts.Kind kind, String name,
			String id, String version, String sha256, Path file) {
		return new InstalledArtefacts.Artefact(kind, name, id, version, sha256, file);
	}
}
