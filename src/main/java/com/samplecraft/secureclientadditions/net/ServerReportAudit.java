package com.samplecraft.secureclientadditions.net;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * The audit of the server about the reports of the clients.
 *
 * <p>The server receives the report of a client - the list of the mods that are really
 * loaded, with their version and their hash. This class compares the report with the
 * allow list of the mod pack and watches the behaviour of the player over the time.</p>
 *
 * <p>Every reported mod is compared with the allow list - no matter where its file lies
 * and who put it there. The server does not distinguish origins: a mod that the allow list does not
 * name, a file that the allow list does not allow, a wrong hash and a wrong version are
 * all findings of the player, exactly like on the client. The same goes the other way
 * round: an entry of the allow list that is not in the report fails the audit - unless
 * the entry is optional.</p>
 *
 * <p>The mods of the game itself, of the loader and of the java runtime are the one
 * exception: they are never named in the allow list, because they are not mods of the
 * player.</p>
 *
 * <p>The class is pure: it needs neither Minecraft nor a network. Every decision it
 * takes can therefore be tested on its own.</p>
 */
public final class ServerReportAudit {
	/** What the server does with a report. */
	public enum Verdict {
		/** The report fits and is used. */
		ACCEPTED("angenommen"),

		/** The report names something that does not fit the allow list. */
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
	 * @param checksMods whether the mods are checked at all - an empty allow list means
	 *     "nothing is configured yet", on the server exactly like on the client
	 * @return what the server does with the report
	 */
	public synchronized Result check(String player, List<ModReportPayload.ModInfo> mods,
			List<ScConfig.AllowedEntry> allowList, List<String> blockedKeywords,
			boolean allowListLoaded, boolean checksMods) {
		PlayerState state = this.players.computeIfAbsent(player == null ? "" : player,
				key -> new PlayerState());

		state.reports++;

		List<Finding> findings = new ArrayList<>();

		if (!allowListLoaded) {
			// Without the allow list nothing can be compared. The report is used, but
			// it does not prove anything - the server writes that into its log.
			return new Result(Verdict.ACCEPTED, findings, "keine Allowlist geladen");
		}

		if (checksMods) {
			for (ModReportPayload.ModInfo mod : safe(mods)) {
				if (ArtefactRules.isBlocked(blockedKeywords, mod.id(), mod.name())) {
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

				if (entry == null) {
					findings.add(new Finding(mod.id(), mod.name(), "ist nicht auf der Allowlist", true));
				} else if (!ArtefactRules.allowsArtefact(entry, mod.file())) {
					findings.add(new Finding(mod.id(), mod.name(),
							"ist nicht die erlaubte Datei der Allowlist", true));
				} else if (entry.hasHash() && mod.hasHash() && !entry.matchesHash(mod.sha256())) {
					// Ein anderer Hash heisst: die Datei wurde ausgetauscht.
					findings.add(new Finding(mod.id(), mod.name(),
							"SHA-256 weicht von der Allowlist ab", true));
				} else if (!entry.matchesVersion(mod.version())) {
					findings.add(new Finding(mod.id(), mod.name(),
							"die Version weicht von der Allowlist ab (erlaubt: " + entry.version() + ")", true));
				}
			}

			// Was die Allowlist verlangt, muss da sein - ausser der Eintrag ist optional.
			// Die Alternativen eines Packs stehen deshalb als optional in der Allowlist.
			for (ScConfig.AllowedEntry entry : allowList == null ? List.<ScConfig.AllowedEntry>of() : allowList) {
				if (entry == null || entry.optional() || !ArtefactRules.isNamed(entry)
						|| isPresent(entry, safe(mods))) {
					continue;
				}

				findings.add(new Finding(entry.id(), displayName(entry),
						"fehlt - bitte installiere sie", true));
			}
		}

		int fatal = 0;

		for (Finding finding : findings) {
			if (finding.fatal()) {
				fatal++;
				state.violations++;
			}
		}

		if (fatal > 0) {
			state.rejected++;
			return new Result(Verdict.VIOLATION, findings, describe(findings));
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

	/** Forgets a player - for example when he leaves the server. */
	public synchronized void forget(String player) {
		this.players.remove(player == null ? "" : player);
	}

	private static List<ModReportPayload.ModInfo> safe(List<ModReportPayload.ModInfo> mods) {
		return mods == null ? List.of() : mods;
	}

	/** Whether a mod that belongs to the entry is in the report. */
	private static boolean isPresent(ScConfig.AllowedEntry entry, List<ModReportPayload.ModInfo> mods) {
		for (ModReportPayload.ModInfo mod : mods) {
			if (mod != null && ArtefactRules.matches(entry, mod.id(), mod.name(), mod.file())) {
				return true;
			}
		}

		return false;
	}

	/** The name of an entry, for the message - the display name first, then the id, then the file. */
	private static String displayName(ScConfig.AllowedEntry entry) {
		if (entry.name() != null && !entry.name().isBlank()) {
			return entry.name().trim();
		}

		if (entry.id() != null && !entry.id().isBlank()) {
			return entry.id().trim();
		}

		return entry.targetName();
	}

	/**
	 * The text that says what the audit found.
	 *
	 * <p>The findings that are a fault of the player are named one by one; the notes are
	 * counted. A client with a big mod pack has hundreds of files, and a list of all of
	 * them would fill the log of the server with a wall of text that says nothing.</p>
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
				builder.append("; dazu ");
			}

			builder.append(others).append(others == 1 ? " Hinweis" : " Hinweise");
		}

		return builder.toString();
	}

	/**
	 * Whether the mod belongs to the game, to the loader or to the java runtime.
	 *
	 * <p>Those are never named in the allow list of the mod pack: they are not mods of
	 * the player. Only the id decides - where the file lies does not matter.</p>
	 *
	 * @param mod the mod of the report
	 * @return whether it belongs to the installation
	 */
	public static boolean belongsToTheInstallation(ModReportPayload.ModInfo mod) {
		if (mod == null || mod.id() == null || mod.id().isBlank()) {
			return false;
		}

		return ArtefactRules.isPartOfTheInstallation(mod.id().toLowerCase(Locale.ROOT));
	}

	private static String key(ModReportPayload.ModInfo mod) {
		String id = mod.id();

		if (id == null || id.isBlank()) {
			id = mod.name();
		}

		return id == null ? "" : id.toLowerCase(Locale.ROOT);
	}
}
