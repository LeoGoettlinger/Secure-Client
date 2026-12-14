package com.samplecraft.secureclientadditions.config;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * Keeps the paths that come from the mod pack inside the folders they belong to.
 *
 * <p>The mod pack is written by the administrator of the server and is read on every client.
 * A path in the mod pack must therefore never be able to point outside of the folder it
 * belongs to - otherwise a broken or a manipulated mod pack could read and write files
 * anywhere on the computer of the player.</p>
 *
 * <p>Every rule here is pure, so that it can be checked without a running game.</p>
 */
public final class ConfigPaths {
	private ConfigPaths() {
	}

	/**
	 * A plain file name, for example {@code sodium-0.6.0.jar}.
	 *
	 * <p>A name that carries a path in it is not a file name. The same is true for a name
	 * that the operating system does not allow - a file with such a name cannot be written
	 * anyway, and a path that is built from it would be strange.</p>
	 *
	 * @param name the name of the file
	 * @return the name, or an empty string when it is no plain file name
	 */
	public static String plainFileName(String name) {
		if (name == null) {
			return "";
		}

		String trimmed = name.trim();

		if (trimmed.isEmpty()) {
			return "";
		}

		// A name with a path in it is no file name.
		if (trimmed.indexOf('/') >= 0 || trimmed.indexOf('\\') >= 0) {
			return "";
		}

		// "." is the folder itself and ".." is its parent.
		if (trimmed.equals(".") || trimmed.equals("..")) {
			return "";
		}

		// A name with a control character in it is not a file name.
		for (int i = 0; i < trimmed.length(); i++) {
			if (Character.isISOControl(trimmed.charAt(i))) {
				return "";
			}
		}

		// These signs are not allowed in a file name by Windows and by Linux.
		if (trimmed.indexOf(':') >= 0 || trimmed.indexOf('*') >= 0 || trimmed.indexOf('?') >= 0
				|| trimmed.indexOf('"') >= 0 || trimmed.indexOf('<') >= 0 || trimmed.indexOf('>') >= 0
				|| trimmed.indexOf('|') >= 0) {
			return "";
		}

		return trimmed;
	}

	/**
	 * Whether a name is a plain file name.
	 *
	 * @param name the name of the file
	 * @return whether the name may be used as a file name
	 */
	public static boolean isPlainFileName(String name) {
		return !plainFileName(name).isEmpty();
	}

	/**
	 * Resolves a relative path of the mod pack inside a folder.
	 *
	 * <p>The path may point into a subfolder, but it must stay inside the folder. A path
	 * with a {@code ..} in it leaves the folder and is therefore not allowed.</p>
	 *
	 * <p>A path that starts with a slash is read as a path of the repository and not as a
	 * path of the file system - it points into the folder as well. A path with a drive
	 * letter like {@code C:/x} is not allowed at all.</p>
	 *
	 * @param directory the folder the path must lie in
	 * @param relative the path of the mod pack
	 * @return the path, or {@code null} when it would leave the folder
	 */
	public static Path inside(Path directory, String relative) {
		if (directory == null || relative == null) {
			return null;
		}

		String cleaned = relative.trim().replace('\\', '/');

		// A path of the repository is always relative to its root.
		while (cleaned.startsWith("/")) {
			cleaned = cleaned.substring(1);
		}

		if (cleaned.isEmpty()) {
			return null;
		}

		// A path with a drive letter points outside of the folder. On Linux such a path is
		// only a strange name, but the rule must be the same on every system.
		if (cleaned.length() >= 2 && cleaned.charAt(1) == ':'
				&& Character.isLetter(cleaned.charAt(0))) {
			return null;
		}

		Path path;

		try {
			path = Path.of(cleaned);
		} catch (InvalidPathException e) {
			return null;
		}

		if (path.isAbsolute()) {
			return null;
		}

		Path base = directory.toAbsolutePath().normalize();
		Path result = base.resolve(path).normalize();

		if (result.equals(base) || !result.startsWith(base)) {
			return null;
		}

		return result;
	}
}
