package com.samplecraft.secureclientadditions.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.samplecraft.secureclientadditions.ArtefactRules;
import com.samplecraft.secureclientadditions.FileRemoval;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.SelfUpdate;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Compares the installed artefacts with the allow list of the mod pack repository.
 *
 * <p>Every artefact is checked by name, by SHA-256 hash and - if the allow list entry defines
 * one - by version. Artefacts that are not on the allow list are reported as a violation.</p>
 */
public final class ArtefactChecker {
	/**
	 * A single violation of the allow list.
	 *
	 * @param file the file of the artefact - it points to exactly one file, while the name
	 *     alone does not: two mods can have the same name and belong to different files
	 */
	public record Violation(InstalledArtefacts.Kind kind, String name, String id, String version,
			String expectedHash, String actualHash, String reason, Path file) {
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

	/**
	 * The result of the removal of the violations.
	 *
	 * @param removed the files that were deleted right away
	 * @param pending the files that exist but could not be deleted yet - they are locked by
	 *     the running game and are deleted after the game has stopped
	 * @param blocked the violations without a file that could be deleted at all, for example
	 *     an agent that was started from a library of the system
	 */
	public record Removal(List<Path> removed, List<Path> pending, List<Violation> blocked) {
		public boolean isEmpty() {
			return removed.isEmpty() && pending.isEmpty() && blocked.isEmpty();
		}
	}

	private ArtefactChecker() {
	}

	/** Checks all installed artefacts against the allow list. */
	public static Result check(ScConfig.Data config) {
		List<Violation> violations = new ArrayList<>();
		List<String> allowed = new ArrayList<>();

		// An empty allow list means "nothing is configured yet". Nothing is removed in that
		// case, otherwise a temporarily unreachable repository would delete every mod.
		//
		// For the mods this rule stays in force: an empty list would otherwise take every
		// mod of the player away, including the mods of the mod pack itself. The player
		// would not be able to play at all - and the check would not have found a cheat,
		// it would have broken the game.
		if (ArtefactRules.checksMods(config)) {
			checkMods(config, violations, allowed);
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
				checkArtefacts(config, config.allowedResourcePacks(), InstalledArtefacts.resourcePacks(),
						violations, allowed);
			} else {
				SecureClientAdditions.LOGGER.warn("The allow list was not read - no resource pack is checked");
			}
		}

		if (config.shaderCheckEnabled()) {
			if (ArtefactRules.checksShaders(config)) {
				checkArtefacts(config, config.allowedShaders(), InstalledArtefacts.shaders(), violations, allowed);
			} else {
				SecureClientAdditions.LOGGER.warn("The allow list was not read - no shader is checked");
			}
		}

		// Injections are always checked. An empty agent list means that no injection is allowed
		// at all, otherwise an injected agent would slip through the check. That is also the
		// case when the mod pack cannot be reached: the agent is the one threat that is
		// found from the outside, so it is assumed to be there when nothing is known.
		if (config.injectionCheckEnabled()) {
			checkArtefacts(config, config.allowedAgents(), InstalledArtefacts.injections(), violations, allowed);
		}

		return new Result(List.copyOf(violations), List.copyOf(allowed));
	}

