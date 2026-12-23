package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.client.AdminLayout;

/**
 * Tests the layout of the menu of the administrator.
 *
 * <p>The menu draws itself. That means that the size of the text has to be worked out
 * by hand - and a text that is too wide does not stop at the edge of the field: it runs
 * over the frame of the menu and over the neighbouring column. These tests use the
 * width of the font of the game and the window sizes that really occur.</p>
 */
class AdminLayoutTest {
	/**
	 * The width of the font of the game.
	 *
	 * <p>Every character of the default font is six pixels wide, the characters of the
	 * old font are five. That is the measure the game uses, and it is enough to tell
	 * whether a line fits.</p>
	 */
	private static final AdminLayout.Measurer FONT = text -> text.length() * 6;

	/** The width of the font of the game in the old format. */
	private static final AdminLayout.Measurer ALT_FONT = text -> text.length() * 5;

	/** The window sizes that really occur: the smallest one and the usual ones. */
	private static final int[] BREITEN = { 320, 427, 640, 854, 1920 };

	/**
	 * A text that is longer than the field is broken up.
	 *
	 * <p>The word in the middle is longer than the whole field - it cannot be broken at
	 * a space, because there is none. It must still not run over the edge.</p>
	 */
	@Test
	void aWordThatIsLongerThanTheFieldIsBrokenUp() {
		String text = "kurz einsehrlangerDateinameDerNichtPasst und noch mehr Text";

		for (int width : new int[] { 40, 80, 120, 200 }) {
			List<String> lines = AdminLayout.wrap(text, width, FONT);

			for (String line : lines) {
				assertTrue(FONT.width(line) <= width,
						"die Zeile '" + line + "' ist breiter als " + width);
			}

			assertTrue(lines.size() > 1, "der Text wurde umgebrochen");
		}
	}

	/** No line of any text is wider than the field. */
	@Test
	void noLineIsWiderThanTheField() {
		List<String> texte = List.of(
				"Diese Mod gehoert dem Spieler (liegt im Spielverzeichnis), steht aber nicht "
						+ "in der Allowlist. Der Client wuerde sie sperren und der Server "
						+ "wuerde den Spieler hinauswerfen.",
				"nrc-client-26.4.6297484-working+fabric.26.3.jar",
				"Die Allowlist erlaubt diese Mod, aber nicht diese Datei. Erlaubt ist "
						+ "'sodium-WpLMZKBh.jar'. Eine Datei, die sich nur so nennt, ist eine "
						+ "andere Datei - der Client wuerde sie behandeln wie eine Mod des "
						+ "Spielers.",
				"Schliessen",
				"Pruefen, ohne etwas zu aendern");

		for (int width : BREITEN) {
			for (String text : texte) {
				for (String line : AdminLayout.wrap(text, width, FONT)) {
					assertTrue(FONT.width(line) <= width,
							"die Zeile '" + line + "' ist breiter als " + width);
				}
			}
		}
	}

	/** The text that is cut off ends with the three dots. */
	@Test
	void aTextThatIsCutOffShowsThatItWasCutOff() {
		String text = "ein sehr langer Text, der in das Feld des Menues passt";

		String gekuerzt = AdminLayout.trim(text, 60, FONT);

		assertTrue(FONT.width(gekuerzt) <= 60, "der gekuerzte Text passt in das Feld");
		assertTrue(gekuerzt.endsWith("..."), "die drei Punkte zeigen den Schnitt");
		assertTrue(text.startsWith(gekuerzt.substring(0, gekuerzt.length() - 3)),
				"der Anfang bleibt erhalten");

		// Ein Text, der passt, wird nicht angefasst.
		assertEquals("kurz", AdminLayout.trim("kurz", 200, FONT));
		assertEquals("", AdminLayout.trim("kurz", 0, FONT));
	}

