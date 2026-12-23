import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import com.samplecraft.secureclientadditions.client.AdminLayout;

/**
 * Zeichnet die Seiten des Admin-Menues, so wie der Client sie zeichnet.
 *
 * <p>Das Werkzeug benutzt {@link AdminLayout} - dieselbe Klasse, die der Bildschirm
 * benutzt. Was hier zu sehen ist, ist also das, was im Spiel zu sehen ist: der
 * Umbruch, das Feld, die Zeile der Seiten, der Scrollbalken und die Schaltflaeche
 * unten.</p>
 *
 * <p>Der Aufruf:</p>
 *
 * <pre>
 * java AdminScreenPreview ZIELORDNER [BREITE] [HOEHE]
 * </pre>
 */
public final class AdminScreenPreview {
	/** Die Seiten des Menues. */
	private static final String[] TABS = { "Übersicht", "Daten", "Modpack", "Links", "Aktionen", "Tests" };

	/** Der Abstand zum Rand des Fensters. */
	private static final int MARGIN = 8;

	/** Die Hoehe der Zeile mit den Seiten. */
	private static final int TAB_HEIGHT = 22;

	/** Die Hoehe einer Textzeile. */
	private static final int LINE_HEIGHT = AdminLayout.LINE_HEIGHT;

	/** Die Hoehe einer Schaltflaeche im Text. */
	private static final int BUTTON_HEIGHT = AdminLayout.BUTTON_HEIGHT;

	/** Der Abstand zwischen zwei Schaltflaechen im Text. */
	private static final int BUTTON_GAP = AdminLayout.BUTTON_GAP;

	/** Die Farbe einer gewöhnlichen Zeile. */
	private static final Color COLOR_TEXT = new Color(0xE2E2E2);

	/** Die Farbe einer Ueberschrift. */
	private static final Color COLOR_HEADING = new Color(0x7FD4FF);

	/** Die Farbe einer guten Nachricht. */
	private static final Color COLOR_OK = new Color(0x7CE07C);

	/** Die Farbe einer schlechten Nachricht. */
	private static final Color COLOR_BAD = new Color(0xFF8A80);

	/** Die Farbe einer Zeile, die nur eine Erklaerung gibt. */
	private static final Color COLOR_DIM = new Color(0x9EA0A6);

	/** Die Farbe des Namens einer Datei. */
	private static final Color COLOR_FILE = new Color(0xC9A0FF);

	/** Die Farbe der Flaeche des Menues. */
	private static final Color COLOR_PANEL = new Color(0x0C0E12);

	/** Die Farbe des Rahmens. */
	private static final Color COLOR_FRAME = new Color(0x4A4F58);

	/** Die Farbe der Flaeche einer Schaltflaeche. */
	private static final Color COLOR_BUTTON = new Color(0x2A2E35);

	/** Die Farbe der Flaeche einer Schaltflaeche unter dem Mauszeiger. */
	private static final Color COLOR_BUTTON_HOVER = new Color(0x454C57);

	/** Die Farbe der Flaeche der aktiven Seite. */
	private static final Color COLOR_TAB_ACTIVE = new Color(0x33526E);

	/** Die Farbe des Textes auf einer Schaltflaeche. */
	private static final Color COLOR_BUTTON_TEXT = new Color(0xF0F0F0);

	/** Der Abstand zwischen den Seiten. */
	private static final int TAB_GAP = 2;

	/**
	 * Die Breite eines Zeichens.
	 *
	 * <p>Der Font des Spiels ist sechs Pixel breit je Zeichen. Der Vorschau-Font ist
	 * ein Monospace-Font mit derselben Breite - so passt der Text in das Bild genau
	 * so breit, wie er im Spiel waere.</p>
	 */
	private static final int CHAR_WIDTH = 6;

	/**
	 * Die Farbe des Textes im Feld, wenn eine Maske gezeichnet wird.
	 *
	 * <p>In der Maske steht nur der Text, der zum Inhalt des Feldes gehoert - in
	 * einer Farbe, die sonst nirgends vorkommt. Damit laesst sich pruefen, ob der
	 * Text das Feld verlaesst.</p>
	 */
	private static final Color COLOR_MASK_TEXT = new Color(0xFF00FF);

	/**
	 * Die Farbe der Schaltflaechen im Feld, wenn eine Maske gezeichnet wird.
	 */
	private static final Color COLOR_MASK_BUTTON = new Color(0x00FF00);

