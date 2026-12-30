package com.samplecraft.secureclientadditions.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.AdminSettings;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.SelfUpdate;

/**
 * Compares the installed artefacts with the allow list of the mod pack repository.
 *
 * <p>Every artefact is checked by name, by SHA-256 hash and - if the allow list entry defines
 * one - by version. The check looks at the <em>loaded</em> mods and at <em>every</em> file that
 * lies in the resource pack and the shader folder, activated or not. What the allow list
 * requires but the game does not have is reported as missing - unless the entry is optional.</p>
 *
 * <p><strong>The check never touches a file.</strong> Nothing is blocked, renamed, deleted or
 * downloaded. A violation is only reported: to the player, who then knows what is wrong and how
 * to change it, and to the server, which applies the same rules. Where a file lies and who put
 * it there does not matter - only whether it fits the allow list.</p>
 */
public final class ArtefactChecker {
	/**
	 * A single violation of the allow list.
	 *
	 * @param kind what kind of artefact it is
	 * @param name the display name of the artefact - or of the missing entry
	 * @param id the id of the artefact, or of the missing entry
	 * @param version the version that is installed, empty when there is none
	 * @param expectedVersion the version the allow list expects, empty when it names none
	 * @param expectedHash the hash the allow list expects, empty when it names none
	 * @param actualHash the hash of the installed file
	 * @param reason what the check found, in the words of the player
	 * @param fix how the player changes it, in the words of the player
	 * @param file the file of the artefact, or {@code null} when the artefact is missing
	 */
	public record Violation(InstalledArtefacts.Kind kind, String name, String id, String version,
			String expectedVersion, String expectedHash, String actualHash, String reason, String fix,
			Path file) {
		@Override
		public String toString() {
			return kind.label() + " '" + name + "'" + (reason.isEmpty() ? "" : " (" + reason + ")");
		}
	}

	/** The result of a check run. */
	public record Result(List<Violation> violations, List<String> allowed) {
		public boolean isClean() {
			return violations.isEmpty();
		}
	}

	private ArtefactChecker() {
	}

	/**
	 * Checks all installed artefacts against the allow list.
	 *
	 * <p>The check always gives a result back, also when the files could not be read.
	 * An error that ends the whole check would leave every file of the player
	 * unchecked - and the player would keep a cheat that nobody looked at. The error
	 * goes into the log with its stack trace, so that the cause is visible.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @return the result of the check
	 */
	public static Result check(ScConfig.Data config) {
		try {
			return check(config, InstalledArtefacts.mods(), InstalledArtefacts.resourcePacks(),
					InstalledArtefacts.shaders(), InstalledArtefacts.injections());
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.error(
					"The installed artefacts could not be read: {}", t.toString(), t);
			return new Result(List.of(), List.of());
		}
	}

