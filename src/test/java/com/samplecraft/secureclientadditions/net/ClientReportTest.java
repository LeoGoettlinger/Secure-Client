package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

/**
 * Tests the reading of the report of the client.
 *
 * <p>The report is the piece of JSON that the client sends to the server. Every field
 * of it has to be read - a field that is forgotten would be a file that the server
 * cannot judge. These tests use the reports that the client really sends.</p>
 */
class ClientReportTest {
	/** The report of a client with one allowed mod and one file of the player. */
	private static final String REPORT = """
			{
			  "mods": [
			    {"id": "sodium", "name": "Sodium", "version": "0.6.0", "sha256": "aaa",
			     "owner": "LAUNCHER", "file": "sodium-WpLMZKBh.jar"},
			    {"id": "waypoints", "name": "Waypoints", "version": "1.2.3", "sha256": "bbb",
			     "owner": "PLAYER", "file": "waypoints-1.2.3.jar"}
			  ],
			  "findings": [
			    {"kind": "MOD", "id": "waypoints", "name": "Waypoints", "version": "1.2.3",
			     "sha256": "bbb", "owner": "PLAYER", "action": "BLOCK",
			     "reason": "nicht in der Allowlist", "path": "/mods/waypoints-1.2.3.jar"}
			  ]
			}
			""";

	/**
	 * The name of the file belongs to the report.
	 *
	 * <p>The allow list may name a file and not only a mod. Only with the name of the
	 * file can the server tell whether the file on the disk is the file that the allow
	 * list allows - a file that only carries the name of an allowed mod is a different
	 * file.</p>
	 */
	@Test
	void theNameOfTheFileIsRead() {
		JsonObject report = ClientReport.parse(REPORT);

		assertTrue(report != null, "der Report wurde gelesen");

		List<ModReportPayload.ModInfo> mods = ClientReport.mods(report);

		assertEquals(2, mods.size(), "beide Mods stehen im Report");

		ModReportPayload.ModInfo sodium = mods.get(0);

		assertEquals("sodium", sodium.id());
		assertEquals("Sodium", sodium.name());
		assertEquals("0.6.0", sodium.version());
		assertEquals("aaa", sodium.sha256());
		assertEquals("LAUNCHER", sodium.owner());
		assertEquals("sodium-WpLMZKBh.jar", sodium.file());
		assertTrue(sodium.hasFile(), "der Name der Datei ist bekannt");

		ModReportPayload.ModInfo waypoints = mods.get(1);

		assertEquals("waypoints-1.2.3.jar", waypoints.file());
		assertEquals("PLAYER", waypoints.owner());
	}

	/** The findings of the check are read with all their fields. */
	@Test
	void theFindingsAreRead() {
		List<ModReportPayload.Finding> findings = ClientReport.findings(ClientReport.parse(REPORT));

		assertEquals(1, findings.size(), "es gibt einen Fund");

		ModReportPayload.Finding finding = findings.get(0);

		assertEquals("MOD", finding.kind());
		assertEquals("waypoints", finding.id());
		assertEquals("Waypoints", finding.name());
		assertEquals("1.2.3", finding.version());
		assertEquals("bbb", finding.sha256());
		assertEquals("PLAYER", finding.owner());
		assertEquals("BLOCK", finding.action());
		assertEquals("nicht in der Allowlist", finding.reason());
		assertEquals("/mods/waypoints-1.2.3.jar", finding.path());
	}

	/**
	 * A report that cannot be read does not throw.
	 *
	 * <p>The report comes from the network. A client that sends nonsense must not
	 * bring the server down.</p>
	 */
	@Test
	void aBrokenReportDoesNotThrow() {
		assertNull(ClientReport.parse("kein json"), "kaputtes json wird nicht gelesen");
		assertNull(ClientReport.parse("[]"), "eine Liste ist kein Report");
		assertNull(ClientReport.parse(""), "ein leerer Text ist kein Report");

		assertTrue(ClientReport.mods(null).isEmpty(), "ohne Report gibt es keine Mods");
		assertTrue(ClientReport.findings(null).isEmpty(), "ohne Report gibt es keine Funde");

		JsonObject ohne = ClientReport.parse("{}");

		assertTrue(ClientReport.mods(ohne).isEmpty(), "ohne Mods gibt es keine Mods");
		assertTrue(ClientReport.findings(ohne).isEmpty(), "ohne Funde gibt es keine Funde");
	}

	/**
	 * A field that is missing becomes an empty text - not a crash.
	 *
	 * <p>An older client sends fewer fields. The server has to be able to read such a
	 * report.</p>
	 */
	@Test
	void aMissingFieldBecomesAnEmptyText() {
		JsonObject report = ClientReport.parse("{\"mods\": [{\"id\": \"sodium\"}]}");

		List<ModReportPayload.ModInfo> mods = ClientReport.mods(report);

		assertEquals(1, mods.size());
		assertEquals("sodium", mods.get(0).id());
		assertEquals("", mods.get(0).name());
		assertEquals("", mods.get(0).file());
		assertTrue(!mods.get(0).hasFile(), "ohne Datei ist der Name nicht bekannt");
	}
}
