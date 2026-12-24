package com.samplecraft.secureclientadditions.net;

import java.util.Optional;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Decides whether a player may stay on the server.
 *
 * <p>The server does not manage the files of the player - it never writes, renames,
 * blocks or deletes anything. What it does is decide: a player whose installation does
 * not fit the allow list of the mod pack may not play.</p>
 *
 * <p>This is the fallback for everything that cannot be fixed on the client:</p>
 *
 * <ul>
 * <li>The client could not block a file - the file is locked by the running game, or it
 * belongs to the launcher, or it is an injection that already runs. The game cannot be
 * fixed while it runs, so the player is removed from the server.</li>
 * <li>The client runs a version that the mod pack does not want. The mod pack names the
 * version it wants - the player has to update.</li>
 * <li>The client did not answer at all. A client that does not report cannot be checked,
 * and a client that cannot be checked may not play.</li>
 * </ul>
 *
 * <p>The rules are deliberately strict. A server that wants to be lenient can turn the
 * checks off in the configuration of the mod pack.</p>
 */
public final class ServerGate {
	/** The id of this mod. */
	public static final String MOD_ID = "secureclientadditions";

	/** What the server does with a player. */
	public enum Decision {
		/** The player may play. */
		ALLOW(""),

		/** The player has a file that is not allowed and may not play. */
		NOT_ALLOWED("ist auf diesem Server nicht erlaubt"),

		/** The client could not block a file and the game has to be fixed first. */
		COULD_NOT_BLOCK("konnte nicht gesperrt werden - bitte entferne die Datei aus dem Spiel"),

		/** The client runs a version that the mod pack does not want. */
		WRONG_VERSION("laeuft in einer falschen Version"),

		/** The client did not report and cannot be checked. */
		NO_REPORT("hat nicht geantwortet - die Pruefung war nicht moeglich"),

		/** The report is not complete - the server cannot check everything. */
		INCOMPLETE_REPORT("hat nicht alles gemeldet - die Pruefung war nicht vollstaendig"),

		/** The client speaks a protocol that the server does not understand. */
		WRONG_PROTOCOL("spricht eine unbekannte Version des Protokolls"),

		/** The client does not answer any more - the report is too old. */
		STALE_REPORT("hat nicht mehr geantwortet - die Pruefung war nicht mehr moeglich");

		private final String message;

		Decision(String message) {
			this.message = message;
		}

		/** What the message says, or an empty string. */
		public String message() {
			return this.message;
		}
	}

	/**
	 * The result of the gate.
	 *
	 * @param decision what the server does with the player
	 * @param what what the decision is about - the name of the file or the version
	 */
	public record Result(Decision decision, String what) {
		/** Whether the player may play. */
		public boolean isAllowed() {
			return this.decision == Decision.ALLOW;
		}

		/** The message for the player. */
		public String message() {
			if (this.decision == Decision.ALLOW) {
				return "";
			}

			return "Secure Client: " + this.what + " " + this.decision.message() + ".";
		}
	}

	private ServerGate() {
	}

	/**
	 * Decides whether a report is still fresh enough to stand for the installation of
	 * the player.
	 *
	 * <p>The server asks the client every half minute for a new report. A report that
	 * is much older means that the client does not answer any more - and a client
	 * that does not answer cannot be checked. The installation of the player could
	 * have changed since then, so the old report does not stand for it any more.</p>
	 *
	 * @param reportStatus the status of the last report
	 * @param reportAt when the last report arrived
	 * @param now the current time
	 * @param maxAgeSeconds how old a report may be
	 * @return the result
	 */
	public static Result staleReport(String reportStatus, long reportAt, long now,
			int maxAgeSeconds) {
		if (!hasReport(reportStatus) || reportAt <= 0) {
			// Es gibt keinen angenommenen Report - das ist der Fall von
			// missingReport, nicht der Fall von diesem Aufruf.
			return new Result(Decision.ALLOW, "");
		}

		if (now - reportAt <= maxAgeSeconds * 1000L) {
			// Der Report ist noch frisch genug.
			return new Result(Decision.ALLOW, "");
		}

		return new Result(Decision.STALE_REPORT, "Die Secure Client Additions Mod");
	}

	/**
	 * Whether the status says that the client passed its own checks.
	 *
	 * <p>Only the three states of a report that the client really checked can be
	 * accepted. Everything else - a report whose proof did not fit, a report that was a
	 * replay, a report that was too old - is no report at all. A player whose report was
	 * not accepted cannot be checked and may not play.</p>
	 *
	 * @param reportStatus the status of the last report
	 * @return whether the report was accepted
	 */
	public static boolean isAccepted(String reportStatus) {
		if (reportStatus == null) {
			return false;
		}

		String status = reportStatus.trim();

		return "checks-ok".equalsIgnoreCase(status)
				|| "checks-reported".equalsIgnoreCase(status)
				|| "checks-blocked".equalsIgnoreCase(status);
	}

	/**
	 * Whether the server received a report that it could judge.
	 *
	 * <p>That is not the same as "the client passed": a report that names a file
	 * which is not allowed <em>is</em> a report. The server has read it, it knows
	 * what is wrong, and it has said so. Whether the player may stay is a different
	 * question - and it is answered by the rules of the mod pack, not by the age of
	 * the report.</p>
	 *
	 * <p>A report whose proof did not fit and a report that was a replay are
	 * <em>no</em> report: the server could not judge them at all.</p>
	 *
	 * @param reportStatus the status of the last report
	 * @return whether the server received a report
	 */
	public static boolean hasReport(String reportStatus) {
		if (reportStatus == null) {
			return false;
		}

		String status = reportStatus.trim();

		return isAccepted(status)
				|| "checks-failed".equalsIgnoreCase(status)
				|| "rejected".equalsIgnoreCase(status)
				|| "violation".equalsIgnoreCase(status)
				|| "artefact-violation".equalsIgnoreCase(status);
	}

