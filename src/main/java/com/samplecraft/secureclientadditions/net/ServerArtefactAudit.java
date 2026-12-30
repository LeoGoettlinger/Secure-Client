package com.samplecraft.secureclientadditions.net;

import java.util.ArrayList;
import java.util.List;

import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Checks the resource packs, the shaders and the injections that the client reported.
 *
 * <p>The client reports what it found in the game of the player. The server compares that
 * with the allow list of the mod pack, so that a client which skips its own check cannot
 * play with a resource pack or a shader that the administrator does not allow.</p>
 *
 * <p>The server never touches a file of the player. It only reads the report and compares
 * it with the allow list - the decision is: the player may play or he may not.</p>
 *
 * <p>The rules of the three lists are not the same:</p>
 *
 * <ul>
 * <li>The resource packs and the shaders are <b>positive lists</b>. An empty list means
 * that nothing of that kind is allowed.</li>
 * <li>The injections are the opposite: an empty list means that <b>no</b> injection is
 * allowed at all. An injection that already runs cannot be stopped - the game has to end.
 * That is why an injection is always a violation when the list is empty.</li>
 * </ul>
 */
public final class ServerArtefactAudit {
	/** The kind of a file. */
	public enum Kind {
		/** A resource pack. */
		RESOURCE_PACK("Resource Pack"),

		/** A shader pack. */
		SHADER("Shader"),

		/** An injected agent. */
		AGENT("Injection");

		private final String label;

		Kind(String label) {
			this.label = label;
		}

		/** What the kind is called. */
		public String label() {
			return this.label;
		}
	}

	/**
	 * One file that the client reported and that the server does not allow.
	 *
	 * @param kind what kind of file it is
	 * @param name the name of the file
	 * @param reason why the server does not allow it
	 */
	public record Violation(Kind kind, String name, String reason) {
	}

	/** The result of the check. */
	public record Result(List<Violation> violations) {
		/** Whether everything the client reported is allowed. */
		public boolean isClean() {
			return this.violations.isEmpty();
		}
	}

	private ServerArtefactAudit() {
	}

	/**
	 * Checks the resource packs that the client reported.
	 *
	 * @param artefacts the resource packs of the client
	 * @param allowList the entries of the mod pack
	 * @return the result
	 */
	public static Result resourcePacks(List<ModReportPayload.ArtefactInfo> artefacts,
			List<ScConfig.AllowedEntry> allowList) {
		return check(Kind.RESOURCE_PACK, artefacts, allowList, true);
	}

	/**
	 * Checks the shaders that the client reported.
	 *
	 * @param artefacts the shaders of the client
	 * @param allowList the entries of the mod pack
	 * @return the result
	 */
	public static Result shaders(List<ModReportPayload.ArtefactInfo> artefacts,
			List<ScConfig.AllowedEntry> allowList) {
		return check(Kind.SHADER, artefacts, allowList, true);
	}

	/**
	 * Checks the injections that the client reported.
	 *
	 * @param artefacts the injections of the client
	 * @param allowList the entries of the mod pack
	 * @return the result
	 */
	public static Result agents(List<ModReportPayload.ArtefactInfo> artefacts,
			List<ScConfig.AllowedEntry> allowList) {
		// Eine leere Liste heisst: keine Injection ist erlaubt. Das ist der
		// einzige Unterschied zu den Packs und den Shadern.
		return check(Kind.AGENT, artefacts, allowList, false);
	}

	/**
	 * Checks the resource packs, the shaders and the injections of a report.
	 *
	 * <p>The rules are the same as the ones of the client: the administrator decides
	 * with his mod pack which of the three kinds are checked at all. The server must
	 * not be stricter than the client - a player may not be removed because of a
	 * check that the administrator switched off.</p>
	 *
	 * <p>The injections are the exception: the client checks them even when it could
	 * not read the allow list, because an injection is already running when the game
	 * starts and cannot be stopped any more. The server does the same.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @param resourcePacks the resource packs of the player
	 * @param shaders the shaders of the player
	 * @param agents the injections of the player
	 * @return the result
	 */
	public static Result all(ScConfig.Data config, List<ModReportPayload.ArtefactInfo> resourcePacks,
			List<ModReportPayload.ArtefactInfo> shaders,
			List<ModReportPayload.ArtefactInfo> agents) {
		List<Violation> violations = new ArrayList<>();

		if (config == null) {
			return new Result(List.of());
		}

		if (ArtefactRules.checksResourcePacks(config)) {
			violations.addAll(resourcePacks(resourcePacks, config.allowedResourcePacks()).violations());
		}

		if (ArtefactRules.checksShaders(config)) {
			violations.addAll(shaders(shaders, config.allowedShaders()).violations());
		}

		if (config.injectionCheckEnabled()) {
			violations.addAll(agents(agents, config.allowedAgents()).violations());
		}

		return new Result(List.copyOf(violations));
	}

