package com.samplecraft.secureclientadditions.client;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.samplecraft.secureclientadditions.AllowlistWriter;
import com.samplecraft.secureclientadditions.FileBlocking;
import com.samplecraft.secureclientadditions.ModPackCompare;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.AdminSettings;

import com.mojang.blaze3d.Blaze3D;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The menu of the administrator of the client.
 *
 * <p>It is opened with the minus key and shows what is installed on the client, where the
 * files are and which links belong to the mod. The administrator can start the checks
 * again, can undo a block, can close the game of another player and can try out what the
 * client does without changing anything.</p>
 *
 * <p>The page "Modpack" compares the mods that are loaded right now with the allow list of
 * the mod pack and writes the entries of an allow list for them. That is the place where
 * the administrator of the mod pack sees whether the pack he configured is the pack that
 * the players really have.</p>
 *
 * <p>The settings of the menu are the settings of the administrator of this client. They
 * live in their own file and do not change the settings of the mod pack.</p>
 *
 * <p>The menu draws itself. It does not use the layout of the game: the layout puts the
 * row of the pages over the text, and it has no room for the hundreds of files that a
 * client with a big mod pack has. Here the pages have their own row, the text has its
 * own field, and the whole field can be scrolled with the mouse wheel.</p>
 */
public class ScAdminScreen extends Screen {

	/** The pages of the menu. */
	private static final String[] TABS = { "Übersicht", "Daten", "Modpack", "Links", "Aktionen", "Tests" };

	/** The number of the page with the state of the client. */
	private static final int TAB_OVERVIEW = 0;

	/** The number of the page with the files. */
	private static final int TAB_DATA = 1;

	/** The number of the page with the comparison of the mod pack. */
	private static final int TAB_MODPACK = 2;

	/** The number of the page with the links. */
	private static final int TAB_LINKS = 3;

	/** The number of the page with the actions. */
	private static final int TAB_ACTIONS = 4;

	/** The number of the page with the test tools. */
	private static final int TAB_TESTS = 5;

	/** The colour of an ordinary line. */
	private static final int COLOR_TEXT = 0xFFE2E2E2;

	/** The colour of a heading. */
	private static final int COLOR_HEADING = 0xFF7FD4FF;

	/** The colour of a good news. */
	private static final int COLOR_OK = 0xFF7CE07C;

	/** The colour of bad news. */
	private static final int COLOR_BAD = 0xFFFF8A80;

	/** The colour of a line that only gives an explanation. */
	private static final int COLOR_DIM = 0xFF9EA0A6;

	/** The colour of a line that belongs to the name of a file. */
	private static final int COLOR_FILE = 0xFFC9A0FF;

	/** The colour of the surface of the menu. */
	private static final int COLOR_PANEL = 0xE00C0E12;

	/** The colour of the frame around the text. */
	private static final int COLOR_FRAME = 0xFF4A4F58;

	/** The colour of the surface of a button. */
	private static final int COLOR_BUTTON = 0xFF2A2E35;

	/** The colour of the surface of a button under the mouse. */
	private static final int COLOR_BUTTON_HOVER = 0xFF454C57;

	/** The colour of the surface of the button of the page that is shown. */
	private static final int COLOR_TAB_ACTIVE = 0xFF33526E;

	/** The colour of the text on a button. */
	private static final int COLOR_BUTTON_TEXT = 0xFFF0F0F0;

	/** The distance of the menu to the border of the window. */
	private static final int MARGIN = 8;

	/** The height of the row with the pages. */
	private static final int TAB_HEIGHT = 22;

	/** The height of a line of text. */
	private static final int LINE_HEIGHT = 12;

	/** The height of a button in the text. */
	private static final int BUTTON_HEIGHT = 18;

	/** How many lines of the draft of the allow list are shown at once. */
	private static final int DRAFT_LINES = 14;

	/**
	 * One line of the menu.
	 *
	 * @param text the text of the line
	 * @param color the colour of the text
	 * @param indent how far the line is indented
	 * @param action what the line does when it is clicked, {@code null} for a plain text
	 */
	private record Row(String text, int color, int indent, Runnable action) {

		/** Whether the line is a button. */
		boolean isButton() {
			return this.action != null;
		}
	}

	private int tab;
	private String selectedPlayer;
	private List<String> players = List.of();
	private String serverMessage = "";
	private ScAdminData data;

	/** The lines of the page that is shown. */
	private List<Row> rows = List.of();