	/**
	 * Checks the given artefacts against the allow list.
	 *
	 * <p>This is the whole check over lists that are already read - the game is not needed
	 * here, so every rule can be tested on its own. Nothing is changed on the disk: the
	 * result only names the violations and how the player fixes them.</p>
	 *
	 * @param config the configuration of the mod pack
	 * @param mods the loaded mods
	 * @param resourcePacks every file in the resource pack folder, activated or not
	 * @param shaders every file in the shader folder, activated or not
	 * @param agents the injections that run in this game
	 * @return the result of the check
	 */
	static Result check(ScConfig.Data config, List<InstalledArtefacts.Artefact> mods,
			List<InstalledArtefacts.Artefact> resourcePacks, List<InstalledArtefacts.Artefact> shaders,
			List<InstalledArtefacts.Artefact> agents) {
		List<Violation> violations = new ArrayList<>();
		List<String> allowed = new ArrayList<>();

		// The block list of the mod pack can be switched off by the administrator of the
		// client - for example to try out what the client does without it.
		List<String> blocked = AdminSettings.get().applyBlocklist()
				? config.blockedKeywords()
				: List.of();

		List<InstalledArtefacts.Artefact> modList = mods == null ? List.of() : mods;
		List<InstalledArtefacts.Artefact> packList = resourcePacks == null ? List.of() : resourcePacks;
		List<InstalledArtefacts.Artefact> shaderList = shaders == null ? List.of() : shaders;
		List<InstalledArtefacts.Artefact> agentList = agents == null ? List.of() : agents;

		// An empty allow list means "nothing is configured yet". Nothing is reported in that
		// case, otherwise a temporarily unreachable repository would report every mod.
		//
		// For the mods this rule stays in force: an empty list would otherwise report every
		// mod of the player, including the mods of the mod pack itself. The player would not
		// be able to play at all - and the check would not have found a cheat, it would have
		// broken the game.
		if (ArtefactRules.checksMods(config)) {
			safely("mods", () -> checkMods(config, blocked, modList, violations, allowed));
			safely("missing mods", () -> checkMissing(config.allowedMods(), modList,
					InstalledArtefacts.Kind.MOD, "Mods-Ordner", violations));
		} else if (config.modCheckEnabled()) {
			SecureClientAdditions.LOGGER.warn("The mod allow list is empty - no mod is checked");
		}

		// The resource packs and the shaders are the other way round: here the list is a
		// positive list. If the administrator does not name a shader, then no shader is
		// allowed - otherwise a player could simply add one that the administrator never
		// saw. That is only true when the allow list was really read: a repository that
		// cannot be reached must not report the shader of the player.
		if (config.resourcePackCheckEnabled()) {
			if (ArtefactRules.checksResourcePacks(config)) {
				safely("resource packs", () -> checkArtefacts(config, blocked,
						InstalledArtefacts.Kind.RESOURCE_PACK, config.allowedResourcePacks(), packList, violations, allowed));
				safely("missing resource packs", () -> checkMissing(config.allowedResourcePacks(),
						packList, InstalledArtefacts.Kind.RESOURCE_PACK, "resourcepacks", violations));
			} else {
				SecureClientAdditions.LOGGER.warn("The allow list was not read - no resource pack is checked");
			}
		}

		if (config.shaderCheckEnabled()) {
			if (ArtefactRules.checksShaders(config)) {
				safely("shaders", () -> checkArtefacts(config, blocked,
						InstalledArtefacts.Kind.SHADER, config.allowedShaders(), shaderList, violations, allowed));
				safely("missing shaders", () -> checkMissing(config.allowedShaders(), shaderList,
						InstalledArtefacts.Kind.SHADER, "shaderpacks", violations));
			} else {
				SecureClientAdditions.LOGGER.warn("The allow list was not read - no shader is checked");
			}
		}

		// Injections are always checked. An empty agent list means that no injection is allowed
		// at all, otherwise an injected agent would slip through the check. That is also the
		// case when the mod pack cannot be reached: the agent is the one threat that is
		// found from the outside, so it is assumed to be there when nothing is known.
		//
		// An entry of the agent list only permits an injection - it does not require one.
		// A missing entry is therefore never a violation.
		if (config.injectionCheckEnabled()) {
			safely("injections", () -> checkArtefacts(config, blocked,
					InstalledArtefacts.Kind.AGENT, config.allowedAgents(), agentList, violations, allowed));
		}

		return new Result(List.copyOf(violations), List.copyOf(allowed));
	}

	/**
	 * Runs one part of the check without letting it end the whole check.
	 *
	 * <p>A single broken file must not take the whole check with it: the other files
	 * would then not be checked at all, and the player would keep a cheat that the
	 * check did not look at. The error goes into the log with its stack trace, so that
	 * the cause is visible.</p>
	 *
	 * @param what the name of the part of the check
	 * @param work the work
	 */
	private static void safely(String what, Runnable work) {
		try {
			work.run();
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.error("The {} could not be checked: {}", what, t.toString(), t);
		}
	}

