package com.samplecraft.secureclientadditions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Blocks a file that is not allowed instead of deleting it.
 *
 * <p>A file of the player is never deleted. It is renamed to {@code <name>.disabled} and is
 * therefore not loaded the next time the game starts: the loader only takes files whose name
 * ends in {@code .jar}, and the official launcher leaves everything else in the mods folder
 * alone - it uses the same convention to park a mod that the player does not want.</p>
 *
 * <p>The file stays where it is, with its content and its name. The player can see it, can
 * move it back and can ask the administrator to put it into the allow list. Nothing of the
 * player is lost.</p>
 *
 * <p>On Windows the jar of a loaded mod is locked by the running game. The rename is then made
 * after the game has stopped - see {@link CleanupHelper}.</p>
 */
public final class FileBlocking {
	/** The suffix that marks a blocked file. */
	public static final String SUFFIX = ".disabled";

	/** The result of a blocking attempt. */
	public enum Outcome {
		/** The file was renamed and is not loaded the next time the game starts. */
		BLOCKED,

		/** The file is locked by the running game and is renamed after the game has stopped. */
		PENDING,

		/** The file could not be renamed. */
		FAILED,

		/** The file is not there any more - there is nothing to block. */
		NOTHING
	}

	private FileBlocking() {
	}

	/**
	 * Blocks a file by renaming it.
	 *
	 * @param file the file that is not allowed
	 * @return what happened to the file
	 */
	public static Outcome block(Path file) {
		if (file == null) {
			return Outcome.FAILED;
		}

		if (!Files.exists(file)) {
			// There is nothing that could be loaded any more - the goal is reached.
			return Outcome.NOTHING;
		}

		Path target = freeTargetOf(file);

		try {
			Files.move(file, target, StandardCopyOption.ATOMIC_MOVE);
			return Outcome.BLOCKED;
		} catch (IOException e) {
			// The file is locked by the running game on Windows. The rename is made
			// after the game has stopped.
			return Outcome.PENDING;
		}
	}

	/**
	 * The name a blocked file gets.
	 *
	 * <p>A file that is already blocked does not overwrite the older one: the name gets a
	 * number, so that nothing of the player is lost.</p>
	 *
	 * @param file the file in question
	 * @param attempt how often the attempt was made before
	 * @return the path the file gets
	 */
	public static Path targetOf(Path file, int attempt) {
		Path parent = file.getParent();
		String name = file.getFileName().toString();

		if (attempt <= 0) {
			return parent.resolve(name + SUFFIX);
		}

		return parent.resolve(name + "." + attempt + SUFFIX);
	}

	/**
	 * Finds the name a blocked file can get without overwriting an older one.
	 *
	 * @param file the file in question
	 * @return the name that is free
	 */
	public static Path freeTargetOf(Path file) {
		Path target = targetOf(file, 0);
		int attempt = 1;

		while (Files.exists(target)) {
			target = targetOf(file, attempt);
			attempt++;
		}

		return target;
	}

	/**
	 * Whether the file is a blocked file.
	 *
	 * @param file the file in question
	 * @return whether the file was blocked by the mod
	 */
	public static boolean isBlocked(Path file) {
		return file != null && file.getFileName().toString().endsWith(SUFFIX);
	}

	/**
	 * Puts a blocked file back, so that the player can use it again.
	 *
	 * @param file the blocked file
	 * @return the file that was restored, or {@code null} if the file could not be restored
	 */
	public static Path restore(Path file) {
		if (file == null || !isBlocked(file)) {
			return null;
		}

		String name = file.getFileName().toString();
		Path target = file.resolveSibling(name.substring(0, name.length() - SUFFIX.length()));

		if (Files.exists(target)) {
			// The original file is there - the blocked one gets another name.
			target = file.resolveSibling(name + ".wiederhergestellt");
		}

		try {
			Files.move(file, target, StandardCopyOption.ATOMIC_MOVE);
			return target;
		} catch (IOException e) {
			return null;
		}
	}
}