	/**
	 * Decides whether a report may be used to let a player play.
	 *
	 * <p>The report has to be complete and it has to speak the protocol that the server
	 * understands. A report that leaves one of the four lists out does not say that the
	 * player has no resource packs, no shaders and no injections - it says nothing about
	 * them. The server cannot check what it does not know, so the player may not
	 * play.</p>
	 *
	 * @param report the report of the client
	 * @return the result
	 */
	public static Result reportOf(com.google.gson.JsonObject report) {
		if (report == null) {
			return new Result(Decision.NO_REPORT, "Die Secure Client Additions Mod");
		}

		if (!ClientReport.speaksProtocol(report)) {
			return new Result(Decision.WRONG_PROTOCOL, "Die Secure Client Additions Mod");
		}

		if (!ClientReport.isComplete(report)) {
			return new Result(Decision.INCOMPLETE_REPORT, "Die Secure Client Additions Mod");
		}

		return new Result(Decision.ALLOW, "");
	}

	/**
	 * Decides whether a player may play, based on the status of his report.
	 *
	 * <p>The status comes from the client. It is not trusted alone - the server checks the
	 * files of the report itself. But a client that says that it could not block
	 * something tells the server that the game of the player is not in the state that the
	 * mod pack wants.</p>
	 *
	 * @param status the status of the report
	 * @return the result
	 */
	public static Result statusOf(String status) {
		if (status == null || status.isBlank()) {
			// No report at all - the player cannot be checked.
			return new Result(Decision.NO_REPORT, "Die Secure Client Additions Mod");
		}

		if ("checks-failed".equalsIgnoreCase(status)) {
			// The client found something that it could not block. The game has to be
			// fixed first - the player may not play until then.
			return new Result(Decision.COULD_NOT_BLOCK, "Eine Datei");
		}

		if (!isAccepted(status)) {
			// A status that the server does not know means that the client speaks a
			// protocol that the server does not understand. The report cannot be
			// judged - the player may not play.
			return new Result(Decision.WRONG_PROTOCOL, "Die Secure Client Additions Mod");
		}

		return new Result(Decision.ALLOW, "");
	}

	/**
	 * Decides whether the version of the client is the one the mod pack wants.
	 *
	 * <p>The mod pack names the version of this mod in the allow list. A player with
	 * another version has a client that does not do what the mod pack expects - the
	 * checks of the client and the rules of the server could differ.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @param modVersion the version of the mod that the player runs
	 * @return the result
	 */
	public static Result versionOf(ScConfig.Data config, String modVersion) {
		if (config == null || !config.allowlistLoaded()) {
			return new Result(Decision.ALLOW, "");
		}

		Optional<ScConfig.AllowedEntry> entry = config.allowedMods().stream()
				.filter(candidate -> MOD_ID.equalsIgnoreCase(candidate.id())
						|| MOD_ID.equalsIgnoreCase(candidate.name()))
				.findFirst();

		if (entry.isEmpty()) {
			// The mod pack does not name this mod - it says nothing about the version.
			return new Result(Decision.ALLOW, "");
		}

		String wanted = entry.get().version();

		if (wanted == null || wanted.isBlank()) {
			return new Result(Decision.ALLOW, "");
		}

		if (wanted.equalsIgnoreCase(modVersion == null ? "" : modVersion.trim())) {
			return new Result(Decision.ALLOW, "");
		}

		return new Result(Decision.WRONG_VERSION, "Die Secure Client Additions Mod");
	}

	/**
	 * Decides whether a player whose report was not accepted may play.
	 *
	 * <p>A report that does not fit - a wrong proof or a replay - is not a report. A
	 * player whose reports never arrive cannot be checked.</p>
	 *
	 * <p>The time until the server gives up is measured from the moment the player
	 * joined - the client needs a moment to answer the first question of the server.
	 * All the times here are milliseconds since the epoch, the same unit that
	 * {@link System#currentTimeMillis()} returns.</p>
	 *
	 * @param reportStatus the status of the last report
	 * @param reportAt when the last report arrived
	 * @param now the current time
	 * @param joinedAt when the player joined
	 * @param timeoutSeconds how long the server waits for a report
	 * @return the result
	 */
	public static Result missingReport(String reportStatus, long reportAt, long now,
			long joinedAt, int timeoutSeconds) {
		if (hasReport(reportStatus) && reportAt > 0) {
			// There is a report that was accepted - it was checked elsewhere.
			return new Result(Decision.ALLOW, "");
		}

		if (reportAt > 0) {
			// A report arrived, but it was not accepted - a report whose proof did
			// not fit, a report that was a replay, a report that the server
			// rejected. Such a report is no report: the player cannot be checked.
			return new Result(Decision.NO_REPORT, "Die Secure Client Additions Mod");
		}

		if (now - joinedAt < timeoutSeconds * 1000L) {
			// The server waits for the report - the player is not thrown out yet.
			return new Result(Decision.ALLOW, "");
		}

		return new Result(Decision.NO_REPORT, "Die Secure Client Additions Mod");
	}

}