	private static void checkMods(ScConfig.Data config, List<String> blockedKeywords,
			List<InstalledArtefacts.Artefact> mods, List<Violation> violations, List<String> allowed) {
		for (InstalledArtefacts.Artefact artefact : mods) {
			if (isThisMod(artefact)) {
				// The mod itself is never a violation. It updates itself from the mod pack,
				// and until that update has happened the installed file is the old one - a
				// hash or version check would report the mod itself.
				allowed.add(artefact.name());
				continue;
			}

			ScConfig.AllowedEntry entry = findEntry(config.allowedMods(), artefact);

			ArtefactRules.Verdict verdict = ArtefactRules.check(blockedKeywords, entry,
					artefact.id(), artefact.name(), artefact.version(), artefact.sha256(),
					artefact.fileName());

			verdict = applyAdminRules(verdict, artefact.id());

			if (verdict == ArtefactRules.Verdict.NOT_ALLOWED && isIgnored(artefact)) {
				// The mod belongs to the game or to the loader - it is not a mod of the
				// player and does not have to be named in the allow list.
				allowed.add(artefact.name());
				continue;
			}

			if (verdict == ArtefactRules.Verdict.ALLOWED) {
				allowed.add(artefact.name());
				continue;
			}

			violations.add(violationOf(artefact, entry, verdict));
		}
	}

	private static void checkArtefacts(ScConfig.Data config, List<String> blockedKeywords,
			InstalledArtefacts.Kind kind, List<ScConfig.AllowedEntry> allowList,
			List<InstalledArtefacts.Artefact> artefacts, List<Violation> violations,
			List<String> allowed) {
		for (InstalledArtefacts.Artefact artefact : artefacts) {
			ScConfig.AllowedEntry entry = findEntry(allowList, artefact);

			if (kind == InstalledArtefacts.Kind.AGENT && entry != null
					&& !entry.hasTarget()
					&& (entry.sha256() == null || entry.sha256().isBlank())
					&& (artefact.name() == null
							|| !artefact.name().equalsIgnoreCase(entry.name()))) {
				// Ein Eintrag nur mit Namen nennt eine Option ohne Datei - die
				// Konfigurationsoption "log4j" des Launchers. Er erlaubt genau
				// diese Angabe und keine Datei gleichen Stammes: eine Agent-Datei
				// muss mit ihrem vollen Namen im Eintrag stehen. Sonst waere
				// "log4j.jar" durch den Eintrag "log4j" erlaubt.
				entry = null;
			}

			// Die Entscheidung steht in ArtefactRules - sie kann ohne das Spiel geprueft
			// werden. Hier wird nur festgehalten, was sie ergeben hat.
			ArtefactRules.Verdict verdict = ArtefactRules.check(blockedKeywords, entry,
					artefact.id(), artefact.name(), artefact.version(), artefact.sha256(),
					artefact.fileName());

			verdict = applyAdminRules(verdict, artefact.id());

			if (verdict == ArtefactRules.Verdict.ALLOWED) {
				allowed.add(artefact.name());
				continue;
			}

			violations.add(violationOf(artefact, entry, verdict));
		}
	}

	/**
	 * Reports the entries of the allow list whose artefact is not there.
	 *
	 * <p>An optional entry may be missing - it is written for the alternatives of a pack, of
	 * which only one is ever installed. Every other entry has to be there: the game the
	 * player plays has to be the game the mod pack allows.</p>
	 *
	 * @param allowList the entries of one kind
	 * @param artefacts the artefacts that are there
	 * @param kind what kind of artefact is missing
	 * @param folder the folder the player puts the file into, for the text
	 * @param violations the violations, to add to
	 */
	private static void checkMissing(List<ScConfig.AllowedEntry> allowList,
			List<InstalledArtefacts.Artefact> artefacts, InstalledArtefacts.Kind kind, String folder,
			List<Violation> violations) {
		if (allowList == null) {
			return;
		}

		for (ScConfig.AllowedEntry entry : allowList) {
			if (entry == null || entry.optional() || !ArtefactRules.isNamed(entry) || isPresent(entry, artefacts)) {
				continue;
			}

			String name = displayName(entry);

			violations.add(new Violation(kind, name, text(entry.id()),
					"", text(entry.version()), text(entry.sha256()), "",
					"fehlt", fixForMissing(kind, entry, folder), null));
		}
	}

	/** Whether an artefact that belongs to the entry is there. */
	private static boolean isPresent(ScConfig.AllowedEntry entry,
			List<InstalledArtefacts.Artefact> artefacts) {
		for (InstalledArtefacts.Artefact artefact : artefacts) {
			if (artefact != null && ArtefactRules.matches(entry, artefact.id(), artefact.name(),
					artefact.fileName())) {
				return true;
			}
		}

		return false;
	}

