package com.samplecraft.secureclientadditions.client;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

/**
 * Reads the installed artefacts in the background.
 *
 * <p>Opening the admin menu must not freeze the game. Reading the artefacts means
 * hashing dozens of files, and that takes seconds - far too long for the thread that
 * draws the screen. The work therefore happens in the background, and the screen shows
 * what is known until the result is there.</p>
 *
 * <p>The result is kept, so that the artefacts are read only once per game and not
 * once per click on a tab.</p>
 */
public final class AdminArtefacts {
	private AdminArtefacts() {
	}

	/** The thread that reads the artefacts. */
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "secure-client-admin-artefacts");
		thread.setDaemon(true);
		return thread;
	});

	/** The data that was read already. */
	private static final AtomicReference<ScAdminData> CACHE = new AtomicReference<>();

	/** The work that is running already, so that it is not started twice. */
	private static final AtomicReference<CompletableFuture<ScAdminData>> RUNNING =
			new AtomicReference<>();

	/**
	 * The data of the admin screen.
	 *
	 * <p>If the artefacts were read already, the answer comes right away. Otherwise the
	 * reading starts in the background and the answer comes as soon as it is there.</p>
	 *
	 * @return the data, or an empty one while the work is running
	 */
	public static CompletableFuture<ScAdminData> get() {
		ScAdminData cached = CACHE.get();

		if (cached != null) {
			return CompletableFuture.completedFuture(cached);
		}

		// Nur eine Arbeit zur Zeit: zwei threads, die gleichzeitig anfragen,
		// bekommen dieselbe Aufgabe und lesen die Dateien nicht zweimal.
		while (true) {
			CompletableFuture<ScAdminData> running = RUNNING.get();

			if (running != null) {
				return running;
			}

			CompletableFuture<ScAdminData> fresh = CompletableFuture
					.supplyAsync(AdminArtefacts::read, WORKER);

			if (!RUNNING.compareAndSet(null, fresh)) {
				// Ein anderer thread war schneller - seine Aufgabe gilt.
				continue;
			}

			fresh.whenComplete((data, error) -> {
				if (error == null && data != null) {
					CACHE.set(data);
				} else if (error != null) {
					SecureClientAdditions.LOGGER.warn(
							"The installed artefacts could not be read: {}", error.toString());
				}

				RUNNING.compareAndSet(fresh, null);
			});

			return fresh;
		}
	}

	/** Reads the artefacts. This runs in the background. */
	private static ScAdminData read() {
		return ScAdminData.collect();
	}

	/**
	 * Forgets the data that was read.
	 *
	 * <p>This is needed when the files of the player changed and the screen should show
	 * the new state.</p>
	 */
	public static void invalidate() {
		CACHE.set(null);
	}

	/**
	 * Reads the artefacts again, in the background.
	 *
	 * <p>The report to the server uses the result, so that the files do not have to be
	 * hashed again on the thread that draws the screen.</p>
	 */
	public static void refresh() {
		invalidate();
		get();
	}

	/**
	 * Whether the data was read already.
	 *
	 * @return whether the artefacts are known
	 */
	public static boolean isReady() {
		return CACHE.get() != null;
	}

	/**
	 * The artefacts that are known right now, without waiting.
	 *
	 * @return the data, or an empty one while the work is running
	 */
	public static ScAdminData current() {
		ScAdminData cached = CACHE.get();

		return cached == null ? ScAdminData.empty() : cached;
	}

	/**
	 * The lists of the artefacts that are known right now.
	 *
	 * @return the artefacts
	 */
	public static List<InstalledArtefacts.Artefact> knownMods() {
		return current().mods();
	}
}
