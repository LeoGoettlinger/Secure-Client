package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests the decision whether the mod pack names another version of the mod.
 */
class SelfUpdateTest {
	/** An allow list that names the mod itself with a version and an address. */
	private static final String ALLOWLIST = """
			{
			  "mods": [
			    {
			      "id": "secureclientadditions",
			      "name": "Secure Client Additions",
			      "version": "1.1.0",
			      "sha256": "abc",
			      "url": "https://example.org/secure-client-additions-1.1.0.jar",
			      "target": "secure-client-additions-1.1.0.jar"
			    }
			  ]
			}
			""";

	@Test
	void theEntryOfTheModIsFound() {
		ScConfig.Data config = ScConfig.merge(null, ALLOWLIST, null, null, null);

		assertTrue(SelfUpdate.entry(config).isPresent());
		assertEquals("1.1.0", SelfUpdate.wantedVersion(config));
	}

	@Test
	void anotherVersionMeansAnUpdate() {
		ScConfig.Data config = ScConfig.merge(null, ALLOWLIST, null, null, null);

		assertTrue(SelfUpdate.needsUpdate(config, "1.0.0"));
	}

	@Test
	void theSameVersionMeansNoUpdate() {
		ScConfig.Data config = ScConfig.merge(null, ALLOWLIST, null, null, null);

		assertFalse(SelfUpdate.needsUpdate(config, "1.1.0"));
	}

	@Test
	void anUnknownRunningVersionMeansAnUpdate() {
		ScConfig.Data config = ScConfig.merge(null, ALLOWLIST, null, null, null);

		// The version of the running mod could not be read - the mod pack decides.
		assertTrue(SelfUpdate.needsUpdate(config, "unknown"));
	}

	@Test
	void theRunningVersionIsTrimmed() {
		ScConfig.Data config = ScConfig.merge(null, ALLOWLIST, null, null, null);

		// A version with a space is the same version - otherwise the client would
		// start an update at every start.
		assertFalse(SelfUpdate.needsUpdate(config, " 1.1.0 "));
	}

	@Test
	void theVersionIsComparedWithoutCase() {
		ScConfig.Data config = ScConfig.merge(null, """
				{
				  "mods": [
				    { "id": "secureclientadditions", "version": "1.1.0" }
				  ]
				}
				""", null, null, null);

		assertFalse(SelfUpdate.needsUpdate(config, "1.1.0"));
	}

	@Test
	void theModIsRecognisedByItsIdAndByItsName() {
		assertTrue(SelfUpdate.namesThisMod("secureclientadditions", "Secure Client Additions"));
		assertTrue(SelfUpdate.namesThisMod("SecureClientAdditions", null));
		assertTrue(SelfUpdate.namesThisMod(null, "secureclientadditions"));
	}

	@Test
	void anotherModIsNotTheModItself() {
		assertFalse(SelfUpdate.namesThisMod("sodium", "Sodium"));
		assertFalse(SelfUpdate.namesThisMod(null, null));
		assertFalse(SelfUpdate.namesThisMod("", ""));
	}

	@Test
	void withoutAnEntryThereIsNoUpdate() {
		ScConfig.Data config = ScConfig.merge(null, "{\"mods\": []}", null, null, null);

		assertTrue(SelfUpdate.entry(config).isEmpty());
		assertEquals("", SelfUpdate.wantedVersion(config));
		assertFalse(SelfUpdate.needsUpdate(config, "1.0.0"));
	}

	@Test
	void anEntryWithAHashCanBeUsedForAnUpdate() {
		ScConfig.Data config = ScConfig.merge(null, ALLOWLIST, null, null, null);

		ScConfig.AllowedEntry entry = SelfUpdate.entry(config).orElseThrow();

		assertTrue(SelfUpdate.isUpdatable(entry));
	}

	@Test
	void anEntryWithoutAHashIsNotUsedForAnUpdate() {
		// Without a hash the new file could not be checked. The mod pack has to name
		// the hash of the release it wants.
		ScConfig.Data config = ScConfig.merge(null, """
				{
				  "mods": [
				    {
				      "id": "secureclientadditions",
				      "name": "Secure Client Additions",
				      "version": "1.1.0",
				      "url": "https://example.org/secure-client-additions-1.1.0.jar",
				      "target": "secure-client-additions-1.1.0.jar"
				    }
				  ]
				}
				""", null, null, null);

		ScConfig.AllowedEntry entry = SelfUpdate.entry(config).orElseThrow();

		assertFalse(entry.hasHash());
		assertFalse(SelfUpdate.isUpdatable(entry));
	}

	@Test
	void anEntryWithABlankHashIsNotUsedForAnUpdate() {
		// A hash that is only whitespace is no hash.
		ScConfig.Data config = ScConfig.merge(null, """
				{
				  "mods": [
				    {
				      "id": "secureclientadditions",
				      "name": "Secure Client Additions",
				      "version": "1.1.0",
				      "sha256": "   ",
				      "url": "https://example.org/secure-client-additions-1.1.0.jar",
				      "target": "secure-client-additions-1.1.0.jar"
				    }
				  ]
				}
				""", null, null, null);

		ScConfig.AllowedEntry entry = SelfUpdate.entry(config).orElseThrow();

		assertFalse(entry.hasHash());
		assertFalse(SelfUpdate.isUpdatable(entry));
	}

	@Test
	void anEntryWithoutAnAddressIsNotUsedForAnUpdate() {
		// There is nothing to download.
		ScConfig.Data config = ScConfig.merge(null, """
				{
				  "mods": [
				    {
				      "id": "secureclientadditions",
				      "name": "Secure Client Additions",
				      "version": "1.1.0",
				      "sha256": "abc"
				    }
				  ]
				}
				""", null, null, null);

		ScConfig.AllowedEntry entry = SelfUpdate.entry(config).orElseThrow();

		assertFalse(entry.hasSource());
		assertFalse(SelfUpdate.isUpdatable(entry));
	}

	@Test
	void withoutAVersionThereIsNoUpdate() {
		ScConfig.Data config = ScConfig.merge(null, """
				{
				  "mods": [
				    { "id": "secureclientadditions", "name": "Secure Client Additions" }
				  ]
				}
				""", null, null, null);

		assertEquals("", SelfUpdate.wantedVersion(config));
		assertFalse(SelfUpdate.needsUpdate(config, "1.0.0"));
	}
}