	/** The violation that a verdict about an installed artefact becomes. */
	private static Violation violationOf(InstalledArtefacts.Artefact artefact,
			ScConfig.AllowedEntry entry, ArtefactRules.Verdict verdict) {
		String expectedVersion = entry == null ? "" : text(entry.version());
		String expectedHash = entry == null ? "" : text(entry.sha256());
		String name = artefact.name() == null || artefact.name().isBlank()
				? displayName(artefact) : artefact.name();

		return new Violation(artefact.kind(), name, text(artefact.id()), text(artefact.version()),
				expectedVersion, expectedHash, text(artefact.sha256()), reasonOf(verdict),
				fixOf(artefact, entry, verdict), artefact.file());
	}

	/** The text that says what the check found. */
	private static String reasonOf(ArtefactRules.Verdict verdict) {
		return switch (verdict) {
			case BLOCKED -> "steht auf der Blockliste";
			case NOT_ALLOWED -> "ist nicht auf der Allowlist";
			case HASH_MISMATCH -> "die Datei wurde veraendert (SHA-256 passt nicht zur Allowlist)";
			case VERSION_MISMATCH -> "falsche Version";
			default -> "";
		};
	}

	/**
	 * How the player changes a file that does not fit.
	 *
	 * <p>The client changes nothing itself - the player does. The text therefore says what
	 * he has to do: remove the file, put the allowed file back, or install the right version.</p>
	 *
	 * @param artefact the artefact that does not fit
	 * @param entry the entry that belongs to it, or {@code null}
	 * @param verdict what the check found
	 * @return the instruction for the player
	 */
	private static String fixOf(InstalledArtefacts.Artefact artefact, ScConfig.AllowedEntry entry,
			ArtefactRules.Verdict verdict) {
		String fileName = artefact.fileName();
		String name = artefact.name() == null || artefact.name().isBlank()
				? displayName(artefact) : artefact.name();

		return switch (verdict) {
			case BLOCKED -> "Entferne die Datei"
					+ (fileName.isBlank() ? "" : " `" + fileName + "`")
					+ " aus dem Spiel und starte neu. Der Name steht auf der Blockliste des ModPacks.";
			case HASH_MISMATCH -> "Stelle die erlaubte Datei wieder her"
					+ sourceHint(entry) + " und starte das Spiel neu.";
			case VERSION_MISMATCH -> "Installiere die Version `" + text(entry == null ? null : entry.version())
					+ "` von `" + name + "`"
					+ (text(artefact.version()).isBlank() ? ""
							: " (installiert ist `" + artefact.version() + "`)")
					+ sourceHint(entry) + ". Starte danach das Spiel neu.";
			case NOT_ALLOWED -> switch (artefact.kind()) {
				case MOD -> "Entferne die Datei `" + fileName
						+ "` aus dem Mods-Ordner und starte das Spiel neu.";
				case RESOURCE_PACK -> "Entferne die Datei `" + fileName
						+ "` aus dem Ordner `resourcepacks`.";
				case SHADER -> "Entferne die Datei `" + fileName
						+ "` aus dem Ordner `shaderpacks`.";
				case AGENT -> "Entferne den Agenten `" + name
						+ "` aus den Startargumenten des Launchers (z. B. -javaagent)"
						+ " und starte das Spiel neu.";
				default -> "Entferne die Datei `" + fileName + "` aus dem Spiel.";
			};
			default -> "";
		};
	}

	/**
	 * How the player provides an artefact that is missing.
	 *
	 * @param kind what kind of artefact is missing
	 * @param entry the entry that is not there
	 * @param folder the folder the file belongs into
	 * @return the instruction for the player
	 */
	private static String fixForMissing(InstalledArtefacts.Kind kind, ScConfig.AllowedEntry entry,
			String folder) {
		String name = displayName(entry);
		String target = entry.targetName();
		String version = text(entry.version());

		return switch (kind) {
			case MOD -> "Installiere die Mod `" + name + "`"
					+ (version.isBlank() ? "" : " in der Version `" + version + "`")
					+ (target.isBlank() ? "" : " (Datei `" + target + "`)")
					+ " in den Mods-Ordner" + sourceHint(entry) + " und starte das Spiel neu.";
			case RESOURCE_PACK, SHADER -> "Lege die Datei `"
					+ (target.isBlank() ? name : target) + "` in den Ordner `" + folder + "`"
					+ sourceHint(entry) + ".";
			default -> "Installiere `" + name + "`" + sourceHint(entry) + ".";
		};
	}