	/** Die Breite eines Zeichens in der Vorschau. */
	private static final AdminLayout.Measurer MEASURER = text -> text.length() * CHAR_WIDTH;

	/** Eine Zeile der Seite. */
	private record Row(String text, int indent, Color color, boolean button) {
		static Row text(String text) {
			return new Row(text, 0, COLOR_TEXT, false);
		}

		static Row heading(String text) {
			return new Row(text, 0, COLOR_HEADING, false);
		}

		static Row ok(String text) {
			return new Row(text, 0, COLOR_OK, false);
		}

		static Row bad(String text) {
			return new Row(text, 0, COLOR_BAD, false);
		}

		static Row dim(String text) {
			return new Row(text, 0, COLOR_DIM, false);
		}

		static Row file(String text) {
			return new Row(text, 1, COLOR_FILE, false);
		}

		static Row button(String text) {
			return new Row(text, 0, COLOR_BUTTON_TEXT, true);
		}
	}

	private AdminScreenPreview() {
	}

	public static void main(String[] args) throws Exception {
		String ziel = args.length > 0 ? args[0] : ".";
		int breite = args.length > 1 ? Integer.parseInt(args[1]) : 854;
		int hoehe = args.length > 2 ? Integer.parseInt(args[2]) : 480;
		boolean maske = args.length > 3 && args[3].equals("maske");

		new File(ziel).mkdirs();

		List<List<Row>> alle = seiten();

		String endung = maske ? "-maske" : "";

		for (int seite = 0; seite < TABS.length; seite++) {
			List<Row> rows = alle.get(seite);

			File datei = new File(ziel, String.format("admin-%d-%s%s.png", seite,
					TABS[seite].toLowerCase(), endung));

			ImageIO.write(zeichne(rows, seite, breite, hoehe, 0, -1, -1, maske), "png", datei);

			System.out.println("geschrieben: " + datei);
		}

		// Die Seiten, die laenger sind als das Feld, lassen sich scrollen. Das
		// Bild zeigt den Zustand, in dem man nach unten scrollt: der Balken
		// sitzt unten, und oben steht der Text, der dorthin gescrollt wurde.
		for (int seite : new int[] { 0, 1, 2 }) {
			List<Row> rows = alle.get(seite);

			int max = AdminLayout.maxScroll(inhaltHoehe(rows, breite, hoehe), feldHoehe(breite, hoehe));

			if (max <= 0) {
				continue;
			}

			File datei = new File(ziel, String.format("admin-%d-%s-scroll%s.png", seite,
					TABS[seite].toLowerCase(), endung));

			ImageIO.write(zeichne(rows, seite, breite, hoehe, max, -1, -1, maske), "png", datei);

			System.out.println("geschrieben: " + datei);

			// Und der Zustand dazwischen: eine halbe Seite. Da der Text nur in
			// ganzen Zeilen scrollt, muss der Rand des Feldes trotzdem sauber
			// bleiben.
			File mitte = new File(ziel, String.format("admin-%d-%s-scroll-mitte%s.png", seite,
					TABS[seite].toLowerCase(), endung));

			ImageIO.write(zeichne(rows, seite, breite, hoehe, max / 2, -1, -1, maske), "png", mitte);

			System.out.println("geschrieben: " + mitte);
		}

		// Der Zustand, in dem die Maus ueber einer Schaltflaeche liegt.
		List<Row> aktionen = alle.get(4);
		AdminLayout.Geometry geo = AdminLayout.geometry(breite, hoehe, TABS.length, MARGIN,
				TAB_HEIGHT, 22);

		int knopfY = geo.contentTop();

		for (Row row : aktionen) {
			if (row.button()) {
				break;
			}

			knopfY += LINE_HEIGHT * AdminLayout.wrap(row.text(), geo.contentWidth(), MEASURER).size();
		}

		File ueberKnopf = new File(ziel, "admin-hover-schaltflaeche" + endung + ".png");
		ImageIO.write(zeichne(aktionen, 4, breite, hoehe, 0, geo.contentLeft() + 40,
				knopfY + 8, maske), "png", ueberKnopf);
		System.out.println("geschrieben: " + ueberKnopf);

		// Der Zustand, in dem die Maus ueber einem Blatt der Seitenzeile liegt.
		File ueberBlatt = new File(ziel, "admin-hover-blatt" + endung + ".png");
		ImageIO.write(zeichne(alle.get(0), 0, breite, hoehe, 0,
				geo.left() + 3 * (geo.tabWidth() + TAB_GAP) + 4, geo.tabTop() + 8, maske), "png", ueberBlatt);
		System.out.println("geschrieben: " + ueberBlatt);

		// Der Zustand, in dem die Maus ueber der Schaltflaeche unten liegt.
		File ueberZurueck = new File(ziel, "admin-hover-zurueck" + endung + ".png");
		ImageIO.write(zeichne(alle.get(0), 0, breite, hoehe, 0,
				geo.contentLeft() + 20, geo.footerTop() + 8, maske), "png", ueberZurueck);
		System.out.println("geschrieben: " + ueberZurueck);
	}