	/**
	 * Checks one kind of file.
	 *
	 * <p>Every reported file has to fit the allow list - where it lies does not matter.
	 * For the positive lists (resource packs and shaders) the other direction counts
	 * too: an entry that is not there is missing, unless it is optional. An injection
	 * entry only permits - a missing permitted injection is no finding.</p>
	 *
	 * @param kind what kind of file it is
	 * @param artefacts the files of the client
	 * @param allowList the entries of the mod pack
	 * @param positive whether an empty list allows nothing
	 * @return the result
	 */
	public static Result check(Kind kind, List<ModReportPayload.ArtefactInfo> artefacts,
			List<ScConfig.AllowedEntry> allowList, boolean positive) {
		List<Violation> violations = new ArrayList<>();
		List<ModReportPayload.ArtefactInfo> reported = artefacts == null
				? List.of() : artefacts;

		for (ModReportPayload.ArtefactInfo artefact : reported) {
			if (artefact == null) {
				continue;
			}

			String reason = reason(kind, artefact, allowList, positive);

			if (reason != null) {
				violations.add(new Violation(kind, name(artefact), reason));
			}
		}

		if (positive && allowList != null) {
			for (ScConfig.AllowedEntry entry : allowList) {
				if (entry == null || entry.optional() || !ArtefactRules.isNamed(entry)
						|| isPresent(entry, reported)) {
					continue;
				}

				violations.add(new Violation(kind, displayName(entry),
						"fehlt - bitte installiere die Datei"));
			}
		}

		return new Result(List.copyOf(violations));
	}

	/** Whether a file that belongs to the entry is in the report. */
	private static boolean isPresent(ScConfig.AllowedEntry entry,
			List<ModReportPayload.ArtefactInfo> artefacts) {
		for (ModReportPayload.ArtefactInfo artefact : artefacts) {
			if (artefact != null && ArtefactRules.matches(entry, "", artefact.name(),
					artefact.file())) {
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
	 * Why the server does not allow the file, or {@code null} when it allows it.
	 *
	 * @param kind what kind of file it is
	 * @param artefact the file of the client
	 * @param allowList the entries of the mod pack
	 * @param positive whether an empty list allows nothing
	 * @return the reason, or {@code null}
	 */
	private static String reason(Kind kind, ModReportPayload.ArtefactInfo artefact,
			List<ScConfig.AllowedEntry> allowList, boolean positive) {
		List<ScConfig.AllowedEntry> entries = allowList == null ? List.<ScConfig.AllowedEntry>of() : allowList;

		if (entries.isEmpty()) {
			// Ohne Allowlist ist bei den Packs und den Shadern nichts erlaubt.
			// Bei den Injectionen ist es umgekehrt: eine leere Liste heisst, dass
			// keine Injection erlaubt ist.
			if (positive) {
				return "steht nicht auf der Allowlist - die Liste ist leer";
			}

			return "eine Injection ist auf diesem Server nicht erlaubt";
		}

		ScConfig.AllowedEntry entry = ArtefactRules.findEntry(entries, "", artefact.name(),
				artefact.file());

		if (entry == null) {
			return "steht nicht auf der Allowlist";
		}

		if (!ArtefactRules.allowsArtefact(entry, artefact.file())) {
			return "die Allowlist erlaubt diese Datei nicht";
		}

		if (entry.hasTarget() && !artefact.hasFile()) {
			// Die Allowlist nennt eine Datei, der Report aber keinen Namen. Ohne
			// den Namen kann der Server nicht sagen, ob die Datei auf der Platte
			// die erlaubte ist - und "es ist wahrscheinlich die erlaubte" reicht
			// nicht.
			return "der Report nennt keinen Dateinamen, die Allowlist verlangt aber einen";
		}

		if (entry.hasHash() && !artefact.hasHash()) {
			// Die Allowlist nennt einen SHA-256, der Report keinen. Ohne den Hash
			// kann der Server die Datei nicht pruefen - eine gemeldete Datei, die
			// nicht geprueft werden kann, ist nicht erlaubt.
			return "der Report nennt keinen SHA-256, die Allowlist verlangt aber einen";
		}

		if (entry.hasHash() && !entry.matchesHash(artefact.sha256())) {
			return "der SHA-256 der Datei weicht von der Allowlist ab";
		}

		if (artefact.version() != null && !artefact.version().isBlank()
				&& !entry.matchesVersion(artefact.version())) {
			// Die Allowlist nennt eine Version und der Report nennt auch eine -
			// aber eine andere. Das wird geprueft, wenn beide sie kennen: eine
			// Resource Pack ist ein Zip und hat keine Version, die der Client
			// lesen koennte. Der SHA-256 ist in dem Fall das, was zaehlt.
			return "die Version der Datei weicht von der Allowlist ab";
		}

		return null;
	}

	/** The name of the file, for the message. */
	private static String name(ModReportPayload.ArtefactInfo artefact) {
		if (artefact.name() != null && !artefact.name().isBlank()) {
			return artefact.name();
		}

		return artefact.hasFile() ? artefact.file() : "?";
	}
}
