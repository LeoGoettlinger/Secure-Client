package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import com.samplecraft.secureclientadditions.config.ScConfig;

import org.junit.jupiter.api.Test;

/**
 * Tests for the access to the admin menu.
 *
 * <p>The menu shows what the client sees and what the server would be told about the
 * player. It may only be opened by the players that the mod pack exempts from the
 * checks, by the administrators of the server and by the owner of the machine.</p>
 */
public class AdminMenuAccessTest {

	/** The UUID of the administrator of the test. */
	private static final UUID ADMIN_UUID = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");

	/** The UUID of a player that is neither exempted nor an administrator. */
	private static final UUID OTHER_UUID = UUID.fromString("11111111-2222-3333-4444-555555555555");

	/** The configuration with an exempted player and an administrator. */
	private static ScConfig.Data config() {
		return ScConfig.merge("{}", "{}", "{\"usernames\":[\"Sample_Craft\"]}", "{}", "{}",
				"{\"admins\":[{\"uuid\":\"" + ADMIN_UUID + "\",\"username\":\"Sample_Craft\"}]}");
	}

	@Test
	public void aPlayerThatIsExemptedMayOpenTheMenu() {
		AdminMenuAccess.Decision decision = AdminMenuAccess.decide(config(), true, "Sample_Craft", OTHER_UUID,
				false);

		assertEquals(AdminMenuAccess.Decision.EXEMPTED, decision);
		assertTrue(AdminMenuAccess.mayOpen(decision));
	}

	@Test
	public void anAdministratorMayOpenTheMenu() {
		AdminMenuAccess.Decision decision = AdminMenuAccess.decide(config(), true, "SomeoneElse", ADMIN_UUID, false);

		assertEquals(AdminMenuAccess.Decision.ADMINISTRATOR, decision);
		assertTrue(AdminMenuAccess.mayOpen(decision));
	}

	@Test
	public void anOrdinaryPlayerMayNotOpenTheMenu() {
		AdminMenuAccess.Decision decision = AdminMenuAccess.decide(config(), true, "SomeoneElse", OTHER_UUID, false);

		assertEquals(AdminMenuAccess.Decision.NO_ROLE, decision);
		assertFalse(AdminMenuAccess.mayOpen(decision));
	}

	@Test
	public void theOwnerOfTheMachineMayOpenTheMenuWhenTheChecksRunForThem() {
		AdminMenuAccess.Decision decision = AdminMenuAccess.decide(config(), true, "SomeoneElse", OTHER_UUID, true);

		assertEquals(AdminMenuAccess.Decision.ALLOWED, decision);
		assertTrue(AdminMenuAccess.mayOpen(decision));
	}

	@Test
	public void withoutAConfigurationNobodyMayOpenTheMenu() {
		ScConfig.Data empty = ScConfig.merge(null, null, null, null, null, null);

		AdminMenuAccess.Decision decision = AdminMenuAccess.decide(empty, false, "Sample_Craft", ADMIN_UUID, false);

		assertEquals(AdminMenuAccess.Decision.NO_CONFIGURATION, decision);
		assertFalse(AdminMenuAccess.mayOpen(decision));
	}

	@Test
	public void aNameIsNotEnoughWhenTheListNamesTheAdministratorByUuid() {
		// Auf einem Server im Offline-Modus kann jeder den Namen eines anderen
		// Spielers benutzen. Die Liste nennt hier eine UUID - der Name darf deshalb
		// nicht reichen. Der Spieler ist auch nicht ausgenommen.
		ScConfig.Data byUuid = ScConfig.merge("{}", "{}", "{}", "{}", "{}",
				"{\"admins\":[{\"uuid\":\"" + ADMIN_UUID + "\",\"username\":\"Sample_Craft\"}]}");

		AdminMenuAccess.Decision decision = AdminMenuAccess.decide(byUuid, true, "Sample_Craft", OTHER_UUID, false);

		assertEquals(AdminMenuAccess.Decision.NO_ROLE, decision);
		assertFalse(AdminMenuAccess.mayOpen(decision));
	}

	@Test
	public void aNameIsEnoughWhenTheListNamesTheAdministratorByNameOnly() {
		ScConfig.Data byName = ScConfig.merge("{}", "{}", "{}", "{}", "{}",
				"{\"admins\":[{\"username\":\"Sample_Craft\"}]}");

		AdminMenuAccess.Decision decision = AdminMenuAccess.decide(byName, true, "Sample_Craft", OTHER_UUID, false);

		assertEquals(AdminMenuAccess.Decision.ADMINISTRATOR, decision);
		assertTrue(AdminMenuAccess.mayOpen(decision));
	}

	@Test
	public void theRefusalNamesTheReason() {
		assertTrue(AdminMenuAccess.refusal(AdminMenuAccess.Decision.NO_ROLE).contains("Administratoren"));
		assertTrue(AdminMenuAccess.refusal(AdminMenuAccess.Decision.NO_CONFIGURATION).contains("gelesen"));
	}
}