	/**
	 * Die obere Kante jeder Zeile, gerechnet von der oberen Kante des Feldes.
	 *
	 * <p>Der Bildschirm berechnet die Stellen genauso - so zeigt das Bild genau
	 * das, was der Bildschirm zeigt.</p>
	 *
	 * @param rows die Zeilen der Seite
	 * @param geo die Stellen des Menues
	 * @return die oberen Kanten der Zeilen
	 */
	private static int[] zeilenPositionen(List<Row> rows, AdminLayout.Geometry geo) {
		int[] tops = new int[rows.size()];

		int y = 0;

		for (int index = 0; index < rows.size(); index++) {
			Row row = rows.get(index);

			tops[index] = y;

			y += row.button() ? AdminLayout.rowHeight(true, 0)
					: AdminLayout.rowHeight(false, AdminLayout.wrap(row.text(),
							geo.contentWidth() - row.indent() * 8, MEASURER).size());
		}

		return tops;
	}

	/**
	 * Zeichnet nur den Inhalt des Feldes, in einer eigenen Farbe.
	 *
	 * <p>In dieser Maske steht der Text des Inhalts in Magenta und die
	 * Schaltflaechen des Inhalts in Gruen. Alles andere fehlt. Damit laesst sich
	 * pruefen, ob der Inhalt das Feld verlaesst.</p>
	 *
	 * @param g der Zeichner
	 * @param rows die Zeilen der Seite
	 * @param geo die Stellen des Menues
	 * @param scroll wie weit der Text nach unten gescrollt ist
	 */
	private static void zeichneMaske(Graphics2D g, List<Row> rows, AdminLayout.Geometry geo,
			int scroll) {
		int[] tops = zeilenPositionen(rows, geo);

		for (int index = 0; index < rows.size(); index++) {
			Row row = rows.get(index);
			int y = geo.contentTop() - AdminLayout.alignedToLine(scroll, LINE_HEIGHT) + tops[index];
			int indent = geo.contentLeft() + row.indent() * 8;

			if (row.button()) {
				if (AdminLayout.isVisible(y, BUTTON_HEIGHT, geo.contentTop(), geo.contentBottom())) {
					g.setColor(COLOR_MASK_BUTTON);
					g.fillRect(indent, y, geo.contentWidth(), BUTTON_HEIGHT);
				}

				continue;
			}

			int zeile = 0;

			for (String line : AdminLayout.wrap(row.text(), geo.contentWidth() - row.indent() * 8,
					MEASURER)) {
				int oben = y + zeile * LINE_HEIGHT;

				if (AdminLayout.isVisible(oben, LINE_HEIGHT, geo.contentTop(), geo.contentBottom())) {
					g.setColor(COLOR_MASK_TEXT);
					zeichneText(g, line, indent, oben + 10);
				}

				zeile++;
			}
		}
	}

	/** Die Hoehe des Feldes, in dem der Text steht. */
	private static int feldHoehe(int breite, int hoehe) {
		AdminLayout.Geometry geo = AdminLayout.geometry(breite, hoehe, TABS.length, MARGIN,
				TAB_HEIGHT, 22);

		return geo.contentBottom() - geo.contentTop();
	}

	/** Die Hoehe des ganzen Textes einer Seite. */
	private static int inhaltHoehe(List<Row> rows, int breite, int hoehe) {
		AdminLayout.Geometry geo = AdminLayout.geometry(breite, hoehe, TABS.length, MARGIN,
				TAB_HEIGHT, 22);

		int hoehe2 = 0;

		for (Row row : rows) {
			hoehe2 += row.button() ? AdminLayout.rowHeight(true, 0)
					: AdminLayout.rowHeight(false, AdminLayout.wrap(row.text(),
							geo.contentWidth() - row.indent() * 8, MEASURER).size());
		}

		return hoehe2;
	}