	private static void checkMods(ScConfig.Data config, List<Violation> violations, List<String> allowed) {
		for (InstalledArtefacts.Artefact artefact : InstalledArtefacts.mods()) {
			if (isThisMod(artefact)) {
				// The mod itself is never a violation. It updates itself from the mod pack,
				// and until that update has happened the installed file is the old one - a
				// hash or version check would make the mod delete itself.
				allowed.add(artefact.name());
				continue;
			}

			ScConfig.AllowedEntry entry = findEntry(config.allowedMods(), artefact);

			ArtefactRules.Verdict verdict = ArtefactRules.check(config.blockedKeywords(), entry,
					artefact.id(), artefact.name(), artefact.version(), artefact.sha256());

			if (verdict == ArtefactRules.Verdict.NOT_ALLOWED && isIgnored(config, artefact)) {
				// The mod belongs to the game or to the loader and must not be touched.
				allowed.add(artefact.name());
				continue;
			}

			switch (verdict) {
				case BLOCKED -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), "", artefact.sha256(),
						"Name ist auf der Blockliste", artefact.file()));
				case NOT_ALLOWED -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), "", artefact.sha256(),
						"nicht auf der Allowlist", artefact.file()));
				case HASH_MISMATCH -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), entry.sha256(), artefact.sha256(),
						"SHA-256 weicht ab", artefact.file()));
				case VERSION_MISMATCH -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), entry.version(), artefact.version(),
						"Version weicht ab", artefact.file()));
				default -> allowed.add(artefact.name());
			}
		}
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
						|| entry.matchesName(artefact.fileName())) {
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

	private static void checkArtefacts(ScConfig.Data config, List<ScConfig.AllowedEntry> allowList,
			List<InstalledArtefacts.Artefact> artefacts, List<Violation> violations, List<String> allowed) {
		for (InstalledArtefacts.Artefact artefact : artefacts) {
			ScConfig.AllowedEntry entry = findEntry(allowList, artefact);

			// Die Entscheidung steht in ArtefactRules - sie kann ohne das Spiel geprueft
			// werden. Hier wird nur festgehalten, was sie ergeben hat.
			ArtefactRules.Verdict verdict = ArtefactRules.check(config.blockedKeywords(), entry,
					artefact.id(), artefact.name(), artefact.version(), artefact.sha256());

			switch (verdict) {
				case BLOCKED -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), "", artefact.sha256(),
						"Name ist auf der Blockliste", artefact.file()));
				case NOT_ALLOWED -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), "", artefact.sha256(),
						"nicht auf der Allowlist", artefact.file()));
				case HASH_MISMATCH -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), entry.sha256(), artefact.sha256(),
						"SHA-256 weicht ab", artefact.file()));
				case VERSION_MISMATCH -> violations.add(new Violation(artefact.kind(), artefact.name(),
						artefact.id(), artefact.version(), entry.version(), artefact.version(),
						"Version weicht ab", artefact.file()));
				default -> allowed.add(artefact.name());
			}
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
	private static boolean liesInGameDirectory(java.nio.file.Path file) {
		try {
			java.nio.file.Path game = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
			return file.toAbsolutePath().normalize().startsWith(game);
		} catch (Exception e) {
			return false;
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

	/** Deletes every file that is not allowed. Returns the paths that were removed. */
	public static Removal removeViolations(List<Violation> violations, List<InstalledArtefacts.Artefact> artefacts) {
		List<Path> removed = new ArrayList<>();
		List<Path> pending = new ArrayList<>();
		List<Violation> blocked = new ArrayList<>();

		for (Violation violation : violations) {
			boolean handled = false;

			for (InstalledArtefacts.Artefact artefact : artefacts) {
				if (!belongsTo(violation, artefact)) {
					continue;
				}

				handled = true;

				if (artefact.file() == null) {
					// There is no file that could be deleted - an agent that was started from
					// a library of the system for example. Nothing can be done about it, so
					// the violation is reported as blocked.
					blocked.add(violation);
					break;
				}

				if (artefact.kind() == InstalledArtefacts.Kind.AGENT) {
					// An agent is already loaded into the running game. Deleting its file does
					// not take it out of the process, so the game has to stop in any case.
					if (!liesInGameDirectory(artefact.file())) {
						// The agent lies outside of the game - it belongs to the installation,
						// for example to the launcher. Deleting it would break the
						// installation, so the file stays and the game is stopped instead. The
						// mod pack can name the agent in its allow list, then it is allowed.
						SecureClientAdditions.LOGGER.warn("The not allowed agent {} lies outside of the game "
								+ "directory and is not deleted - the game is stopped instead", artefact.file());
						blocked.add(violation);
						break;
					}

					removeAgent(artefact, violation, removed, pending, blocked);
					break;
				}

				try {
					if (FileRemoval.remove(artefact.file()) == FileRemoval.Outcome.REMOVED) {
						removed.add(artefact.file());
						SecureClientAdditions.LOGGER.warn("Removed not allowed {}: {}", violation.kind().label(), artefact.file());
					} else {
						// On Windows the jar of a loaded mod is locked by the running game. The
						// file is deleted after the game has stopped, otherwise a hack client
						// would survive the reset and keep running in this session.
						SecureClientAdditions.LOGGER.warn("The not allowed {} is locked and is removed "
								+ "after the game has stopped: {}", violation.kind().label(), artefact.file());
						pending.add(artefact.file());
					}
				} catch (Exception e) {
					SecureClientAdditions.LOGGER.error("Could not remove {}", artefact.file(), e);
				}

				break;
			}

			if (!handled) {
				blocked.add(violation);
			}
		}

		return new Removal(List.copyOf(removed), List.copyOf(pending), List.copyOf(blocked));
	}

	/**
	 * Whether the artefact is the one the violation is about.
	 *
	 * <p>The name alone is not enough: two mods can have the same name and belong to
	 * different files. The wrong file would be deleted then - for example the file of a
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

	/**
	 * Removes the file of an agent that lies in the game directory.
	 *
	 * <p>The agent itself is already part of the running game and cannot be removed from the
	 * process. The file is deleted so that the next start of the game is clean, and the game
	 * is stopped in any case - the command line of the game still names the agent.</p>
	 */
	private static void removeAgent(InstalledArtefacts.Artefact artefact, Violation violation,
			List<Path> removed, List<Path> pending, List<Violation> blocked) {
		try {
			if (FileRemoval.remove(artefact.file()) == FileRemoval.Outcome.REMOVED) {
				removed.add(artefact.file());
				SecureClientAdditions.LOGGER.warn("Removed not allowed {}: {}", violation.kind().label(),
						artefact.file());
			} else {
				SecureClientAdditions.LOGGER.warn("The not allowed {} is locked and is removed "
						+ "after the game has stopped: {}", violation.kind().label(), artefact.file());
				pending.add(artefact.file());
			}
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.error("Could not remove {}", artefact.file(), e);
		}

		blocked.add(violation);
	}
}
