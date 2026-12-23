package com.samplecraft.secureclientadditions.net;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.samplecraft.secureclientadditions.ArtefactOwner;
import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * The audit of the server about the reports of the clients.
 *
 * <p>The server receives the report of a client - the list of the mods that are really
 * loaded, with their version and their hash. This class compares the report with the
 * allow list of the mod pack and watches the behaviour of the player over the time.</p>
 *
 * <p>Three things are checked:</p>
 *
 * <ul>
 *   <li>The mods of the <em>player</em> are compared with the allow list. A mod that is
 *       not allowed and a mod on the block list are a violation.</li>
 *   <li>The hashes are compared with the allow list. A different hash means that the
 *       file was exchanged - the report is rejected in that case, because the client then
 *       does not run the file that the mod pack allows.</li>
 *   <li>The reports of the same player are compared with each other. A mod that changes
 *       its hash between two reports is a sign that a file was exchanged while the game
 *       runs. The behaviour is written down, so that the administrator can see it.</li>
 * </ul>
 *
 * <p>The class is pure: it needs neither Minecraft nor a network. Every decision it
 * takes can therefore be tested on its own.</p>
 */
public final class ServerReportAudit {
	/** What the server does with a report. */
	public enum Verdict {
		/** The report fits and is used. */
		ACCEPTED("angenommen"),

		/** The report was rejected - for example because a hash does not fit. */
		REJECTED("abgelehnt"),

		/** The report was accepted, but it names something that is not allowed. */
		VIOLATION("Verstoss");

		private final String label;

		Verdict(String label) {
			this.label = label;
		}

		public String label() {
			return this.label;
		}
	}

	/** One finding of the audit. */
	public record Finding(String modId, String modName, String reason, boolean fatal) {
	}

	/** The result of the audit of one report. */
	public record Result(Verdict verdict, List<Finding> findings, String detail) {
	}

	/** The state the server keeps about one player. */
	private static final class PlayerState {
		private final Map<String, String> hashes = new LinkedHashMap<>();
		private int reports;
		private int rejected;
		private int violations;
		private int changedHashes;
	}

	private final Map<String, PlayerState> players = new LinkedHashMap<>();

	/**
	 * Checks a report of a player.
	 *
	 * @param player the UUID of the player
	 * @param mods the mods that the client reported
	 * @param allowList the allow list of the mod pack
	 * @param blockedKeywords the block list of the mod pack
	 * @param allowListLoaded whether the allow list could be read at all
	 * @return what the server does with the report
	 */
	public synchronized Result check(String player, List<ModReportPayload.ModInfo> mods,
			List<ScConfig.AllowedEntry> allowList, List<String> blockedKeywords,
			boolean allowListLoaded) {
		PlayerState state = this.players.computeIfAbsent(player == null ? "" : player,
				key -> new PlayerState());

		state.reports++;

		List<Finding> findings = new ArrayList<>();

		if (!allowListLoaded) {
			// Without the allow list nothing can be compared. The report is used, but
			// it does not prove anything - the server writes that into its log.
			return new Result(Verdict.ACCEPTED, findings, "keine Allowlist geladen");
		}

		for (ModReportPayload.ModInfo mod : safe(mods)) {
			boolean blocked = ArtefactRules.isBlocked(blockedKeywords, mod.id(), mod.name());

			if (blocked) {
				findings.add(new Finding(mod.id(), mod.name(), "steht auf der Blockliste", true));
				continue;
			}

			if (belongsToTheInstallation(mod)) {
				// Das Spiel selbst, der Loader und die Bibliotheken der Java-Laufzeit
				// stehen nie in der Allowlist - sie sind keine Mod des Spielers.
				continue;
			}

			// Der Name der Datei gehoert in den Vergleich: die Allowlist kann eine
			// Datei benennen und nicht nur eine Mod. Nur so weiss der Server, ob die
			// Datei auf der Platte die erlaubte ist.
			ScConfig.AllowedEntry entry = ArtefactRules.findEntry(allowList, mod.id(), mod.name(),
					mod.file());

			if (entry != null && ArtefactRules.allowsArtefact(entry, mod.file())) {
				continue;
			}

			// Die Allowlist kennt die Datei nicht - oder sie kennt eine andere Datei
			// derselben Mod. Der Besitz entscheidet, ob das ein Verstoss des Spielers
			// ist. Der Server rechnet ihn selbst, aus der Allowlist und aus dem
			// Namen der Datei - die Angabe des Clients wird nicht geglaubt.
			ArtefactOwner owner = effectiveOwner(entry, mod);
			boolean fatal = owner == ArtefactOwner.PLAYER;

			findings.add(new Finding(mod.id(), mod.name(),
					entry != null ? "nicht die Datei der Allowlist" : "nicht auf der Allowlist",
					fatal));
		}

		int fatal = 0;

		for (Finding finding : findings) {
			if (finding.fatal()) {
				fatal++;
				state.violations++;
			}
		}

		if (fatal > 0) {
			// Nur ein Verstoss des Spielers ist ein Verstoss. Eine Datei des Launchers,
			// die nicht in der Allowlist steht, ist kein Fehler des Spielers - sie
			// gehoert dem Launcher, der sie jederzeit austauschen darf.
			return new Result(Verdict.VIOLATION, findings, describe(findings));
		}

		// The hashes of the mods have to fit. A different hash means that the file was
		// exchanged.
		List<Finding> tampered = new ArrayList<>();

		for (ModReportPayload.ModInfo mod : safe(mods)) {
			ScConfig.AllowedEntry entry = ArtefactRules.findEntry(allowList, mod.id(), mod.name(),
					mod.file());

			if (entry == null || !entry.hasHash() || !mod.hasHash()) {
				continue;
			}

			if (!entry.sha256().equalsIgnoreCase(mod.sha256())) {
				tampered.add(new Finding(mod.id(), mod.name(),
						"Hash weicht von der Allowlist ab", true));
			}
		}

		if (!tampered.isEmpty()) {
			state.rejected++;
			return new Result(Verdict.REJECTED, tampered, describe(tampered));
		}

		// The behaviour over the time: a mod that changes its hash between two reports
		// was exchanged while the game runs.
		List<Finding> changed = new ArrayList<>();

		for (ModReportPayload.ModInfo mod : safe(mods)) {
			if (!mod.hasHash()) {
				continue;
			}

			String key = key(mod);
			String known = state.hashes.put(key, mod.sha256());

			if (known != null && !known.equalsIgnoreCase(mod.sha256())) {
				state.changedHashes++;
				changed.add(new Finding(mod.id(), mod.name(),
						"Hash hat sich zwischen zwei Reports geaendert", false));
			}
		}

		if (!changed.isEmpty()) {
			// The report itself fits - the behaviour is only written down.
			return new Result(Verdict.ACCEPTED, changed, describe(changed));
		}

		return new Result(Verdict.ACCEPTED, findings, "");
	}

