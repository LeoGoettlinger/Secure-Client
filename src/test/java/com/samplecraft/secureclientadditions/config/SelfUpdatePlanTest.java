package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Tests the decision what the client does with the version that the mod pack names.
 *
 * <p>The decision decides whether a new version of the mod is installed. A mistake in it
 * means either that the players keep an old version - and with it an old weakness - or that
 * a file that was never checked takes the place of the running mod.</p>
 */
class SelfUpdatePlanTest {
	/** An allow list that names the mod itself with a version, an address and a hash. */
	private static final String COMPLETE = """
			{
			  "mods": [
			    {
			      "id": "secureclientadditions",
			      "name": "Secure Client Additions",
			      "version": "2.0.0",
			      "sha256": "abc",
			      "url": "https://example.org/secure-client-additions-2.0.0.jar",
			      "target": "secure-client-additions-2.0.0.jar"
			    }
			  ]
			}
			""";

	/** An allow list that names the mod itself with a version, but without an address. */
	private static final String WITHOUT_SOURCE = """
			{
			  "mods": [
			    {
			      "id": "secureclientadditions",
			      "name": "Secure Client Additions",
			      "version": "2.0.0",
			      "sha256": "abc"
			    }
			  ]
			}
			""";

	/** An allow list that names the mod itself with a version, but without a hash. */
	private static final String WITHOUT_HASH = """
			{
			  "mods": [
			    {
			      "id": "secureclientadditions",
			      "name": "Secure Client Additions",
			      "version": "2.0.0",
			      "url": "https://example.org/secure-client-additions-2.0.0.jar"
			    }
			  ]
			}
			""";

	@Test
	void aNewVersionIsInstalled() {
		assertEquals(SelfUpdate.Plan.UPDATE,
				SelfUpdate.plan(config(COMPLETE), "1.0.0", false, true));
	}

	@Test
	void theSameVersionChangesNothing() {
		assertEquals(SelfUpdate.Plan.NOTHING,
				SelfUpdate.plan(config(COMPLETE), "2.0.0", false, true));
	}

	@Test
	void withoutAnEntryNothingIsDone() {
		assertEquals(SelfUpdate.Plan.NOTHING,
				SelfUpdate.plan(config("{\"mods\":[]}"), "1.0.0", false, true));
	}

	@Test
	void withoutAVersionNothingIsDone() {
		String allowlist = """
				{
				  "mods": [
				    { "id": "secureclientadditions", "name": "Secure Client Additions" }
				  ]
				}
				""";

		assertEquals(SelfUpdate.Plan.NOTHING,
				SelfUpdate.plan(config(allowlist), "1.0.0", false, true));
	}

	@Test
	void withoutAnAddressTheModIsNotUpdated() {
		assertEquals(SelfUpdate.Plan.NO_SOURCE,
				SelfUpdate.plan(config(WITHOUT_SOURCE), "1.0.0", false, true));
	}

	@Test
	void withoutAHashTheModIsNotUpdated() {
		assertEquals(SelfUpdate.Plan.NO_HASH,
				SelfUpdate.plan(config(WITHOUT_HASH), "1.0.0", false, true));
	}

	@Test
	void aMissingAddressIsReportedBeforeAMissingHash() {
		// Ohne Adresse und ohne Hash ist der Grund fuer den Abbruch die Adresse - der
		// Hash waere die zweite Huete.
		String allowlist = """
				{
				  "mods": [
				    { "id": "secureclientadditions", "name": "Secure Client Additions",
				      "version": "2.0.0" }
				  ]
				}
				""";

		assertEquals(SelfUpdate.Plan.NO_SOURCE,
				SelfUpdate.plan(config(allowlist), "1.0.0", false, true));
	}

	@Test
	void withSwitchedOffDownloadsTheModIsNotUpdated() {
		assertEquals(SelfUpdate.Plan.DOWNLOADS_OFF,
				SelfUpdate.plan(config(COMPLETE), "1.0.0", true, true));
	}

	@Test
	void withoutAJarTheModIsNotUpdated() {
		assertEquals(SelfUpdate.Plan.NO_JAR,
				SelfUpdate.plan(config(COMPLETE), "1.0.0", false, false));
	}

	@Test
	void theDownloadsAreCheckedBeforeTheJar() {
		// Beides fehlt: der Grund fuer den Abbruch sind die Downloads.
		assertEquals(SelfUpdate.Plan.DOWNLOADS_OFF,
				SelfUpdate.plan(config(COMPLETE), "1.0.0", true, false));
	}

	/** The configuration of a mod pack. */
	private static ScConfig.Data config(String allowlist) {
		return ScConfig.merge(null, allowlist, null, null, null);
	}
}
