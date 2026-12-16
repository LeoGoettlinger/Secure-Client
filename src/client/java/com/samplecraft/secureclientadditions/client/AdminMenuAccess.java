package com.samplecraft.secureclientadditions.client;

import java.util.UUID;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Who may open the admin menu of the client.
 *
 * <p>The menu shows what the client sees: the mods that are loaded, what the allow list
 * says about them and what the server would be told about the player. That is a lot of
 * information about the machine of the player, so the menu is not opened for everybody.</p>
 *
 * <p>Three groups of players may open it:</p>
 *
 * <ul>
 *   <li>the players that the mod pack exempts from the checks
 *       ({@code allowed-usernames.json}) — they are the ones the menu is made for: they
 *       see the state of their own machine, including what would be reported about
 *       them;</li>
 *   <li>the administrators of the server ({@code admins.json}) — they decide what the
 *       server does with a report;</li>
 *   <li>the owner of the machine, when the checks are switched on for them as well
 *       ({@code checksForMe}) — otherwise they could never see what their own client
 *       does. This switch lives in a file next to the cache of the mod, so only the
 *       owner of the machine can set it.</li>
 * </ul>
 *
 * <p>The name of the player is only used for the list of the exempted players. The
 * administrators are recognised by their <b>UUID</b>, because on a server in offline
 * mode everybody can use any name. The name of the administrator is only a fallback for
 * a list that names <b>only</b> names — the same rule the server uses; the server writes
 * a warning into its log when it happens.</p>
 */
public final class AdminMenuAccess {

	/** The reason why the menu may or may not be opened. */
	public enum Decision {

		/** The player is the owner of the machine and wants to see the checks. */
		ALLOWED,

		/** The player is on the list of the exempted players. */
		EXEMPTED,

		/** The player is an administrator of the server. */
		ADMINISTRATOR,

		/**
		 * The configuration was not read. Without the list of the exempted players and
		 * without the list of the administrators nobody can be recognised - the lists
		 * are the only proof that a player may see the menu.
		 */
		NO_CONFIGURATION,

		/** The player is neither exempted nor an administrator. */
		NO_ROLE
	}

	private AdminMenuAccess() {
	}

	/**
	 * Decides whether the menu may be opened.
	 *
	 * @param config the configuration of the mod pack
	 * @param configLoaded whether the configuration was really read
	 * @param username the name of the player
	 * @param uuid the UUID of the player, may be {@code null}
	 * @param checksForMe whether the owner of the machine also wants to see the checks
	 * @return the decision
	 */
	public static Decision decide(ScConfig.Data config, boolean configLoaded, String username, UUID uuid,
			boolean checksForMe) {
		if (config == null) {
			return Decision.NO_CONFIGURATION;
		}

		if (config.isAllowedUsername(username)) {
			return Decision.EXEMPTED;
		}

		if (uuid != null && config.isAdmin(uuid)) {
			return Decision.ADMINISTRATOR;
		}

		// Der Name wird nur benutzt, wenn die Liste ueberhaupt keine UUID nennt.
		// Sonst koennte sich auf einem Server im Offline-Modus jeder als
		// Administrator ausgeben.
		if (config.admins().hasNameOnlyEntries() && config.isAdminByName(username)) {
			return Decision.ADMINISTRATOR;
		}

		if (checksForMe) {
			// Der Besitzer der Maschine will sehen, was sein eigener Client meldet.
			// Ohne diese Ausnahme koennte er es nie pruefen.
			return Decision.ALLOWED;
		}

		if (!configLoaded) {
			return Decision.NO_CONFIGURATION;
		}

		return Decision.NO_ROLE;
	}

	/**
	 * Whether the menu may be opened.
	 *
	 * @param decision the decision
	 * @return whether the menu may be opened
	 */
	public static boolean mayOpen(Decision decision) {
		return decision == Decision.ALLOWED
				|| decision == Decision.EXEMPTED
				|| decision == Decision.ADMINISTRATOR;
	}

	/**
	 * The text that is shown to a player whose menu does not open.
	 *
	 * @param decision the decision
	 * @return the text
	 */
	public static String refusal(Decision decision) {
		return switch (decision) {
			case NO_CONFIGURATION -> "Das Admin-Menue ist gesperrt: die Konfiguration des ModPacks "
					+ "konnte nicht gelesen werden. Ohne die Listen der ausgenommenen Spieler und der "
					+ "Administratoren laesst sich niemand erkennen.";
			case NO_ROLE -> "Das Admin-Menue ist nur fuer die ausgenommenen Spieler und fuer die "
					+ "Administratoren des Servers.";
			default -> "Das Admin-Menue ist gesperrt.";
		};
	}
}
