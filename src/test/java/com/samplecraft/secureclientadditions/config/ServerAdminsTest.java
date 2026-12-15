package com.samplecraft.secureclientadditions.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

/**
 * Tests the list of the administrators of the server.
 *
 * <p>The administrators are named by their UUID - a name can be taken by another
 * player, the UUID cannot.</p>
 */
class ServerAdminsTest {
	/** The UUID of the administrator of the test. */
	private static final UUID ADMIN = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");

	/** The UUID of another player. */
	private static final UUID OTHER = UUID.fromString("11111111-2222-3333-4444-555555555555");

	@Test
	void anAdministratorIsRecognizedByHisUuid() {
		ServerAdmins admins = ServerAdmins.parse("""
				{ "admins": [ { "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5", "username": "Sample_Craft" } ] }
				""");

		assertTrue(admins.isAdmin(ADMIN));
		assertFalse(admins.isAdmin(OTHER));
		assertFalse(admins.isAdmin(null));
	}

	@Test
	void theDashesOfTheUuidDoNotMatter() {
		ServerAdmins admins = ServerAdmins.parse("""
				{ "admins": [ { "uuid": "069a79f444e94726a5befca90e38aaf5" } ] }
				""");

		assertTrue(admins.isAdmin(ADMIN));
	}

	@Test
	void aListOfUuidsIsAccepted() {
		ServerAdmins admins = ServerAdmins.parse("""
				[ "069a79f4-44e9-4726-a5be-fca90e38aaf5" ]
				""");

		assertTrue(admins.isAdmin(ADMIN));
		assertEquals(1, admins.size());
	}

	@Test
	void aNameOnlyEntryIsRecognizedByItsName() {
		ServerAdmins admins = ServerAdmins.parse("""
				{ "admins": [ { "username": "Sample_Craft" } ] }
				""");

		assertTrue(admins.isAdminByName("sample_craft"));
		assertFalse(admins.isAdminByName("someone"));
		assertTrue(admins.hasNameOnlyEntries());
	}

	@Test
	void aListWithUuidsIsNotWeak() {
		ServerAdmins admins = ServerAdmins.parse("""
				{ "admins": [ { "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5", "username": "Sample_Craft" } ] }
				""");

		assertFalse(admins.hasNameOnlyEntries());
	}

	@Test
	void anEmptyFileMeansThatNobodyIsAnAdministrator() {
		ServerAdmins admins = ServerAdmins.parse("[]");

		assertTrue(admins.isEmpty());
		assertFalse(admins.isAdmin(ADMIN));
		assertFalse(admins.isAdminByName("Sample_Craft"));
	}

	@Test
	void aFileThatCannotBeReadMeansThatNobodyIsAnAdministrator() {
		ServerAdmins admins = ServerAdmins.parse("{ kein json");

		assertTrue(admins.isEmpty());
		assertFalse(admins.isAdmin(ADMIN));
	}

	@Test
	void aMissingFileMeansThatNobodyIsAnAdministrator() {
		ServerAdmins admins = ServerAdmins.parse(null);

		assertTrue(admins.isEmpty());
		assertFalse(admins.isAdmin(ADMIN));
	}

	@Test
	void theKeyAdministratorsIsAcceptedAsWell() {
		ServerAdmins admins = ServerAdmins.parse("""
				{ "administrators": [ { "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5" } ] }
				""");

		assertTrue(admins.isAdmin(ADMIN));
	}

	@Test
	void theNameIsOptional() {
		ServerAdmins admins = ServerAdmins.parse("""
				{ "admins": [ { "uuid": "069a79f4-44e9-4726-a5be-fca90e38aaf5" } ] }
				""");

		assertEquals("069a79f4-44e9-4726-a5be-fca90e38aaf5", admins.entries().get(0).label());
	}

	@Test
	void aUuidIsRecognizedByItsForm() {
		assertTrue(ServerAdmins.looksLikeUuid("069a79f4-44e9-4726-a5be-fca90e38aaf5"));
		assertTrue(ServerAdmins.looksLikeUuid("069a79f444e94726a5befca90e38aaf5"));
		assertFalse(ServerAdmins.looksLikeUuid("Sample_Craft"));
		assertFalse(ServerAdmins.looksLikeUuid("069a79f4-44e9-4726-a5be-fca90e38aaf"));
		assertFalse(ServerAdmins.looksLikeUuid(null));
	}
}