	/**
	 * The number of the reports of a player that were rejected.
	 *
	 * @param player the UUID of the player
	 * @return how many reports of the player were rejected
	 */
	public synchronized int rejectedReports(String player) {
		PlayerState state = this.players.get(player == null ? "" : player);
		return state == null ? 0 : state.rejected;
	}

	/**
	 * The number of the reports of a player.
	 *
	 * @param player the UUID of the player
	 * @return the number of the reports
	 */
	public synchronized int reportCount(String player) {
		PlayerState state = this.players.get(player == null ? "" : player);
		return state == null ? 0 : state.reports;
	}

	/**
	 * The number of the violations of a player.
	 *
	 * @param player the UUID of the player
	 * @return the number of the violations
	 */
	public synchronized int violationCount(String player) {
		PlayerState state = this.players.get(player == null ? "" : player);
		return state == null ? 0 : state.violations;
	}

	/**
	 * The number of the mods that changed their hash between two reports.
	 *
	 * @param player the UUID of the player
	 * @return the number of the changes
	 */
	public synchronized int changedHashCount(String player) {
		PlayerState state = this.players.get(player == null ? "" : player);
		return state == null ? 0 : state.changedHashes;
	}

	/**
	 * Forgets a player - for example when he leaves the server.
	 *
	 * @param player the UUID of the player
	 */
	public synchronized void forget(String player) {
		this.players.remove(player == null ? "" : player);
	}

	private static List<ModReportPayload.ModInfo> safe(List<ModReportPayload.ModInfo> mods) {
		return mods == null ? List.of() : mods;
	}

	/**
	 * The text that says what the audit found.
	 *
	 * <p>Only the findings that are a fault of the player are named one by one. The
	 * others are counted: a client with a big mod pack has hundreds of files, and a
	 * list of all of them would fill the log of the server with a wall of text that
	 * says nothing.</p>
	 *
	 * @param findings the findings of the audit
	 * @return the text
	 */
	private static String describe(List<Finding> findings) {
		StringBuilder builder = new StringBuilder();

		int others = 0;

		for (Finding finding : findings) {
			if (!finding.fatal()) {
				others++;
				continue;
			}

			if (builder.length() > 0) {
				builder.append("; ");
			}

			builder.append(finding.modName() == null || finding.modName().isBlank()
					? finding.modId() : finding.modName())
					.append(": ").append(finding.reason());
		}

		if (others > 0) {
			if (builder.length() > 0) {
				builder.append("; ");
			}

			builder.append("dazu ").append(others)
					.append(others == 1 ? " Datei" : " Dateien")
					.append(" des Launchers, die nicht in der Allowlist stehen");
		}

		return builder.toString();
	}