	/**
	 * The name of the pages fits into the page - also in the smallest window.
	 *
	 * <p>With 320 pixels the row of the pages is 49 pixels wide, and the name
	 * "Übersicht" is 60 pixels. Without a cut the name would run into the page next to
	 * it.</p>
	 */
	@Test
	void theNameOfThePagesFitsIntoThePage() {
		String[] seiten = { "Übersicht", "Daten", "Modpack", "Links", "Aktionen", "Tests" };

		for (int breite : BREITEN) {
			int links = 8;
			int rechts = breite - 8;
			int tab = AdminLayout.tabWidth(links, rechts, seiten.length, 2);

			for (String seite : seiten) {
				String name = AdminLayout.trim(seite, tab - 4, FONT);

				assertTrue(FONT.width(name) <= tab - 4,
						"der Name '" + name + "' passt in die Seite bei " + breite);
			}
		}
	}

	/** The pages fill the whole width of the menu. */
	@Test
	void thePagesFillTheWholeWidth() {
		for (int breite : BREITEN) {
			int links = 8;
			int rechts = breite - 8;
			int tab = AdminLayout.tabWidth(links, rechts, 6, 2);

			int gesamt = 6 * tab + 5 * 2;

			assertTrue(gesamt <= rechts - links + 2,
					"die Seite passt in das Menue bei " + breite);
			assertTrue(tab >= 24, "die Seite ist nicht zu schmal, um sie zu treffen");
		}
	}

	/**
	 * A line is drawn only when it lies completely inside the field.
	 *
	 * <p>A line that begins at the lower edge of the field would run over the border
	 * and over the button below it.</p>
	 */
	@Test
	void aLineIsDrawnOnlyWhenItIsCompletelyInside() {
		int oben = 60;
		int unten = 200;

		assertTrue(AdminLayout.isVisible(60, 12, oben, unten), "die erste Zeile ist sichtbar");
		assertTrue(AdminLayout.isVisible(188, 12, oben, unten), "die letzte Zeile passt noch");
		assertFalse(AdminLayout.isVisible(200, 12, oben, unten),
				"eine Zeile am unteren Rand ragt hinaus");
		assertFalse(AdminLayout.isVisible(48, 12, oben, unten),
				"eine Zeile ueber dem oberen Rand wird nicht gezeichnet");
		assertFalse(AdminLayout.isVisible(50, 12, oben, unten),
				"eine Zeile, die den oberen Rand ueberragt, wird nicht gezeichnet");
	}

	/** The thumb of the scroll bar stays inside the bar. */
	@Test
	void theThumbOfTheScrollBarStaysInsideTheBar() {
		int leiste = 140;

		for (int inhalt : new int[] { 1, 50, 140, 500, 5000 }) {
			int thumb = AdminLayout.thumbHeight(leiste, inhalt);

			assertTrue(thumb >= 1, "der Griff ist nicht verschwunden");
			assertTrue(thumb <= leiste, "der Griff passt in die Leiste");
		}
	}

	/**
	 * The old font is narrower - a text that fits in the new one fits in the old one.
	 *
	 * <p>The game uses the old font for the texts that are in the language of the
	 * player. A line that is broken for the new font must not be broken again for the
	 * old one - that would leave a hole in the text.</p>
	 */
	@Test
	void theOldFontIsNarrower() {
		String text = "Diese Mod gehoert dem Spieler und steht nicht in der Allowlist";

		for (String line : AdminLayout.wrap(text, 200, FONT)) {
			assertTrue(ALT_FONT.width(line) <= 200,
					"die Zeile '" + line + "' passt auch in den alten Font");
		}
	}

	/**
	 * The scroll moves in whole lines.
	 *
	 * <p>A line that is only half visible would run over the row of the pages, and the
	 * text would jump while the wheel is turned.</p>
	 */
	@Test
	void theScrollMovesInWholeLines() {
		assertEquals(0, AdminLayout.alignedToLine(11, 12));
		assertEquals(12, AdminLayout.alignedToLine(12, 12));
		assertEquals(12, AdminLayout.alignedToLine(23, 12));
		assertEquals(24, AdminLayout.alignedToLine(24, 12));
		assertEquals(7, AdminLayout.alignedToLine(7, 0), "ohne Zeilenhoehe bleibt der Wert");
	}