	/** Die Seiten mit ihren Zeilen. */
	private static List<List<Row>> seiten() {
		List<List<Row>> seiten = new ArrayList<>();

		seiten.add(List.of(
				Row.heading("Secure Client Additions 1.1.8"),
				Row.text("Server: play.samplecraft.net (25565) - verbunden"),
				Row.ok("Pruefung der Artefakte: 26 Mods, 1 Resource Pack, 1 Shader"),
				Row.text("Letzte Pruefung: vor 3 Sekunden"),
				Row.dim("Die Pruefung liest nur. Sie aendert keine Datei, ausser sie sperrt "
						+ "eine Mod des Spielers, die nicht in der Allowlist steht."),
				Row.heading("Die Schalter"),
				Row.text("Pruefung der Mods: an"),
				Row.text("Pruefung der Resource Packs: an"),
				Row.text("Pruefung der Shader: an"),
				Row.text("Meldung an den Server: an"),
				Row.button("Pruefung jetzt starten"),
				Row.heading("Die Spieler"),
				Row.text("Sample_Craft (Administrator) - im Spiel"),
				Row.text("EinGast - im Spiel"),
				Row.button("Das Spiel eines Spielers beenden")));

		seiten.add(List.of(
				Row.heading("Die geladenen Mods (26)"),
				Row.file("sodium-WpLMZKBh.jar"),
				Row.dim("Version 0.6.0 - Besitzer: der Launcher - erlaubt"),
				Row.file("nrc-client-26.4.6297484-working+fabric.26.3.jar"),
				Row.dim("Besitzer: der Launcher - erlaubt"),
				Row.file("waypoints-1.2.3.jar"),
				Row.dim("Besitzer: der Spieler - NICHT erlaubt - gesperrt"),
				Row.heading("Die Wege, auf denen die Dateien liegen"),
				Row.dim("Der Mod-Cache des Launchers: /home/spieler/.local/share/PrismLauncher"
						+ "/instances/noriskclient/mods"),
				Row.dim("Der Mods-Ordner des Spiels: /home/spieler/.minecraft/mods"),
				Row.dim("Der eigene Ordner des Loaders: mods/nrc-26.3-fabric")));

		seiten.add(List.of(
				Row.heading("Der Vergleich mit der Allowlist"),
				Row.text("26 geladene Mods, 26 Eintraege in der Allowlist"),
				Row.ok("sodium-WpLMZKBh.jar - erlaubt (Besitzer: der Launcher)"),
				Row.ok("nrc-client-26.4.6297484-working+fabric.26.3.jar - erlaubt"),
				Row.bad("waypoints-1.2.3.jar - nicht in der Allowlist"),
				Row.dim("Der Client wuerde diese Datei sperren: sie wird in "
						+ "waypoints-1.2.3.jar.disabled umbenannt und nicht geloescht."),
				Row.heading("Die Eintraege, die nicht geladen sind"),
				Row.text("nrc-mini - eine Alternative zum Produktionspack"),
				Row.text("nrc-standalone - eine Alternative zum Produktionspack"),
				Row.heading("Der Entwurf der Allowlist"),
				Row.dim("Der Entwurf traegt die Mods des Mods-Ordners als Besitz des "
						+ "Spielers ein. Ist es die eigene Mod aus der .noriskpack, setze "
						+ "den Besitzer auf 'launcher'."),
				Row.button("Den Entwurf in die Zwischenablage legen"),
				Row.button("Den Entwurf als Datei schreiben")));

		seiten.add(List.of(
				Row.heading("Die Ordner des Clients"),
				Row.file("~/.minecraft/config/secure-client-additions/"),
				Row.dim("Die Konfiguration des Clients: der Cache, das Log, die gesperrten "
						+ "Dateien und die Sperren."),
				Row.file("~/.minecraft/config/secure-client-additions/cache/mod_cache/"),
				Row.dim("Der Cache der Dateien, die der Client selbst laedt."),
				Row.file("~/.minecraft/config/secure-client-additions/logs/latest.log"),
				Row.dim("Das Log des letzten Laufs."),
				Row.heading("Die Konfiguration des ModPacks"),
				Row.file("https://raw.githubusercontent.com/LeoGoettlinger/SC-ModPack/main/"
						+ "secure-client/allowlist.json"),
				Row.dim("Die Allowlist, die der Client benutzt.")));

		seiten.add(List.of(
				Row.heading("Die Aktionen"),
				Row.button("Pruefung jetzt starten"),
				Row.button("Alle Sperren zuruecknehmen"),
				Row.button("Die gesperrten Dateien anzeigen"),
				Row.button("Den Entwurf der Allowlist erzeugen"),
				Row.heading("Der Neustart"),
				Row.dim("Der Client laedt die Mods des ModPacks bei jedem Start neu. "
						+ "Nach einer Aenderung an der Allowlist muss das Spiel neu "
						+ "gestartet werden."),
				Row.button("Zurueck zum Spiel")));

		seiten.add(List.of(
				Row.heading("Die Testwerkzeuge"),
				Row.text("Sie aendern nichts - sie zeigen nur, was der Client tun wuerde."),
				Row.button("Pruefen, ohne etwas zu aendern"),
				Row.button("Den Blockvorgang ueben"),
				Row.button("Die eigene Mod pruefen"),
				Row.heading("Die Sperren"),
				Row.text("3 Mods sind gesperrt."),
				Row.file("waypoints-1.2.3.jar.disabled"),
				Row.dim("Gesperrt am 4. Dezember 2026 um 18:22."),
				Row.button("Alle Sperren zuruecknehmen")));

		return seiten;
	}

