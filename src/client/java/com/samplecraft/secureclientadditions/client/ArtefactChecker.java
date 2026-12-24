package com.samplecraft.secureclientadditions.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.samplecraft.secureclientadditions.ArtefactAction;
import com.samplecraft.secureclientadditions.ArtefactOwner;
import com.samplecraft.secureclientadditions.ArtefactOwnership;
import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.FileBlocking;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.AdminSettings;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.SelfUpdate;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Compares the installed artefacts with the allow list of the mod pack repository.
 *
 * <p>Every artefact is checked by name, by SHA-256 hash and - if the allow list entry defines
 * one - by version. Artefacts that do not fit the allow list are reported as a violation.</p>
 *
 * <p>What happens with a violation depends on who owns the file - see
 * {@link ArtefactRules}:</p>
 *
 * <ul>
 *   <li>a file of the launcher is never touched: the launcher is in charge of it and may
 *       update it at any time,</li>
 *   <li>a file in a place that the launcher manages - its mod cache - is only reported:
 *       the launcher would only download it again,</li>
 *   <li>a file of the player is blocked: it is renamed and is therefore not loaded the next
 *       time the game starts. It is never deleted,</li>
 *   <li>a file of the mod pack is downloaded again,</li>
 *   <li>a file of the installation is only reported.</li>
 * </ul>
 */
public final class ArtefactChecker {
	/**
	 * A single violation of the allow list.
	 *
	 * @param file the file of the artefact - it points to exactly one file, while the name
	 *     alone does not: two mods can have the same name and belong to different files
	 * @param owner who owns the file
	 * @param action what the mod does with the file
	 */
	public record Violation(InstalledArtefacts.Kind kind, String name, String id, String version,
			String expectedHash, String actualHash, String reason, Path file,
			ArtefactOwner owner, ArtefactAction action) {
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

		/** The violations that are only reported. */
		public List<Violation> reports() {
			return violations.stream().filter(violation -> violation.action() == ArtefactAction.REPORT)
					.toList();
		}

		/** The violations that lead to a blocked file. */
		public List<Violation> blocks() {
			return violations.stream().filter(violation -> violation.action() == ArtefactAction.BLOCK)
					.toList();
		}

		/** The violations whose file belongs to the mod pack and is downloaded again. */
		public List<Violation> repairs() {
			return violations.stream().filter(violation -> violation.action() == ArtefactAction.REPAIR)
					.toList();
		}
	}

	/**
	 * The result of the blocking of the violations.
	 *
	 * @param blocked the files that were renamed and are not loaded the next time the game
	 *     starts
	 * @param pending the files that exist but are locked by the running game - they are
	 *     renamed after the game has stopped
	 * @param failed the violations without a file that could be blocked, for example an
	 *     agent that was started from a library of the system
	 */
	public record Blocking(List<Path> blocked, List<Path> pending, List<Violation> failed) {
		public boolean isEmpty() {
			return blocked.isEmpty() && pending.isEmpty() && failed.isEmpty();
		}

		/** Whether a file was renamed or will be renamed. */
		public boolean hasFiles() {
			return !blocked.isEmpty() || !pending.isEmpty();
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
			return check(config, InstalledArtefacts.ownership());
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.error(
					"The installed artefacts could not be read: {}", t.toString(), t);
			return new Result(List.of(), List.of());
		}
	}

