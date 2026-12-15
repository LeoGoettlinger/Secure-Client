package com.samplecraft.secureclientadditions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Helper that blocks files after the game has stopped and starts the game again afterwards.
 *
 * <p>On Windows the jar of a loaded mod cannot be renamed while the game is running: the java
 * virtual machine keeps the jar open and Windows does not allow a file to be changed while it
 * is open. A hack client would therefore survive the reset and keep running in the same
 * session. This helper waits until the game has stopped, renames the files and only then
 * starts the new instance - so the game starts without the file and the hack client never
 * gets a second session.</p>
 *
 * <p>The files are renamed and not deleted: a file of the player stays on the disk, it is
 * only renamed to {@code <name>.disabled} and is therefore not loaded the next time the game
 * starts.</p>
 *
 * <p>The helper is started as its own process:
 * {@code java -cp <mod jar> com.samplecraft.secureclientadditions.CleanupHelper --pid <pid>
 * --cwd <game dir> --block <file>... [--no-restart] -- <command of the new instance>}</p>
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

	/** How often the renaming of a file is attempted. */
	private static final int BLOCK_ATTEMPTS = 20;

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
					case "--block" -> files.add(Path.of(args[++i]));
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
			if (!block(file)) {
				complete = false;
				System.err.println("Cleanup helper: the file could not be blocked: " + file);
			}
		}

		if (!complete) {
			// The new instance is not started, otherwise the game would start again with the
			// file that is still there and the player would end up in an endless loop.
			System.err.println("Cleanup helper: the game is not started again. Please move the "
					+ "file(s) above out of the way and start the game once more.");
			return;
		}

		if (!restart) {
			System.out.println("Cleanup helper: the files were blocked. Please start the game "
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
			System.out.println("Cleanup helper: the files were blocked and a new instance was started");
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

	/** Blocks a file and repeats the attempt if the file is still locked. */
	static boolean block(Path file) {
		return block(file, BLOCK_ATTEMPTS, RETRY_DELAY_MILLIS);
	}

	/**
	 * Blocks a file and repeats the attempt if the file is still locked.
	 *
	 * <p>The file is renamed and not deleted: it stays on the disk and is only renamed to
	 * {@code <name>.disabled}. The loader does not take such a file the next time the game
	 * starts.</p>
	 *
	 * @param file the file that is blocked
	 * @param attempts how often the renaming is attempted
	 * @param delay how long the helper waits between two attempts
	 * @return whether the file was renamed
	 */
	static boolean block(Path file, int attempts, long delay) {
		for (int attempt = 0; attempt < attempts; attempt++) {
			try {
				if (!Files.exists(file)) {
					// The file is already gone - there is nothing to do.
					return true;
				}


				Path target = FileBlocking.freeTargetOf(file);

				Files.move(file, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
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
