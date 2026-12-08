package com.samplecraft.secureclientadditions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Helper that removes files after the game has stopped and starts the game again afterwards.
 *
 * <p>On Windows the jar of a loaded mod cannot be deleted while the game is running: the java
 * virtual machine keeps the jar open and Windows does not allow a file to be deleted while it
 * is open. A hack client would therefore survive the reset and keep running in the same
 * session. This helper waits until the game has stopped, deletes the files and only then
 * starts the new instance - so the game starts without the file and the hack client never
 * gets a second session.</p>
 *
 * <p>The helper is started as its own process:
 * {@code java -cp <mod jar> com.samplecraft.secureclientadditions.CleanupHelper --pid <pid>
 * --cwd <game dir> --file <file>... [--no-restart] -- <command of the new instance>}</p>
 *
 * <p>With {@code --no-restart} the game is not started again. That is needed when the
 * command line of the game still names a file that is not allowed: the game would not start
 * with it.</p>
 */
public final class CleanupHelper {
	/** How long the helper waits for the game to stop. */
	private static final long WAIT_TIMEOUT_MILLIS = 180_000L;

	/** How long the helper waits between two attempts. */
	private static final long RETRY_DELAY_MILLIS = 500L;

	/** How often the deletion of a file is attempted. */
	private static final int DELETE_ATTEMPTS = 20;

	private CleanupHelper() {
	}

	/**
	 * Runs the helper.
	 *
	 * @param args the command line, see the class comment for the format
	 */
	public static void main(String[] args) {
		long pid = -1L;
		Path directory = null;
		List<Path> files = new ArrayList<>();
		List<String> command = new ArrayList<>();
		boolean inCommand = false;
		boolean restart = true;

		try {
			for (int i = 0; i < args.length; i++) {
				String argument = args[i];

				if (inCommand) {
					command.add(argument);
					continue;
				}

				switch (argument) {
					case "--" -> inCommand = true;
					case "--pid" -> pid = Long.parseLong(args[++i]);
					case "--cwd" -> directory = Path.of(args[++i]);
					case "--file" -> files.add(Path.of(args[++i]));
					case "--no-restart" -> restart = false;
					default -> {
						// An unknown argument is ignored, the helper is only a helper.
					}
				}
			}
		} catch (RuntimeException e) {
			System.err.println("Cleanup helper: the arguments could not be read: " + e);
			return;
		}

		if (pid < 0) {
			System.err.println("Cleanup helper: no process id given, nothing to do");
			return;
		}

		waitForExit(pid);

		boolean complete = true;

		for (Path file : files) {
			if (!delete(file)) {
				complete = false;
				System.err.println("Cleanup helper: the file could not be removed: " + file);
			}
		}

		if (!complete) {
			// The new instance is not started, otherwise the game would start again with the
			// file that is still there and the player would end up in an endless loop.
			System.err.println("Cleanup helper: the game is not started again. Please remove the "
					+ "file(s) above and start the game once more.");
			return;
		}

		if (!restart) {
			System.out.println("Cleanup helper: the files were removed. Please start the game "
					+ "once more - the command line of the game still names the file that was "
					+ "not allowed.");
			return;
		}

		if (command.isEmpty()) {
			return;
		}

		try {
			ProcessBuilder builder = new ProcessBuilder(command);

			if (directory != null) {
				builder.directory(directory.toFile());
			}

			builder.inheritIO().start();
			System.out.println("Cleanup helper: the files were removed and a new instance was started");
		} catch (IOException e) {
			System.err.println("Cleanup helper: the new instance could not be started: " + e);
		}
	}

	/** Waits until the process with the given id has stopped. */
	static void waitForExit(long pid) {
		long deadline = System.currentTimeMillis() + WAIT_TIMEOUT_MILLIS;

		while (System.currentTimeMillis() < deadline) {
			Optional<ProcessHandle> handle = ProcessHandle.of(pid);

			if (handle.isEmpty() || !handle.get().isAlive()) {
				return;
			}

			if (!sleep(RETRY_DELAY_MILLIS)) {
				return;
			}
		}

		System.err.println("Cleanup helper: the game did not stop within the waiting time");
	}

	/** Deletes a file and repeats the attempt if the file is still locked. */
	static boolean delete(Path file) {
		return delete(file, DELETE_ATTEMPTS, RETRY_DELAY_MILLIS);
	}

	/**
	 * Deletes a file and repeats the attempt if the file is still locked.
	 *
	 * @param file the file that is removed
	 * @param attempts how often the removal is attempted
	 * @param delay how long the helper waits between two attempts
	 * @return whether the file is gone
	 */
	static boolean delete(Path file, int attempts, long delay) {
		for (int attempt = 0; attempt < attempts; attempt++) {
			try {
				Files.deleteIfExists(file);
				return true;
			} catch (IOException e) {
				if (!sleep(delay)) {
					return false;
				}
			}
		}

		return false;
	}

	/** Waits and reports whether the wait was interrupted. */
	private static boolean sleep(long millis) {
		try {
			Thread.sleep(millis);
			return true;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		}
	}
}