	/**
	 * Zeichnet einen Text zeichenweise.
	 *
	 * <p>Das Spiel setzt jedes Zeichen einzeln und gibt jedem Zeichen seinen Platz.
	 * Der Vorschau-Font ist nicht genau so breit wie der des Spiels - deshalb wird
	 * hier der Abstand fest gesetzt. Das Bild zeigt dann genau die Breite, die der
	 * Client berechnet.</p>
	 *
	 * @param g der Zeichner
	 * @param text der Text
	 * @param x die linke Kante
	 * @param y die Grundlinie
	 */
	private static void zeichneText(Graphics2D g, String text, int x, int y) {
		for (int i = 0; i < text.length(); i++) {
			g.drawString(String.valueOf(text.charAt(i)), x + i * CHAR_WIDTH, y);
		}
	}

	/**
	 * Zeichnet eine Seite.
	 *
	 * @param rows die Zeilen der Seite
	 * @param seite die Nummer der Seite
	 * @param breite die Breite des Fensters
	 * @param hoehe die Hoehe des Fensters
	 * @param scroll wie weit der Text nach unten gescrollt ist
	 * @param mouseX die Stelle der Maus in der Waagerechten, -1 fuer keine Maus
	 * @param mouseY die Stelle der Maus in der Senkrechten, -1 fuer keine Maus
	 * @return das Bild
	 */
	private static BufferedImage zeichne(List<Row> rows, int seite, int breite, int hoehe,
			int scroll, int mouseX, int mouseY, boolean maske) {
		BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = bild.createGraphics();

		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
				RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
				RenderingHints.VALUE_ANTIALIAS_ON);

		// Der Font des Spiels: je Zeichen sechs Pixel. Damit das Bild zeigt, was
		// das Spiel zeigt, wird der Text zeichenweise gezeichnet - jedes Zeichen
		// genau sechs Pixel von dem vorherigen entfernt.
		Font font = new Font(Font.MONOSPACED, Font.PLAIN, 11);

		g.setFont(font);
		g.setColor(new Color(0x101318));
		g.fillRect(0, 0, breite, hoehe);

		AdminLayout.Geometry geo = AdminLayout.geometry(breite, hoehe, TABS.length, MARGIN,
				TAB_HEIGHT, 22);

		if (maske) {
			zeichneMaske(g, rows, geo, scroll);

			g.dispose();

			return bild;
		}

		g.setColor(COLOR_PANEL);
		g.fillRect(geo.left(), geo.top(), geo.right() - geo.left(), geo.bottom() - geo.top());

		g.setColor(COLOR_FRAME);
		g.setStroke(new BasicStroke(1f));
		g.drawRect(geo.left(), geo.top(), geo.right() - geo.left() - 1, geo.bottom() - geo.top() - 1);

		g.setColor(COLOR_TEXT);
		zeichneText(g, "Secure Client - Administration", breite / 2 - 108, geo.top() + 14);