	/**
	 * Whether the mod belongs to the game, to the loader or to the java runtime.
	 *
	 * <p>Those are never named in the allow list of the mod pack: they are not mods of
	 * the player. A file of the same name inside the mods folder of the player belongs
	 * to the player and is checked like every other mod.</p>
	 *
	 * @param mod the mod of the report
	 * @return whether it belongs to the installation
	 */
	public static boolean belongsToTheInstallation(ModReportPayload.ModInfo mod) {
		if (mod == null) {
			return false;
		}

		String id = mod.id();

		if (id == null || id.isBlank()) {
			return false;
		}

		id = id.toLowerCase(Locale.ROOT);

		return ArtefactRules.isPartOfTheInstallation(id) && !isPlayerFile(mod);
	}

	/**
	 * Whether the mod belongs to the player.
	 *
	 * <p>The client writes the owner of every file into the report. The files of the
	 * launcher belong to the launcher and may be updated at any time - a difference is
	 * therefore not a violation of the player.</p>
	 *
	 * @param mod the mod of the report
	 * @return whether the file belongs to the player
	 */
	public static boolean isPlayerFile(ModReportPayload.ModInfo mod) {
		if (mod == null || mod.owner() == null || mod.owner().isBlank()) {
			return false;
		}

		String owner = mod.owner().trim().toLowerCase(Locale.ROOT);

		return owner.equals("player") || owner.equals("spieler");
	}

	/**
	 * The owner that the server uses for a reported mod.
	 *
	 * <p><strong>The server does not take the claim of the client for it.</strong> The
	 * client is the program of the player - it can be replaced by one that lies. The
	 * owner decides whether a finding is a fault of the player or only a note for the
	 * administrator, so the server computes it from the allow list and from the name of
	 * the file.</p>
	 *
	 * <p>Two rules decide it:</p>
	 *
	 * <ul>
	 *   <li>An entry of the allow list names the owner of its file. That protection
	 *       belongs to the file the entry names: a file that the entry does not allow
	 *       belongs to the player, even when the entry names the launcher.</li>
	 *   <li>Without an entry the claim of the client is used. It cannot be checked -
	 *       the server does not see the disk of the player - and it must not be turned
	 *       into a punishment either: the allow list of the client can be older than
	 *       the one of the server, and a file that the launcher delivers would then be
	 *       a violation for every player.</li>
	 * </ul>
	 *
	 * @param entry the entry of the allow list, or {@code null} if the file is not named
	 * @param mod the mod of the report
	 * @return the owner that the server uses
	 */
	public static ArtefactOwner effectiveOwner(ScConfig.AllowedEntry entry,
			ModReportPayload.ModInfo mod) {
		if (entry != null) {
			if (!ArtefactRules.allowsArtefact(entry, mod.file())) {
				// Die Allowlist nennt diese Mod, aber nicht diese Datei. Der Besitz
				// des Eintrags gehoert zu der Datei, die er nennt.
				return ArtefactOwner.PLAYER;
			}

			if (entry.isLauncherOwned()) {
				return ArtefactOwner.LAUNCHER;
			}

			if (entry.isPlayerOwned()) {
				return ArtefactOwner.PLAYER;
			}

			return ArtefactOwner.SECURE_CLIENT;
		}

		return claimedOwner(mod);
	}

	/**
	 * The owner that the client claims for a file.
	 *
	 * <p>An owner that is not known is not the player's - a file whose owner nobody can
	 * say is recorded for the administrator, but it is not a fault of the player.</p>
	 *
	 * @param mod the mod of the report
	 * @return the claimed owner
	 */
	public static ArtefactOwner claimedOwner(ModReportPayload.ModInfo mod) {
		if (mod == null || mod.owner() == null || mod.owner().isBlank()) {
			return ArtefactOwner.INSTALLATION;
		}

		String owner = mod.owner().trim().toLowerCase(Locale.ROOT);

		if (owner.equals("player") || owner.equals("spieler")) {
			return ArtefactOwner.PLAYER;
		}

		if (owner.equals("launcher")) {
			return ArtefactOwner.LAUNCHER;
		}

		if (owner.equals("secure client") || owner.equals("secureclient")) {
			return ArtefactOwner.SECURE_CLIENT;
		}

		return ArtefactOwner.INSTALLATION;
	}

	private static String key(ModReportPayload.ModInfo mod) {
		String id = mod.id();

		if (id == null || id.isBlank()) {
			id = mod.name();
		}

		return id == null ? "" : id.toLowerCase(Locale.ROOT);
	}
}
