package com.samplecraft.secureclientadditions.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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
	/** A single violation of the allow list. */
	public record Violation(InstalledArtefacts.Kind kind, String name, String id, String version,
			String expectedHash, String actualHash, String reason) {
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
		if (config.modCheckEnabled() && !config.allowedMods().isEmpty()) {
			checkMods(config, violations, allowed);
		} else if (config.modCheckEnabled()) {
			SecureClientAdditions.LOGGER.warn("The mod allow list is empty - no mod is checked");
		}

		if (config.resourcePackCheckEnabled() && !config.allowedResourcePacks().isEmpty()) {
			checkArtefacts(config, config.allowedResourcePacks(), InstalledArtefacts.resourcePacks(), violations, allowed);
		}

		if (config.shaderCheckEnabled() && !config.allowedShaders().isEmpty()) {
			checkArtefacts(config, config.allowedShaders(), InstalledArtefacts.shaders(), violations, allowed);
		}

		// Injections are always checked. An empty agent list means that no injection is allowed
		// at all, otherwise an injected agent would slip through the check.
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

			if (isBlocked(config, artefact)) {
				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), "", artefact.sha256(), "Name ist auf der Blockliste"));
				continue;
			}

			ScConfig.AllowedEntry entry = findEntry(config.allowedMods(), artefact);

			if (entry == null) {
				// The mod is not on the allow list at all.
				if (isIgnored(config, artefact)) {
					allowed.add(artefact.name());
					continue;
				}

				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), "", artefact.sha256(), "nicht auf der Allowlist"));
				continue;
			}

			if (!entry.matchesHash(artefact.sha256())) {
				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), entry.sha256(), artefact.sha256(), "SHA-256 weicht ab"));
				continue;
			}

			if (!entry.matchesVersion(artefact.version())) {
				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), entry.version(), artefact.version(), "Version weicht ab"));
				continue;
			}

			allowed.add(artefact.name());
		}
	}

	/** Whether the artefact is this mod itself. */
	private static boolean isThisMod(InstalledArtefacts.Artefact artefact) {
		return SelfUpdate.namesThisMod(artefact.id(), artefact.name());
	}

	private static void checkArtefacts(ScConfig.Data config, List<ScConfig.AllowedEntry> allowList,
			List<InstalledArtefacts.Artefact> artefacts, List<Violation> violations, List<String> allowed) {
		for (InstalledArtefacts.Artefact artefact : artefacts) {
			if (isBlocked(config, artefact)) {
				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), "", artefact.sha256(), "Name ist auf der Blockliste"));
				continue;
			}

			ScConfig.AllowedEntry entry = findEntry(allowList, artefact);

			if (entry == null) {
				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), "", artefact.sha256(), "nicht auf der Allowlist"));
				continue;
			}

			if (!entry.matchesHash(artefact.sha256())) {
				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), entry.sha256(), artefact.sha256(), "SHA-256 weicht ab"));
				continue;
			}

			if (!entry.matchesVersion(artefact.version())) {
				violations.add(new Violation(artefact.kind(), artefact.name(), artefact.id(),
						artefact.version(), entry.version(), artefact.version(), "Version weicht ab"));
				continue;
			}

			allowed.add(artefact.name());
		}
	}

	/** Finds the allow list entry that belongs to an artefact. */
	public static ScConfig.AllowedEntry findEntry(List<ScConfig.AllowedEntry> allowList,
			InstalledArtefacts.Artefact artefact) {
		for (ScConfig.AllowedEntry entry : allowList) {
			if (entry.matchesName(artefact.name()) || entry.matchesName(artefact.id())) {
				return entry;
			}

			// A file name may carry an extension and a version suffix, for example
			// "sodium-0.6.0.jar".
			if (entry.matchesName(stripFileName(artefact.name()))
					|| entry.matchesName(stripVersion(stripFileName(artefact.name())))) {
				return entry;
			}

			// The name of the file the artefact was loaded from is used as well, because the
			// display name of a mod does not always match its file name.
			String fileName = artefact.fileName();

			if (!fileName.isEmpty() && (entry.matchesName(fileName)
					|| entry.matchesName(stripFileName(fileName))
					|| entry.matchesName(stripVersion(stripFileName(fileName))))) {
				return entry;
			}
		}

		return null;
	}

	/**
	 * Whether the artefact is on the block list of the mod pack. Blocked artefacts are always a
	 * violation, even when they are on the allow list.
	 */
	private static boolean isBlocked(ScConfig.Data config, InstalledArtefacts.Artefact artefact) {
		String id = artefact.id() == null ? "" : artefact.id().toLowerCase(java.util.Locale.ROOT);
		String name = artefact.name() == null ? "" : artefact.name().toLowerCase(java.util.Locale.ROOT);
		String normalizedId = ScConfig.normalize(id);
		String normalizedName = ScConfig.normalize(name);

		for (String keyword : config.blockedKeywords()) {
			if (keyword == null || keyword.isBlank()) {
				continue;
			}

			String needle = keyword.toLowerCase(java.util.Locale.ROOT);

			if (needle.isEmpty()) {
				continue;
			}

			if (id.contains(needle) || name.contains(needle)) {
				return true;
			}

			// "Kill Aura" has to block a mod that is called "KillAura" as well.
			String normalizedNeedle = ScConfig.normalize(needle);

			if (!normalizedNeedle.isEmpty()
					&& (normalizedId.contains(normalizedNeedle) || normalizedName.contains(normalizedNeedle))) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Mods that are part of the mod pack itself are always allowed. The mod pack defines which
	 * mods belong to it, everything else has to be listed explicitly.
	 */
	private static boolean isIgnored(ScConfig.Data config, InstalledArtefacts.Artefact artefact) {
		String id = artefact.id() == null ? "" : artefact.id().toLowerCase(java.util.Locale.ROOT);

		// The mod pack always contains the mod itself and Fabric API.
		if (id.equals("secureclientadditions") || id.equals("fabric-api") || id.equals("fabricloader")
				|| id.startsWith("fabric-")) {
			return true;
		}

		// The game itself, the java runtime and the libraries of the loader are mods too,
		// but they are not in the mods folder - the game jar lies in the libraries of the
		// launcher. They must never be removed, that would destroy the installation. A file
		// that lies in the mods folder is a mod of the player and is checked, even if it is
		// called "minecraft".
		if (id.equals("minecraft") || id.equals("mixinextras") || id.equals("java")) {
			return !liesInModsDirectory(artefact.file());
		}

		return false;
	}

	/** Whether a file lies in the mods folder of the game. */
	private static boolean liesInModsDirectory(java.nio.file.Path file) {
		if (file == null) {
			return false;
		}

		try {
			java.nio.file.Path mods = InstalledArtefacts.modsDirectory();
			return file.toAbsolutePath().normalize().startsWith(mods);
		} catch (Exception e) {
			return false;
		}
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
		String result = name;
		int dot = result.lastIndexOf('.');

		if (dot > 0) {
			result = result.substring(0, dot);
		}

		return result;
	}

	/**
	 * Removes a trailing version suffix from a name, for example {@code sodium-0.6.0} becomes
	 * {@code sodium}.
	 */
	public static String stripVersion(String name) {
		int dash = name.lastIndexOf('-');

		if (dash <= 0 || dash == name.length() - 1) {
			return name;
		}

		String suffix = name.substring(dash + 1);

		// A version starts with a digit and consists of digits, dots and dashes.
		if (!Character.isDigit(suffix.charAt(0))) {
			return name;
		}

		for (int i = 0; i < suffix.length(); i++) {
			char c = suffix.charAt(i);

			if (!Character.isDigit(c) && c != '.' && c != '-' && c != '+' && c != '_') {
				return name;
			}
		}

		return name.substring(0, dash);
	}

	/** Deletes every file that is not allowed. Returns the paths that were removed. */
	public static Removal removeViolations(List<Violation> violations, List<InstalledArtefacts.Artefact> artefacts) {
		List<Path> removed = new ArrayList<>();
		List<Path> pending = new ArrayList<>();
		List<Violation> blocked = new ArrayList<>();

		for (Violation violation : violations) {
			boolean handled = false;

			for (InstalledArtefacts.Artefact artefact : artefacts) {
				if (artefact.kind() != violation.kind() || !artefact.name().equals(violation.name())) {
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