	/**
	 * Checks all installed artefacts against the allow list.
	 *
	 * @param config the configuration of the mod pack
	 * @param ownership the paths that say who owns an installed file
	 * @return the result of the check
	 */
	public static Result check(ScConfig.Data config, ArtefactOwnership ownership) {
		List<Violation> violations = new ArrayList<>();
		List<String> allowed = new ArrayList<>();

		// The block list of the mod pack can be switched off by the administrator of the
		// client - for example to try out what the client does without it.
		List<String> blocked = AdminSettings.get().applyBlocklist()
				? config.blockedKeywords()
				: List.of();

		// An empty allow list means "nothing is configured yet". Nothing is removed in that
		// case, otherwise a temporarily unreachable repository would delete every mod.
		//
		// For the mods this rule stays in force: an empty list would otherwise take every
		// mod of the player away, including the mods of the mod pack itself. The player
		// would not be able to play at all - and the check would not have found a cheat,
		// it would have broken the game.
		if (ArtefactRules.checksMods(config)) {
			safely("mods", () -> checkMods(config, ownership, blocked, violations, allowed));
		} else if (config.modCheckEnabled()) {
			SecureClientAdditions.LOGGER.warn("The mod allow list is empty - no mod is checked");
		}

		// The resource packs and the shaders are the other way round: here the list is a
		// positive list. If the administrator does not name a shader, then no shader is
		// allowed - otherwise a player could simply add one that the administrator never
		// saw. That is only true when the allow list was really read: a repository that
		// cannot be reached must not take the shader of the player away.
		if (config.resourcePackCheckEnabled()) {
			if (ArtefactRules.checksResourcePacks(config)) {
				safely("resource packs", () -> checkArtefacts(config, ownership, blocked,
						config.allowedResourcePacks(), InstalledArtefacts.resourcePacks(),
						violations, allowed));
			} else {
				SecureClientAdditions.LOGGER.warn("The allow list was not read - no resource pack is checked");
			}
		}

		if (config.shaderCheckEnabled()) {
			if (ArtefactRules.checksShaders(config)) {
				safely("shaders", () -> checkArtefacts(config, ownership, blocked,
						config.allowedShaders(), InstalledArtefacts.shaders(), violations, allowed));
			} else {
				SecureClientAdditions.LOGGER.warn("The allow list was not read - no shader is checked");
			}
		}

		// Injections are always checked. An empty agent list means that no injection is allowed
		// at all, otherwise an injected agent would slip through the check. That is also the
		// case when the mod pack cannot be reached: the agent is the one threat that is
		// found from the outside, so it is assumed to be there when nothing is known.
		if (config.injectionCheckEnabled()) {
			safely("injections", () -> checkArtefacts(config, ownership, blocked,
					config.allowedAgents(), InstalledArtefacts.injections(), violations, allowed));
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

	private static void checkMods(ScConfig.Data config, ArtefactOwnership ownership,
			List<String> blockedKeywords, List<Violation> violations, List<String> allowed) {
		for (InstalledArtefacts.Artefact artefact : InstalledArtefacts.mods()) {
			if (isThisMod(artefact)) {
				// The mod itself is never a violation. It updates itself from the mod pack,
				// and until that update has happened the installed file is the old one - a
				// hash or version check would make the mod delete itself.
				allowed.add(artefact.name());
				continue;
			}

			ScConfig.AllowedEntry entry = findEntry(config.allowedMods(), artefact);

			ArtefactRules.Verdict verdict = ArtefactRules.check(blockedKeywords, entry,
					artefact.id(), artefact.name(), artefact.version(), artefact.sha256(),
					artefact.fileName());

			verdict = applyAdminRules(verdict, artefact.id());

			if (verdict == ArtefactRules.Verdict.NOT_ALLOWED && isIgnored(config, artefact)) {
				// The mod belongs to the game or to the loader and must not be touched.
				allowed.add(artefact.name());
				continue;
			}

			ArtefactOwner owner = ArtefactRules.ownerOf(entry, ownership.ownerOf(artefact.file()),
					false, artefact.fileName());
			ArtefactAction action = ArtefactRules.actionFor(entry, verdict, owner,
					ownership.isManagedByTheLauncher(artefact.file()), artefact.fileName());

			if (action == ArtefactAction.NONE) {
				// The file belongs to the launcher of the player: the launcher is in
				// charge of it and may update it whenever it wants.
				allowed.add(artefact.name());
				continue;
			}

			violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
					artefact.version(), expectedHash(entry), artefact.sha256(), reasonOf(verdict),
					artefact.file(), owner, action));
		}
	}

	/** The hash the allow list expects. */
	private static String expectedHash(ScConfig.AllowedEntry entry) {
		if (entry == null) {
			return "";
		}

		return entry.sha256() == null ? "" : entry.sha256();
	}

