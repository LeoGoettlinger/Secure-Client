package com.samplecraft.secureclientadditions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Removes a file that is not allowed on the client.
 *
 * <p>On Windows the jar of a loaded mod is locked by the running game, so the file cannot be
 * deleted while the game runs. The file is then removed after the game has stopped - see
 * {@link CleanupHelper}. A hack client would otherwise survive the reset and keep running in
 * the same session.</p>
 */
public final class FileRemoval {
	/** The result of a removal attempt. */
	public enum Outcome {
		/** The file is gone. */
		REMOVED,

		/** The file is locked by the running game and is removed after the game has stopped. */
		PENDING
	}

	private FileRemoval() {
	}

	/**
	 * Removes a file.
	 *
	 * @param file the file that is not allowed
	 * @return whether the file is gone or whether it is removed later
	 */
	public static Outcome remove(Path file) {
		try {
			Files.deleteIfExists(file);
			return Outcome.REMOVED;
		} catch (IOException e) {
			// The file is locked - on Windows by the running game. It is removed after the
			// game has stopped, otherwise a hack client would keep running.
			return Outcome.PENDING;
		}
	}
}