	/** The text of the draft of the allow list. */
	private List<String> draft = List.of();

	/** The first line of the draft that is shown. */
	private int draftOffset;

	/** The text of the draft that was copied into the clipboard. */
	private String copied = "";

	/** How far the text is scrolled down. */
	private int scroll;

	/** The upper edge of the text. */
	private int contentTop;

	/** The lower edge of the text. */
	private int contentBottom;

	/** The left edge of the text. */
	private int contentLeft;

	/** The width of the text. */
	private int contentWidth;

	public ScAdminScreen() {
		super(Component.literal("Secure Client - Administration"));
	}

	@Override
	public void resize(int width, int height) {
		super.resize(width, height);
		this.rebuildWidgets();
	}

	@Override
	protected void init() {
		this.rebuild();
	}

	@Override
	protected void rebuildWidgets() {
		this.rebuild();
	}

	/** Builds the lines of the page that is shown. */
	private void rebuild() {
		if (this.data == null) {
			this.data = ScAdminData.collect();
		}

		List<Row> rows = new ArrayList<>();

		switch (this.tab) {
			case TAB_DATA -> rows = pageData();
			case TAB_MODPACK -> rows = pageModPack();
			case TAB_LINKS -> rows = pageLinks();
			case TAB_ACTIONS -> rows = pageActions();
			case TAB_TESTS -> rows = pageTests();
			default -> rows = pageOverview();
		}

		this.rows = List.copyOf(rows);
		this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll()));
	}

	// ------------------------------------------------------------------ the pages

	/** The page with the state of the client. */
	private List<Row> pageOverview() {
		List<Row> rows = new ArrayList<>();

		for (String line : this.data.overview()) {
			rows.add(new Row(line, colourOfOverview(line), 0, null));
		}

		return rows;
	}

	/** The page with the files and the mods. */
	private List<Row> pageData() {
		List<Row> rows = new ArrayList<>();

		for (String line : this.data.data()) {
			rows.add(new Row(line, COLOR_TEXT, 0, null));
		}

		return rows;
	}

	/**
	 * The page that compares the mod pack with the allow list.
	 *
	 * <p>It shows whether the mods that are loaded right now fit to the allow list of the
	 * mod pack, and it writes the entries of an allow list for them. The administrator
	 * copies them into the allow list of the mod pack repository.</p>
	 */
	private List<Row> pageModPack() {
		List<Row> rows = new ArrayList<>();

		ModPackCompare.Report report = this.data.modPackReport();

		rows.add(new Row("Modpack und Allowlist", COLOR_HEADING, 0, null));

		if (report.matches()) {
			rows.add(new Row("Das geladene Modpack passt zur Allowlist ("
					+ report.covered() + " von " + report.loaded() + " Mods).", COLOR_OK, 1, null));
		} else {
			rows.add(new Row(report.deviations().size()
					+ " Abweichungen - das geladene Modpack passt nicht zur Allowlist.",
					COLOR_BAD, 1, null));
		}

		rows.add(new Row("Geladene Mods", COLOR_HEADING, 0, null));

		rows.add(new Row(report.loaded() + " Mods geladen  -  " + report.covered()
				+ " davon in der Allowlist  -  " + this.data.allowlistDraftNewCount()
				+ " kommen neu in den Entwurf  -  " + this.data.allowlistDraftSkipped().size()
				+ " werden nicht eingetragen", COLOR_DIM, 1, null));

		for (ModPackCompare.Finding finding : report.findings()) {
			String name = finding.mod().name();
			String version = finding.mod().version();

			rows.add(new Row("- " + name + (version.isEmpty() ? "" : " " + version)
					+ "  [" + finding.label() + "]"
					+ (finding.reason().isEmpty() ? "" : "  " + finding.reason()),
					colourOfFinding(finding), 1, null));
		}

		if (!report.notLoaded().isEmpty()) {
			rows.add(new Row("In der Allowlist, aber nicht geladen: "
					+ String.join(", ", report.notLoaded())
					+ "  (das ist normal - die beiden Nightly-Packs sind Alternativen "
					+ "zum Produktionspack)", COLOR_DIM, 1, null));
		}

		rows.add(new Row("Allowlist aus den geladenen Mods erzeugen", COLOR_HEADING, 0, null));

		rows.add(new Row("Der Entwurf ist die Allowlist, wie sie ist, plus die Mods, die "
				+ "gerade laufen und die Allowlist noch nicht nennt. Die Eintraege, die "
				+ "nicht geladen sind, bleiben stehen - nrc-mini und nrc-standalone sind "
				+ "Alternativen zum Produktionspack. Eine eigene Mod des Administrators "
				+ "kommt aus der .noriskpack: der Launcher liefert sie. Ihr Eintrag "
				+ "bekommt den SHA-256 und die Version aus dem JAR und gehoert dem Launcher "
				+ "- ihre JAR gehoert NICHT ins ModPack-Repository, sonst laeuft die Mod "
				+ "zweimal im Spiel und das Spiel startet nicht. Eine Mod, die aus dem "
				+ "Cache des Launchers kommt und die nicht in der Allowlist steht, ist "
				+ "keine Mod des ModPacks - der Spieler hat sie ueber den eingebauten "
				+ "Mod-Downloader installiert. Sie wird nicht eingetragen: die Allowlist "
				+ "ist die Erlaubnisliste, und ein Eintrag wuerde sie allen Spielern "
				+ "erlauben. Sie bleibt eine Meldung.", COLOR_DIM, 0, null));

		rows.add(new Row("Allowlist erzeugen", COLOR_BUTTON_TEXT, 0, () -> createDraft()));

		if (!this.draft.isEmpty()) {
			rows.add(new Row("Entwurf: " + ScAdminData.allowlistDraftFile(), COLOR_FILE, 0, null));

			for (String hint : this.data.allowlistDraftHints()) {
				rows.add(new Row(hint, COLOR_TEXT, 1, null));
			}

			rows.addAll(skippedByReason());

			if (!this.copied.isEmpty()) {
				rows.add(new Row("In die Zwischenablage kopiert: ja", COLOR_OK, 1, null));
			}

			rows.add(new Row("In die Zwischenablage kopieren", COLOR_BUTTON_TEXT, 0, () -> copyDraft()));

			int from = Math.min(this.draftOffset, Math.max(0, this.draft.size() - DRAFT_LINES));
			int to = Math.min(this.draft.size(), from + DRAFT_LINES);

			for (String line : this.draft.subList(from, to)) {
				rows.add(new Row(line.isEmpty() ? " " : line, COLOR_FILE, 1, null));
			}

			if (this.draft.size() > DRAFT_LINES) {
				rows.add(new Row("▲  Entwurf nach oben", COLOR_BUTTON_TEXT, 0, () -> {
					this.draftOffset = Math.max(0, this.draftOffset - DRAFT_LINES);
					this.rebuild();
				}));

				rows.add(new Row("▼  Entwurf nach unten", COLOR_BUTTON_TEXT, 0, () -> {
					this.draftOffset = Math.min(Math.max(0, this.draft.size() - DRAFT_LINES),
							this.draftOffset + DRAFT_LINES);
					this.rebuild();
				}));
			}
		}

		return rows;
	}

	/** The page with the links. */
	private List<Row> pageLinks() {
		List<Row> rows = new ArrayList<>();

		for (ScAdminData.Link link : this.data.links()) {
			rows.add(new Row(link.name(), COLOR_HEADING, 0, null));
			rows.add(new Row(link.url(), COLOR_FILE, 1, () -> open(link.url())));
		}

		return rows;
	}

	/** The page with the actions of the administrator. */
	private List<Row> pageActions() {
		List<Row> rows = new ArrayList<>();

		rows.add(new Row("Pruefung", COLOR_HEADING, 0, null));
		rows.add(new Row("Pruefung erneut starten", COLOR_BUTTON_TEXT, 0,
				() -> SecureClientAdditionsClient.requestRecheck()));
		rows.add(new Row("Konfiguration neu laden", COLOR_BUTTON_TEXT, 0,
				() -> SecureClientAdditionsClient.requestRefresh()));
		rows.add(new Row("Spiel neu starten", COLOR_BUTTON_TEXT, 0,
				() -> ScResetter.restart(this.minecraft)));

		rows.add(new Row("Gesperrte Dateien", COLOR_HEADING, 0, null));

		List<Path> blocked = this.data.blockedFiles();

		if (blocked.isEmpty()) {
			rows.add(new Row("Es ist keine Datei gesperrt.", COLOR_TEXT, 1, null));
		}

		for (Path file : blocked) {
			rows.add(new Row(file.getFileName() + "  ->  zurueckholen", COLOR_BUTTON_TEXT, 1, () -> {
				Path restored = FileBlocking.restore(file);

				if (restored != null) {
					SecureClientAdditions.LOGGER.info("The blocked file {} was restored", restored);
				}

				this.data = null;
				this.rebuildWidgets();
			}));
		}

		rows.add(new Row("Server", COLOR_HEADING, 0, null));

		if (!this.serverMessage.isBlank()) {
			for (String line : this.serverMessage.split("\n")) {
				rows.add(new Row(line, COLOR_TEXT, 1, null));
			}
		}

		if (this.selectedPlayer == null) {
			rows.add(new Row("Online-Spieler des Servers anzeigen", COLOR_BUTTON_TEXT, 0, () -> {
				SecureClientAdditionsClient.requestOnlinePlayers();
				this.rebuild();
			}));

			for (String player : this.players) {
				rows.add(new Row(player + "  ->  auswaehlen", COLOR_BUTTON_TEXT, 1, () -> {
					this.selectedPlayer = player;
					this.rebuild();
				}));
			}
		} else {
			rows.add(new Row("Ausgewaehlt: " + this.selectedPlayer, COLOR_HEADING, 1, null));
			rows.add(new Row("Spiel schliessen", COLOR_BUTTON_TEXT, 0, () -> {
				SecureClientAdditionsClient.requestAdminAction("close", this.selectedPlayer);
				this.selectedPlayer = null;
				this.rebuild();
			}));
			rows.add(new Row("ModPack deaktivieren", COLOR_BUTTON_TEXT, 0, () -> {
				SecureClientAdditionsClient.requestAdminAction("deactivate", this.selectedPlayer);
				this.selectedPlayer = null;
				this.rebuild();
			}));
			rows.add(new Row("Informationen anzeigen", COLOR_BUTTON_TEXT, 0, () -> {
				SecureClientAdditionsClient.requestAdminAction("info", this.selectedPlayer);
				this.selectedPlayer = null;
				this.rebuild();
			}));
			rows.add(new Row("Auswahl aufheben", COLOR_BUTTON_TEXT, 0, () -> {
				this.selectedPlayer = null;
				this.rebuild();
			}));
		}

		return rows;
	}

	/** The page with the test tools of the administrator. */
	private List<Row> pageTests() {
		List<Row> rows = new ArrayList<>();

		AdminSettings settings = this.data.settings();

		rows.add(new Row("Die Tests des Administrators", COLOR_HEADING, 0, null));
		rows.add(new Row("Diese Schalter gelten nur fuer diesen Client. "
				+ "Sie aendern nichts am ModPack.", COLOR_DIM, 0, null));

		rows.add(new Row("Pruefungen auch fuer mich ausfuehren: "
				+ (settings.checksForMe() ? "ja" : "nein"), COLOR_BUTTON_TEXT, 0, () -> {
			settings.setChecksForMe(!settings.checksForMe());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		}));

		rows.add(new Row("Nur melden, nichts sperren: "
				+ (settings.dryRun() ? "ja" : "nein"), COLOR_BUTTON_TEXT, 0, () -> {
			settings.setDryRun(!settings.dryRun());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		}));

		rows.add(new Row("Blockliste anwenden: "
				+ (settings.applyBlocklist() ? "ja" : "nein"), COLOR_BUTTON_TEXT, 0, () -> {
			settings.setApplyBlocklist(!settings.applyBlocklist());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		}));

		rows.add(new Row("Meldungen an den Server: "
				+ (settings.reportToServer() ? "ja" : "nein"), COLOR_BUTTON_TEXT, 0, () -> {
			settings.setReportToServer(!settings.reportToServer());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		}));

		rows.add(new Row("Mods", COLOR_HEADING, 0, null));
		rows.add(new Row("Ein Klick erlaubt die Mod, ein weiterer sperrt sie, ein dritter "
				+ "nimmt die Handregel wieder zurueck.", COLOR_DIM, 0, null));

		for (InstalledArtefacts.Artefact mod : this.data.mods()) {
			String id = mod.id() == null ? mod.name() : mod.id();
			boolean allowed = settings.isAllowedByHand(id);
			boolean blocked = settings.isBlockedByHand(id);

			String state = allowed ? "erlaubt" : blocked ? "gesperrt" : "normal";

			rows.add(new Row(mod.name() + "  [" + state + "]", COLOR_BUTTON_TEXT, 1, () -> {
				if (settings.isAllowedByHand(id)) {
					settings.setAllowedIds(without(settings.allowedIds(), id));
					settings.setBlockedIds(with(settings.blockedIds(), id));
				} else if (settings.isBlockedByHand(id)) {
					settings.setBlockedIds(without(settings.blockedIds(), id));
				} else {
					settings.setAllowedIds(with(settings.allowedIds(), id));
				}

				settings.save();
				this.data = null;
				this.rebuildWidgets();
			}));
		}

		return rows;
	}

	/**
	 * The mods that the draft does not write into the allow list, grouped by the reason.
	 *
	 * <p>A client with a big mod pack has dozens of files that the launcher only
	 * fetched. One line per file would fill the whole page; grouped by the reason the
	 * administrator sees how many there are and which ones they are.</p>
	 *
	 * @return the lines
	 */
	private List<Row> skippedByReason() {
		List<Row> rows = new ArrayList<>();

		Map<String, List<String>> groups = new LinkedHashMap<>();

		for (AllowlistWriter.Skipped skipped : this.data.allowlistDraftSkipped()) {
			groups.computeIfAbsent(skipped.reason(), key -> new ArrayList<>()).add(skipped.name());
		}

		if (groups.isEmpty()) {
			return rows;
		}

		rows.add(new Row("Nicht eingetragen", COLOR_HEADING, 0, null));

		for (Map.Entry<String, List<String>> group : groups.entrySet()) {
			rows.add(new Row(group.getValue().size() + " Mods - " + group.getKey(),
					COLOR_DIM, 1, null));

			StringBuilder names = new StringBuilder();

			for (String name : group.getValue()) {
				if (names.length() > 0) {
					names.append(", ");
				}

				names.append(name);
			}

			rows.add(new Row(names.toString(), COLOR_FILE, 1, null));
		}

		return rows;
	}

	/** The colour of a line of the overview. */
	private static int colourOfOverview(String line) {
		if (line.startsWith("Gesperrte Dateien:")) {
			return COLOR_TEXT;
		}

		if (line.contains("nicht erlaubt") || line.contains("Abweichung")) {
			return COLOR_BAD;
		}

		if (line.contains("ja")) {
			return COLOR_OK;
		}

		if (line.contains("nein")) {
			return COLOR_TEXT;
		}

		return COLOR_TEXT;
	}

	/** The colour of a finding of the comparison. */
	private static int colourOfFinding(ModPackCompare.Finding finding) {
		return switch (finding.state()) {
			case ALLOWED, ALWAYS_ALLOWED -> COLOR_OK;
			case BLOCKED, NOT_ALLOWED -> COLOR_BAD;
			case HASH_MISMATCH, VERSION_MISMATCH -> COLOR_FILE;
		};
	}

	// ------------------------------------------------------------------ the drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int left = MARGIN;
		int right = this.width - MARGIN;
		int top = MARGIN;
		int bottom = this.height - MARGIN;

		// The surface of the menu. Without it the text stands on the game world and
		// is hardly readable.
		graphics.fill(left, top, right, bottom, COLOR_PANEL);

		graphics.fill(left, top, right, top + 1, COLOR_FRAME);
		graphics.fill(left, bottom - 1, right, bottom, COLOR_FRAME);
		graphics.fill(left, top, left + 1, bottom, COLOR_FRAME);
		graphics.fill(right - 1, top, right, bottom, COLOR_FRAME);

		graphics.centeredText(this.font, this.title, this.width / 2, top + 6, COLOR_TEXT);

		int tabTop = top + 22;
		int tabWidth = (right - left - (TABS.length - 1) * 2) / TABS.length;

		for (int index = 0; index < TABS.length; index++) {
			int x = left + index * (tabWidth + 2);
			boolean active = index == this.tab;
			boolean hovered = inside(mouseX, mouseY, x, tabTop, x + tabWidth, tabTop + TAB_HEIGHT);

			int colour = active ? COLOR_TAB_ACTIVE : hovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON;

			graphics.fill(x, tabTop, x + tabWidth, tabTop + TAB_HEIGHT, colour);

			graphics.centeredText(this.font, Component.literal(TABS[index]),
					x + tabWidth / 2, tabTop + 7, COLOR_BUTTON_TEXT);
		}

		this.contentLeft = left + 8;
		this.contentWidth = right - left - 16 - 6;
		this.contentTop = tabTop + TAB_HEIGHT + 6;
		this.contentBottom = bottom - 26;

		graphics.fill(this.contentLeft - 4, this.contentTop - 4,
				this.contentLeft + this.contentWidth + 10, this.contentBottom + 4, 0x80000000);

		this.drawRows(graphics, mouseX, mouseY);

		int footerTop = bottom - 22;
		boolean back = inside(mouseX, mouseY, this.contentLeft, footerTop,
				this.contentLeft + 100, footerTop + 20);

		graphics.fill(this.contentLeft, footerTop, this.contentLeft + 100, footerTop + 20,
				back ? COLOR_BUTTON_HOVER : COLOR_BUTTON);

		graphics.text(this.font, Component.literal("Zurück"), this.contentLeft + 10, footerTop + 6,
				COLOR_BUTTON_TEXT);

		if (this.maxScroll() > 0) {
			int barHeight = this.contentBottom - this.contentTop;
			int thumb = Math.max(20, barHeight * barHeight / (barHeight + this.maxScroll()));
			int thumbTop = this.contentTop + (barHeight - thumb) * this.scroll / this.maxScroll();

			graphics.fill(this.contentLeft + this.contentWidth + 4, this.contentTop,
					this.contentLeft + this.contentWidth + 8, this.contentBottom, 0x60000000);
			graphics.fill(this.contentLeft + this.contentWidth + 4, thumbTop,
					this.contentLeft + this.contentWidth + 8, thumbTop + thumb, 0xFF8A9099);
		}
	}

	/** Draws the lines of the page, cut off at the edges of the field. */
	private void drawRows(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int y = this.contentTop - this.scroll;

		for (Row row : this.rows) {
			int indent = this.contentLeft + row.indent() * 8;

			if (row.isButton()) {
				boolean hovered = inside(mouseX, mouseY, indent, y,
						this.contentLeft + this.contentWidth, y + BUTTON_HEIGHT);

				graphics.fill(indent, y, this.contentLeft + this.contentWidth, y + BUTTON_HEIGHT,
						hovered ? COLOR_BUTTON_HOVER : COLOR_BUTTON);

				graphics.text(this.font, Component.literal(trim(row.text(), this.contentWidth - 8)),
						indent + 6, y + 5, row.color());

				y += BUTTON_HEIGHT;

				continue;
			}

			for (String line : wrap(row.text(), this.contentWidth - row.indent() * 8)) {
				if (y + LINE_HEIGHT >= this.contentTop && y <= this.contentBottom) {
					graphics.text(this.font, Component.literal(line), indent, y, row.color());
				}

				y += LINE_HEIGHT;
			}
		}
	}

	// ------------------------------------------------------------------ the mouse

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int mouseX = (int) event.x();
		int mouseY = (int) event.y();

		int left = MARGIN;
		int right = this.width - MARGIN;
		int tabTop = MARGIN + 22;
		int tabWidth = (right - left - (TABS.length - 1) * 2) / TABS.length;

		for (int index = 0; index < TABS.length; index++) {
			int x = left + index * (tabWidth + 2);

			if (inside(mouseX, mouseY, x, tabTop, x + tabWidth, tabTop + TAB_HEIGHT)) {
				this.tab = index;
				this.selectedPlayer = null;
				this.scroll = 0;
				this.rebuild();
				return true;
			}
		}

		int footerTop = this.height - MARGIN - 22;

		if (inside(mouseX, mouseY, this.contentLeft, footerTop, this.contentLeft + 100, footerTop + 20)) {
			this.onClose();
			return true;
		}

		int y = this.contentTop - this.scroll;

		for (Row row : this.rows) {
			int height = row.isButton() ? BUTTON_HEIGHT : LINE_HEIGHT;

			if (row.isButton() && inside(mouseX, mouseY, this.contentLeft + row.indent() * 8, y,
					this.contentLeft + this.contentWidth, y + height)) {
				row.action().run();
				return true;
			}

			y += row.isButton() ? height : LINE_HEIGHT * wrap(row.text(),
					this.contentWidth - row.indent() * 8).size();
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY == 0) {
			return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
		}

		int before = this.scroll;

		this.scroll -= (int) (scrollY * LINE_HEIGHT * 2);
		this.scroll = Math.max(0, Math.min(this.maxScroll(), this.scroll));

		return before != this.scroll;
	}

	/** The greatest value the scroll may have. */
	private int maxScroll() {
		int height = 0;

		for (Row row : this.rows) {
			height += row.isButton() ? BUTTON_HEIGHT : LINE_HEIGHT * wrap(row.text(),
					this.contentWidth - row.indent() * 8).size();
		}

		return Math.max(0, height - (this.contentBottom - this.contentTop));
	}

	/** Whether a point lies in a rectangle. */
	private static boolean inside(int mouseX, int mouseY, int x0, int y0, int x1, int y1) {
		return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
	}

	/** Cuts a text so that it fits into a width. */
	private String trim(String text, int width) {
		if (width <= 0) {
			return "";
		}

		if (this.font.width(text) <= width) {
			return text;
		}

		return this.font.plainSubstrByWidth(text, Math.max(0, width - this.font.width("..."))) + "...";
	}

	/** Breaks a text into lines that fit into a width. */
	private List<String> wrap(String text, int width) {
		List<String> lines = new ArrayList<>();

		if (text == null || text.isEmpty()) {
			return lines;
		}

		if (width <= 0) {
			lines.add(text);
			return lines;
		}

		StringBuilder line = new StringBuilder();

		for (String word : text.split(" ")) {
			String candidate = line.isEmpty() ? word : line + " " + word;

			if (!line.isEmpty() && this.font.width(candidate) > width) {
				lines.add(line.toString());
				line = new StringBuilder(word);
			} else {
				line = new StringBuilder(candidate);
			}
		}

		if (!line.isEmpty()) {
			lines.add(line.toString());
		}

		return lines;
	}

	// ------------------------------------------------------------------ the actions

	/**
	 * Writes the draft of the allow list and puts it into the clipboard.
	 *
	 * <p>The draft is written to a file in the folder of the mod, so that the administrator
	 * can also open it in an editor. The clipboard is the easier way: the administrator
	 * pastes the text into the allow list of the mod pack repository.</p>
	 */
	private void createDraft() {
		String text = this.data.allowlistDraft();
		Path file = ScAdminData.allowlistDraftFile();

		try {
			if (file.getParent() != null) {
				Files.createDirectories(file.getParent());
			}

			Files.writeString(file, text, StandardCharsets.UTF_8);

			SecureClientAdditions.LOGGER.info("The draft of the allow list was written to {}", file);
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("The draft of the allow list could not be written: {}",
					e.toString());
		}

		this.draft = new ArrayList<>(List.of(text.split("\n", -1)));
		this.draftOffset = 0;
		this.copied = "";

		copyDraft();
		this.rebuild();
	}

	/** Puts the draft of the allow list into the clipboard of the player. */
	private void copyDraft() {
		if (this.draft.isEmpty()) {
			return;
		}

		String text = String.join("\n", this.draft);

		try {
			if (this.minecraft != null && this.minecraft.keyboardHandler != null) {
				this.minecraft.keyboardHandler.setClipboard(text);
				this.copied = text;
			}
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("The draft could not be copied: {}", t.toString());
		}
	}

	/** Opens a link in the browser of the player. */
	private void open(String url) {
		try {
			Blaze3D.openUri(URI.create(url));
		} catch (Exception e) {
			SecureClientAdditions.LOGGER.warn("The link could not be opened: {}", e.toString());
		}
	}

	/** Removes an id from a list. */
	private static List<String> without(List<String> ids, String id) {
		List<String> result = new ArrayList<>();

		for (String entry : ids) {
			if (!entry.equals(id)) {
				result.add(entry);
			}
		}

		return result;
	}

	/** Adds an id to a list. */
	private static List<String> with(List<String> ids, String id) {
		List<String> result = new ArrayList<>(ids);

		if (!result.contains(id)) {
			result.add(id);
		}

		return result;
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(null);
		}
	}

	/**
	 * The names of the players that are online on the server.
	 *
	 * @param names the names
	 */
	public void setOnlinePlayers(List<String> names) {
		this.players = names == null ? List.of() : names;
		this.data = null;
		this.rebuildWidgets();
	}

	/**
	 * The answer of the server to a request of the administrator.
	 *
	 * <p>The answer is shown in the menu - it belongs to the administration and not into
	 * the chat of the game.</p>
	 *
	 * @param message the answer
	 */
	public void setServerMessage(String message) {
		this.serverMessage = message == null ? "" : message;
		this.tab = TAB_ACTIONS;
		this.data = null;
		this.rebuildWidgets();
	}
}