	/** The text that says what the check found. */
	private static String reasonOf(ArtefactRules.Verdict verdict) {
		return switch (verdict) {
			case BLOCKED -> "Name ist auf der Blockliste";
			case NOT_ALLOWED -> "nicht auf der Allowlist";
			case HASH_MISMATCH -> "SHA-256 weicht ab";
			case VERSION_MISMATCH -> "Version weicht ab";
			default -> "";
		};
	}

	/**
	 * The rules of the administrator of the client.
	 *
	 * <p>The administrator can let a single mod pass and can forbid a single mod by hand.
	 * The rules only apply to the mods of the player: the files of the launcher stay
	 * untouched.</p>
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
	 * The entries of the launcher whose file is not installed.
	 *
	 * <p>The client never installs a file of the launcher - the launcher has to deliver
	 * it. If such a file is missing, the client cannot fix that: the player has to import
	 * the mod pack again, or the launcher has to install the mod. The client says so in
	 * its log, because a missing file of the launcher is otherwise invisible.</p>
	 *
	 * <p>Only the entries that name a version or a hash are reported. The entries of the
	 * official pack name neither: the launcher installs them depending on the loader and
	 * the Minecraft version, so a missing one is normal and not worth a warning.</p>
	 *
	 * @param allowList the allow list of the mod pack
	 * @param artefacts the installed artefacts
	 * @return the entries of the launcher whose file is not installed
	 */
	public static List<ScConfig.AllowedEntry> missingLauncherFiles(List<ScConfig.AllowedEntry> allowList,
			List<InstalledArtefacts.Artefact> artefacts) {
		List<ScConfig.AllowedEntry> missing = new ArrayList<>();

		if (allowList == null || artefacts == null) {
			return List.of();
		}

		for (ScConfig.AllowedEntry entry : allowList) {
			if (!entry.isLauncherOwned() || !isPinned(entry)) {
				continue;
			}

			boolean found = false;

			for (InstalledArtefacts.Artefact artefact : artefacts) {
				if (entry.matchesName(artefact.id()) || entry.matchesName(artefact.name())
						|| entry.matchesName(artefact.fileName())
						// Der Unterschied zwischen einem Bindestrich, einem Unterstrich
						// und einem Leerzeichen ist keiner: das offizielle Paket nennt eine
						// Mod nach dem Slug ihres Projekts, die Mod selbst kuendigt eine
						// andere id an.
						|| ArtefactRules.matchesLoosely(entry, artefact.id())
						|| ArtefactRules.matchesLoosely(entry, artefact.name())
						|| ArtefactRules.matchesLoosely(entry, artefact.fileName())) {
					found = true;
					break;
				}
			}

			if (!found) {
				missing.add(entry);
			}
		}

		return List.copyOf(missing);
	}

	/** Whether the entry names a version or a hash - only then is a file of the launcher expected. */
	private static boolean isPinned(ScConfig.AllowedEntry entry) {
		return entry.hasHash() || (entry.version() != null && !entry.version().isBlank());
	}