	/**
	 * The place of a button is the same in the drawing and when the mouse is tested.
	 *
	 * <p>The distance between two buttons belongs to the button above it. If the
	 * drawing counted it and the test of the mouse did not, every button after the
	 * first one would be drawn a little higher than where it can be clicked.</p>
	 */
	@Test
	void theButtonIsDrawnWhereItCanBeClicked() {
		int hoehe = AdminLayout.rowHeight(true, 0);

		assertEquals(AdminLayout.BUTTON_HEIGHT + AdminLayout.BUTTON_GAP, hoehe,
				"der Abstand zwischen den Schaltflaechen gehoert zur Schaltflaeche");

		// Zwei Schaltflaechen, die aufeinander folgen: die zweite beginnt genau
		// um den Abstand unter dem Ende der ersten.
		int erste = 100;
		int zweite = erste + hoehe;

		assertEquals(AdminLayout.BUTTON_GAP, zweite - (erste + AdminLayout.BUTTON_HEIGHT),
				"zwischen den Schaltflaechen liegt genau der Abstand");

		// Und die Zeile des Textes nimmt so viel Platz, wie sie braucht.
		assertEquals(AdminLayout.LINE_HEIGHT, AdminLayout.rowHeight(false, 1));
		assertEquals(3 * AdminLayout.LINE_HEIGHT, AdminLayout.rowHeight(false, 3));
		assertEquals(0, AdminLayout.rowHeight(false, 0));
	}

	/**
	 * The scroll never goes beyond the text.
	 *
	 * <p>A scroll that is greater than the text would show an empty field. A scroll
	 * that is negative would show the text above the field.</p>
	 */
	@Test
	void theScrollNeverGoesBeyondTheText() {
		assertEquals(0, AdminLayout.maxScroll(100, 200), "der Text passt in das Feld");
		assertEquals(0, AdminLayout.maxScroll(200, 200), "der Text passt genau in das Feld");
		assertEquals(50, AdminLayout.maxScroll(250, 200), "der Text ist zu lang");
		assertEquals(0, AdminLayout.maxScroll(0, 200), "es gibt keinen Text");
	}

	/**
	 * The thumb of the scroll bar shows which part of the text is seen.
	 *
	 * <p>At the top it sits at the top, at the bottom it sits at the bottom, and in
	 * between it follows the scroll.</p>
	 */
	@Test
	void theThumbShowsWhichPartOfTheTextIsSeen() {
		int leiste = 200;
		int inhalt = 300;
		int max = AdminLayout.maxScroll(inhalt, leiste);
		int thumb = AdminLayout.thumbHeight(leiste, max);

		assertEquals(0, AdminLayout.thumbTop(leiste, thumb, 0, max),
				"ganz oben steht der Griff ganz oben");
		assertEquals(leiste - thumb, AdminLayout.thumbTop(leiste, thumb, max, max),
				"ganz unten steht der Griff ganz unten");
		assertEquals((leiste - thumb) / 2, AdminLayout.thumbTop(leiste, thumb, max / 2, max),
				"in der Mitte steht der Griff in der Mitte");

		for (int scroll = 0; scroll <= max; scroll++) {
			int top = AdminLayout.thumbTop(leiste, thumb, scroll, max);

			assertTrue(top >= 0, "der Griff liegt nicht ueber der Leiste");
			assertTrue(top + thumb <= leiste, "der Griff liegt nicht neben der Leiste");
		}

		assertEquals(0, AdminLayout.thumbTop(leiste, thumb, 50, 0),
				"ohne Scroll gibt es keinen Griff");
	}
}
