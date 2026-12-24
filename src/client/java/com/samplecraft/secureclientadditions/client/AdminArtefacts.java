package com.samplecraft.secureclientadditions.client;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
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

	/**
	 * The number of times the data was thrown away.
	 *
	 * <p>A reading that was started before an invalidation must not put its result
	 * into the cache - the files of the player changed in the meantime.</p>
	 */
	private static final AtomicLong GENERATION = new AtomicLong();

	/** Keeps the cache and the number of invalidations in step with each other. */
	private static final Object LOCK = new Object();

	/** The work that is running already, so that it is not started twice. */
	private static final AtomicReference<Running> RUNNING = new AtomicReference<>();

	/** How often the artefacts were read. Only the tests are interested in it. */
	private static final AtomicInteger READS = new AtomicInteger();

	/**
	 * A reading that is running right now.
	 *
	 * @param future the task that the callers wait for
	 * @param generation the number of invalidations it was started with
	 */
	private record Running(CompletableFuture<ScAdminData> future, long generation) {
	}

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
			Running running = RUNNING.get();
			long generation = GENERATION.get();

			// Eine laufende Aufgabe gilt nur, wenn sie zur aktuellen Runde gehoert.
			// Nach einer Verwerfung sind die Dateien neu - ihr Ergebnis waere alt.
			if (running != null && running.generation() == generation
					&& !running.future().isDone()) {
				return running.future();
			}

			CompletableFuture<ScAdminData> fresh = new CompletableFuture<>();
			Running task = new Running(fresh, generation);

			if (!RUNNING.compareAndSet(running, task)) {
				// Ein anderer thread war schneller - seine Aufgabe gilt.
				continue;
			}

			WORKER.execute(() -> run(task));

			return fresh;
		}
	}

	/**
	 * Reads the artefacts in the background and hands the result over.
	 *
	 * <p>The order here matters: the cache is filled first, then the place for the
	 * running task is freed, and only then the task reports that it is done. A thread
	 * that waits for the task therefore finds the data in the cache and never starts
	 * a second reading.</p>
	 *
	 * @param task the reading that was started
	 */
	private static void run(Running task) {
		try {
			READS.incrementAndGet();

			ScAdminData data = ScAdminData.collect();

			synchronized (LOCK) {
				if (GENERATION.get() == task.generation()) {
					CACHE.set(data);
				}
			}

			RUNNING.compareAndSet(task, null);

			task.future().complete(data);
		} catch (Throwable t) {
			RUNNING.compareAndSet(task, null);

			task.future().completeExceptionally(t);

			SecureClientAdditions.LOGGER.warn("The installed artefacts could not be read: {}",
					t.toString());
		}
	}

	/**
	 * Forgets the data that was read.
	 *
	 * <p>This is needed when the files of the player changed and the screen should show
	 * the new state.</p>
	 */
	public static void invalidate() {
		synchronized (LOCK) {
			// Die Nummer steigt, damit eine laufende Aufgabe ihr Ergebnis nicht
			// mehr in den Cache legt - sie hat die alten Dateien gelesen.
			GENERATION.incrementAndGet();
			CACHE.set(null);
		}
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

	/**
	 * How often the artefacts were read.
	 *
	 * <p>This is here for the tests: they show that a second request does not start
	 * a second reading.</p>
	 *
	 * @return the number of readings
	 */
	static int reads() {
		return READS.get();
	}
}