	/** Where the allowed file comes from, for the instruction - empty when the entry says nothing. */
	private static String sourceHint(ScConfig.AllowedEntry entry) {
		if (entry == null) {
			return "";
		}

		if (isSet(entry.url())) {
			return " (Download: " + entry.url().trim() + ")";
		}

		if (isSet(entry.file())) {
			return " (die Datei liegt im ModPack-Repository unter `" + entry.file().trim() + "`"
					+ " - kopiere sie in den richtigen Ordner)";
		}

		return "";
	}

	/** The name of an entry, for the player - the display name first, then the id, then the file. */
	private static String displayName(ScConfig.AllowedEntry entry) {
		if (isSet(entry.name())) {
			return entry.name().trim();
		}

		if (isSet(entry.id())) {
			return entry.id().trim();
		}

		return entry.targetName();
	}

	/** The name of an artefact, for the player. */
	private static String displayName(InstalledArtefacts.Artefact artefact) {
		if (artefact.name() != null && !artefact.name().isBlank()) {
			return artefact.name();
		}

		if (artefact.id() != null && !artefact.id().isBlank()) {
			return artefact.id();
		}

		return artefact.fileName();
	}

	/**
	 * The rules of the administrator of the client.
	 *
	 * <p>The administrator can let a single mod pass and can forbid a single mod by hand.</p>
	 *
	 * @param verdict what the check found
	 * @param id the id of the artefact
	 * @return the verdict after the rules of the administrator
	 */
	private static ArtefactRules.Verdict applyAdminRules(ArtefactRules.Verdict verdict, String id) {
		AdminSettings settings = AdminSettings.get();

		if (settings.isBlockedByHand(id)) {
			return ArtefactRules.Verdict.BLOCKED;
		}

		if (settings.isAllowedByHand(id) && verdict == ArtefactRules.Verdict.NOT_ALLOWED) {
			return ArtefactRules.Verdict.ALLOWED;
		}

		return verdict;
	}

	/** Whether the artefact is this mod itself. */
	private static boolean isThisMod(InstalledArtefacts.Artefact artefact) {
		return SelfUpdate.namesThisMod(artefact.id(), artefact.name());
	}

	/**
	 * Mods that are part of the game or of the loader are always allowed. They are not mods of
	 * the player and do not have to be named in the allow list. The mod itself is handled before.
	 */
	private static boolean isIgnored(InstalledArtefacts.Artefact artefact) {
		String id = artefact.id() == null ? "" : artefact.id().toLowerCase(java.util.Locale.ROOT);

		return ArtefactRules.isAlwaysAllowed(id) || ArtefactRules.isPartOfTheInstallation(id);
	}

	/** Finds the allow list entry that belongs to an artefact. */
	public static ScConfig.AllowedEntry findEntry(List<ScConfig.AllowedEntry> allowList,
			InstalledArtefacts.Artefact artefact) {
		return ArtefactRules.findEntry(allowList, artefact.id(), artefact.name(),
				artefact.fileName());
	}

	/** Removes the file extension from a file name. */
	public static String stripFileName(String name) {
		return ArtefactRules.stripFileName(name);
	}

	/**
	 * Removes a trailing version suffix from a name, for example {@code sodium-0.6.0} becomes
	 * {@code sodium}.
	 */
	public static String stripVersion(String name) {
		return ArtefactRules.stripVersion(name);
	}

	/** Whether a value is there. */
	private static boolean isSet(String value) {
		return value != null && !value.isBlank();
	}

	/** The value, or an empty text when there is none. */
	private static String text(String value) {
		return value == null ? "" : value;
	}
}