	private static void checkArtefacts(ScConfig.Data config, ArtefactOwnership ownership,
			List<String> blockedKeywords, List<ScConfig.AllowedEntry> allowList,
			List<InstalledArtefacts.Artefact> artefacts, List<Violation> violations, List<String> allowed) {
		for (InstalledArtefacts.Artefact artefact : artefacts) {
			ScConfig.AllowedEntry entry = findEntry(allowList, artefact);

			// Die Entscheidung steht in ArtefactRules - sie kann ohne das Spiel geprueft
			// werden. Hier wird nur festgehalten, was sie ergeben hat.
			ArtefactRules.Verdict verdict = ArtefactRules.check(blockedKeywords, entry,
					artefact.id(), artefact.name(), artefact.version(), artefact.sha256(),
					artefact.fileName());

			verdict = applyAdminRules(verdict, artefact.id());

			ArtefactOwner owner = ArtefactRules.ownerOf(entry, ownership.ownerOf(artefact.file()),
					false, artefact.fileName());
			// Resource packs, shaders and injections do not lie in the mod cache of the
			// launcher - they are always in the game directory or outside of it. The
			// rule that protects the files of the launcher therefore does not apply
			// to them.
			ArtefactAction action = ArtefactRules.actionFor(entry, verdict, owner, false,
					artefact.fileName());

			if (action == ArtefactAction.NONE) {
				allowed.add(artefact.name());
				continue;
			}

			violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
					artefact.version(), expectedHash(entry), artefact.sha256(), reasonOf(verdict),
					artefact.file(), owner, action));
		}
	}

	/** Finds the allow list entry that belongs to an artefact. */
	public static ScConfig.AllowedEntry findEntry(List<ScConfig.AllowedEntry> allowList,
			InstalledArtefacts.Artefact artefact) {
		return ArtefactRules.findEntry(allowList, artefact.id(), artefact.name(),
				artefact.fileName());
	}

	/**
	 * Mods that are part of the mod pack itself are always allowed. The mod pack defines which
	 * mods belong to it, everything else has to be listed explicitly.
	 */
	private static boolean isIgnored(ScConfig.Data config, InstalledArtefacts.Artefact artefact) {
		String id = artefact.id() == null ? "" : artefact.id().toLowerCase(java.util.Locale.ROOT);

		// The mod pack always contains the mod itself and Fabric API.
		if (ArtefactRules.isAlwaysAllowed(id)) {
			return true;
		}

		// The game itself, the java runtime and the libraries of the loader are mods too,
		// but they are not in the mods folder - the game jar lies in the libraries of the
		// launcher. They must never be removed, that would destroy the installation. A file
		// that lies in the mods folder is a mod of the player and is checked, even if it is
		// called "minecraft".
		//
		// Bei einem NoRisk-Profil ist das der Mods-Ordner des Spiels: der offizielle
		// Launcher legt die Mods eines ModPacks dort ab, auch wenn der Loader seinen
		// eigenen Ordner hat.
		if (ArtefactRules.isOwnedByTheInstallation(id)) {
			return !InstalledArtefacts.isPlayerModFile(artefact.file());
		}

		return false;
	}

	/** Whether a file lies inside the directory of the game. */
	private static boolean liesInGameDirectory(java.nio.file.Path file, java.nio.file.Path gameDirectory) {
		if (file == null || gameDirectory == null) {
			return false;
		}

		try {
			return file.toAbsolutePath().normalize().startsWith(gameDirectory);
		} catch (Exception e) {
			return false;
		}
	}

	/** The directory of the game - the files of the player lie in it. */
	private static java.nio.file.Path gameDirectory() {
		try {
			return FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
		} catch (Exception e) {
			return null;
		}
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

	/**
	 * Blocks every file that is not allowed. The file is renamed and is therefore not loaded
	 * the next time the game starts - it is never deleted.
	 *
	 * @param violations the violations that were found
	 * @param artefacts the installed artefacts
	 * @return what happened to the files
	 */
	public static Blocking blockViolations(List<Violation> violations,
			List<InstalledArtefacts.Artefact> artefacts) {
		return blockViolations(violations, artefacts, gameDirectory());
	}

	/**
	 * Blocks every file that is not allowed.
	 *
	 * @param violations the violations that were found
	 * @param artefacts the installed artefacts
	 * @param gameDirectory the directory of the game - an agent outside of it belongs to
	 *     the installation and may not be touched
	 * @return what happened to the files
	 */
	static Blocking blockViolations(List<Violation> violations,
			List<InstalledArtefacts.Artefact> artefacts, java.nio.file.Path gameDirectory) {
		List<Path> blocked = new ArrayList<>();
		List<Path> pending = new ArrayList<>();
		List<Violation> failed = new ArrayList<>();

		if (violations == null || artefacts == null) {
			return new Blocking(List.of(), List.of(), List.of());
		}

		for (Violation violation : violations) {
			// An agent is already part of the running process - it cannot be taken out
			// of it. A not allowed agent therefore always stops the game, also when its
			// file belongs to the installation and must not be touched.
			//
			// This case comes before the action: the action only says what happens to
			// the file, and the file is not the problem here - the agent that runs is.
			if (violation.kind() == InstalledArtefacts.Kind.AGENT
					&& violation.file() != null
					&& !liesInGameDirectory(violation.file(), gameDirectory)) {
				// The agent lies outside of the game - it belongs to the installation,
				// for example to the launcher. The file stays and the game is stopped
				// instead. The mod pack can name the agent in its allow list, then it
				// is allowed.
				SecureClientAdditions.LOGGER.warn("The not allowed agent {} lies outside of the game "
						+ "directory and is not blocked - the game is stopped instead", violation.file());
				failed.add(violation);
				continue;
			}

			if (violation.action() != ArtefactAction.BLOCK) {
				// Only a file of the player is blocked. A file that is only reported is
				// not touched at all.
				continue;
			}

			boolean handled = false;

			for (InstalledArtefacts.Artefact artefact : artefacts) {
				if (!belongsTo(violation, artefact)) {
					continue;
				}

				handled = true;

				if (artefact.file() == null) {
					// There is no file that could be blocked - an agent that was started
					// from a library of the system for example. Nothing can be done about
					// it, so the violation is reported as failed.
					failed.add(violation);
					break;
				}

				blockFile(artefact, violation, blocked, pending, failed);
				break;
			}

			if (!handled) {
				failed.add(violation);
			}
		}

		return new Blocking(List.copyOf(blocked), List.copyOf(pending), List.copyOf(failed));
	}

	/**
	 * Blocks the file of an artefact by renaming it.
	 *
	 * <p>The file stays on the disk. It is only renamed, so that the loader does not take
	 * it the next time the game starts.</p>
	 */
	private static void blockFile(InstalledArtefacts.Artefact artefact, Violation violation,
			List<Path> blocked, List<Path> pending, List<Violation> failed) {
		try {
			FileBlocking.Outcome outcome = FileBlocking.block(artefact.file());

			switch (outcome) {
				case BLOCKED -> {
					blocked.add(artefact.file());
					SecureClientAdditions.LOGGER.warn("Blocked not allowed {}: {} (the file was renamed, "
							+ "it is not deleted)", violation.kind().label(), artefact.file());
				}
				case NOTHING -> {
					// The file is not there any more - there is nothing to block.
					SecureClientAdditions.LOGGER.info("The {} is not there any more: {}",
							violation.kind().label(), artefact.file());
				}
				case PENDING -> {
					// On Windows the jar of a loaded mod is locked by the running game. The
					// file is renamed after the game has stopped.
					SecureClientAdditions.LOGGER.warn("The not allowed {} is locked and is renamed "
							+ "after the game has stopped: {}", violation.kind().label(), artefact.file());
					pending.add(artefact.file());
				}
				default -> failed.add(violation);
			}
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.error("Could not block {}", artefact.file(), e);
			failed.add(violation);
		}
	}

	/**
	 * Whether the artefact is the one the violation is about.
	 *
	 * <p>The name alone is not enough: two mods can have the same name and belong to
	 * different files. The wrong file would be blocked then - for example the file of a
	 * mod that is allowed.</p>
	 *
	 * @param violation the violation
	 * @param artefact the artefact of the installed files
	 * @return whether the artefact is the one the violation is about
	 */
	private static boolean belongsTo(Violation violation, InstalledArtefacts.Artefact artefact) {
		if (artefact.kind() != violation.kind()) {
			return false;
		}

		if (!artefact.name().equals(violation.name())) {
			return false;
		}

		// The file points to exactly one file.
		if (violation.file() != null && artefact.file() != null) {
			return sameFile(violation.file(), artefact.file());
		}

		// Without a file the id has to match. An empty id is no sign - not every
		// artefact has one.
		if (isSet(violation.id()) && isSet(artefact.id())) {
			return violation.id().equals(artefact.id());
		}

		return true;
	}

	/** Whether two paths point to the same file. */
	private static boolean sameFile(Path first, Path second) {
		return first.toAbsolutePath().normalize().equals(second.toAbsolutePath().normalize());
	}

	/** Whether a value is there. */
	private static boolean isSet(String value) {
		return value != null && !value.isEmpty();
	}
}