		for (int index = 0; index < TABS.length; index++) {
			int x = geo.left() + index * (geo.tabWidth() + TAB_GAP);

			boolean hovered = mouseX >= x && mouseX < x + geo.tabWidth()
					&& mouseY >= geo.tabTop() && mouseY < geo.tabTop() + TAB_HEIGHT;

			g.setColor(index == seite ? COLOR_TAB_ACTIVE
					: hovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
			g.fillRect(x, geo.tabTop(), geo.tabWidth(), TAB_HEIGHT);

			String name = AdminLayout.trim(TABS[index], geo.tabWidth() - 4, MEASURER);

			g.setColor(COLOR_BUTTON_TEXT);
			int textBreite = name.length() * CHAR_WIDTH;
			zeichneText(g, name, x + (geo.tabWidth() - textBreite) / 2, geo.tabTop() + 15);
		}

		g.setColor(new Color(0x80000000));
		g.fillRect(geo.contentLeft() - 4, geo.contentTop() - 4,
				geo.contentWidth() + 10, geo.contentBottom() - geo.contentTop() + 8);

		// Der Inhalt. Der Text scrollt nur in ganzen Zeilen - eine halbe Zeile
		// wuerde ueber den Rand des Feldes laufen.
		int[] tops = zeilenPositionen(rows, geo);

		for (int index = 0; index < rows.size(); index++) {
			Row row = rows.get(index);
			int y = geo.contentTop() - AdminLayout.alignedToLine(scroll, LINE_HEIGHT) + tops[index];
			int indent = geo.contentLeft() + row.indent() * 8;

			if (row.button()) {
				// Eine Schaltflaeche, die nicht vollstaendig im Feld liegt, wird
				// gar nicht gezeichnet - sonst wuerde sie ueber den Rand und ueber
				// die Schaltflaeche unten laufen.
				if (AdminLayout.isVisible(y, BUTTON_HEIGHT, geo.contentTop(), geo.contentBottom())) {
					boolean hovered = mouseX >= indent && mouseX < indent + geo.contentWidth()
							&& mouseY >= y && mouseY < y + BUTTON_HEIGHT;

					g.setColor(hovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
					g.fillRect(indent, y, geo.contentWidth(), BUTTON_HEIGHT);

					g.setColor(row.color());
					zeichneText(g, AdminLayout.trim(row.text(), geo.contentWidth() - 8, MEASURER),
							indent + 6, y + 13);
				}

				continue;
			}

			int zeile = 0;

			for (String line : AdminLayout.wrap(row.text(), geo.contentWidth() - row.indent() * 8,
					MEASURER)) {
				int oben = y + zeile * LINE_HEIGHT;

				if (AdminLayout.isVisible(oben, LINE_HEIGHT, geo.contentTop(), geo.contentBottom())) {
					g.setColor(row.color());
					zeichneText(g, line, indent, oben + 10);
				}

				zeile++;
			}
		}

		// Die Schaltflaeche unten.
		boolean zurueckHover = mouseX >= geo.contentLeft()
				&& mouseX < geo.contentLeft() + 100
				&& mouseY >= geo.footerTop() && mouseY < geo.footerTop() + 20;

		g.setColor(zurueckHover ? COLOR_BUTTON_HOVER : COLOR_BUTTON);
		g.fillRect(geo.contentLeft(), geo.footerTop(), 100, 20);
		g.setColor(COLOR_BUTTON_TEXT);
		zeichneText(g, "Zurück", geo.contentLeft() + 10, geo.footerTop() + 14);

		// Der Scrollbalken: die Seite ist länger als das Feld.
		int barHeight = geo.contentBottom() - geo.contentTop();
		int max = AdminLayout.maxScroll(inhaltHoehe(rows, breite, hoehe), barHeight);

		if (max > 0) {
			int thumb = AdminLayout.thumbHeight(barHeight, max);
			int thumbTop = geo.contentTop()
					+ AdminLayout.thumbTop(barHeight, thumb, scroll, max);

			g.setColor(new Color(0x60000000));
			g.fillRect(geo.contentLeft() + geo.contentWidth() + 4, geo.contentTop(), 4, barHeight);

			g.setColor(new Color(0x8A9099));
			g.fillRect(geo.contentLeft() + geo.contentWidth() + 4, thumbTop, 4, thumb);
		}

		g.dispose();

		return bild;
	}
}
