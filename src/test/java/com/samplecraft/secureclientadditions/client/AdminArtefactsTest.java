package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

/**
 * Tests that the admin menu does not have to wait for the files of the player.
 *
 * <p>The menu opens right away and the files are read in the background. That is what
 * keeps the game from freezing when the administrator opens the menu.</p>
 */
class AdminArtefactsTest {
	@Test
	void dasMenueHoltDieDateienNichtSelbst() {
		// Solange nichts gelesen wurde, gibt es keine Daten - das Menue zeigt
		// dann eine leere Seite und wartet auf das Ergebnis.
		AdminArtefacts.invalidate();

		assertFalse(AdminArtefacts.isReady(), "ohne Lesen gibt es keine Daten");
		assertNotNull(AdminArtefacts.current(), "das Menue braucht trotzdem eine Seite");
	}

	@Test
	void dieDateienWerdenImHintergrundGelesen() throws Exception {
		AdminArtefacts.invalidate();

		// Das Lesen darf nicht blockieren: die Aufgabe kommt sofort zurueck, auch
		// wenn sie noch nicht fertig ist.
		long start = System.nanoTime();
		var future = AdminArtefacts.get();
		long waited = (System.nanoTime() - start) / 1_000_000;

		assertTrue(waited < 500, "das Menue darf nicht warten (hat " + waited + " ms gewartet)");

		// Und das Ergebnis kommt irgendwann - auch wenn es leer ist.
		future.get(60, TimeUnit.SECONDS);

		// Wer auf die Aufgabe wartet, findet die Daten danach immer vor: der Cache
		// wird gefuellt, bevor die Aufgabe sich als fertig meldet.
		assertTrue(AdminArtefacts.isReady(), "nach dem Lesen sind die Daten da");
	}

	/**
	 * A reading that was started before the data was thrown away does not put its
	 * result into the cache.
	 *
	 * <p>The files of the player changed in the meantime - the result belongs to the
	 * old files and must not be shown as if it were the new state.</p>
	 */
	@Test
	void eineAlteLesearbeitLegtIhrErgebnisNichtMehrAb() throws Exception {
		AdminArtefacts.invalidate();

		var future = AdminArtefacts.get();

		// Die Verwerfung kommt, waehrend die Aufgabe noch laeuft.
		AdminArtefacts.invalidate();

		future.get(60, TimeUnit.SECONDS);

		assertFalse(AdminArtefacts.isReady(),
				"das Ergebnis einer alten Aufgabe gehoert nicht mehr in den Cache");
	}

	@Test
	void dasLesenLaeuftNichtDoppelt() throws Exception {
		AdminArtefacts.invalidate();

		int before = AdminArtefacts.reads();

		var first = AdminArtefacts.get();
		var second = AdminArtefacts.get();

		first.get(60, TimeUnit.SECONDS);

		assertEquals(before + 1, AdminArtefacts.reads(), "es darf nur einmal gelesen werden");
		assertEquals(first.get(), second.get(), "beide Aufgaben liefern dieselben Daten");
	}
}
