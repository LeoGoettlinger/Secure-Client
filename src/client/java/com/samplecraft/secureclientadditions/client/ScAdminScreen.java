package com.samplecraft.secureclientadditions.client;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.samplecraft.secureclientadditions.AllowlistWriter;
import com.samplecraft.secureclientadditions.FileBlocking;
import com.samplecraft.secureclientadditions.ModPackCompare;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.AdminSettings;

import com.mojang.blaze3d.Blaze3D;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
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

	/** How many lines of the draft of the allow list are shown at once. */
	private static final int DRAFT_LINES = 14;

	private int tab;
	private String selectedPlayer;
	private List<String> players = List.of();
	private String serverMessage = "";
	private ScAdminData data;
	private HeaderAndFooterLayout layout;

	/** The lines of the draft of the allow list. */
	private List<String> draft = List.of();

	/** The first line of the draft that is shown. */
	private int draftOffset;

	/** The text of the draft that was copied into the clipboard. */
	private String copied = "";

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
		this.layout = new HeaderAndFooterLayout(this);
		this.addTitle();
		this.addTabs();
		this.addContents();
		this.addFooter();
		this.layout.visitWidgets(this::addRenderableWidget);
		this.repositionElements();
	}

	protected void addTitle() {
		this.layout.addTitleHeader(this.title, this.font);
	}

	/** The row with the buttons of the pages. */
	protected void addTabs() {
		LinearLayout tabs = LinearLayout.horizontal().spacing(2);

		for (int index = 0; index < TABS.length; index++) {
			int page = index;

			tabs.addChild(Button.builder(Component.literal(TABS[page]),
					button -> {
						this.tab = page;
						this.selectedPlayer = null;
						this.rebuildWidgets();
					})
					.width(90)
					.build());
		}

		tabs.arrangeElements();
		this.layout.addToContents(tabs);
	}

	/** The page that is shown. */
	protected void addContents() {
		if (this.data == null) {
			this.data = ScAdminData.collect();
		}

		LinearLayout body = LinearLayout.vertical().spacing(2);

		switch (this.tab) {
			case TAB_DATA -> addData(body);
			case TAB_MODPACK -> addModPack(body);
			case TAB_LINKS -> addLinks(body);
			case TAB_ACTIONS -> addActions(body);
			case TAB_TESTS -> addTests(body);
			default -> addOverview(body);
		}

		body.arrangeElements();
		this.layout.addToContents(body);
	}

	/** The page with the state of the client. */
	private void addOverview(LinearLayout body) {
		for (String line : this.data.overview()) {
			body.addChild(text(line, false));
		}
	}

	/** The page with the files and the mods. */
	private void addData(LinearLayout body) {
		for (String line : this.data.data()) {
			body.addChild(text(line, false));
		}
	}

	/** The page with the links. */
	private void addLinks(LinearLayout body) {
		for (ScAdminData.Link link : this.data.links()) {
			body.addChild(Button.builder(Component.literal(link.name() + "  ->  " + link.url()),
					button -> open(link.url()))
				.width(this.width - 40)
				.build());
		}
	}

	/**
	 * The page that compares the mod pack with the allow list.
	 *
	 * <p>It shows whether the mods that are loaded right now fit to the allow list of the
	 * mod pack, and it writes the entries of an allow list for them. The administrator
	 * copies them into the allow list of the mod pack repository.</p>
	 */
	private void addModPack(LinearLayout body) {
		ModPackCompare.Report report = this.data.modPackReport();

		body.addChild(text("Modpack und Allowlist", true));

		if (report.matches()) {
			body.addChild(text(Component.literal("Das geladene Modpack passt zur Allowlist ("
					+ report.covered() + " von " + report.loaded() + " Mods).")
					.withStyle(ChatFormatting.GREEN), false));
		} else {
			body.addChild(text(Component.literal(report.deviations().size()
					+ " Abweichungen - das geladene Modpack passt nicht zur Allowlist.")
					.withStyle(ChatFormatting.RED), false));
		}

		body.addChild(text("Geladene Mods", true));

		for (ModPackCompare.Finding finding : report.findings()) {
			String name = finding.mod().name();
			String version = finding.mod().version();

			body.addChild(text("- " + name + (version.isEmpty() ? "" : " " + version)
					+ "  [" + finding.label() + "]"
					+ (finding.reason().isEmpty() ? "" : "  " + finding.reason()), false));
		}

		if (!report.notLoaded().isEmpty()) {
			body.addChild(text("In der Allowlist, aber nicht geladen: "
					+ String.join(", ", report.notLoaded())
					+ "  (das ist normal - die beiden Nightly-Packs sind Alternativen "
					+ "zum Produktionspack)", false));
		}

		body.addChild(text("Allowlist aus den geladenen Mods erzeugen", true));
		body.addChild(text("Der Entwurf ist die Allowlist, wie sie ist, plus die Mods, die "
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
				+ "erlauben. Sie bleibt eine Meldung.",
				false));

		body.addChild(Button.builder(Component.literal("Allowlist erzeugen"),
				button -> createDraft())
				.width(280)
				.build());

		if (!this.draft.isEmpty()) {
			body.addChild(text("Entwurf: " + ScAdminData.allowlistDraftFile(), false));

			for (String hint : this.data.allowlistDraftHints()) {
				body.addChild(text(hint, false));
			}

			for (AllowlistWriter.Skipped skipped : this.data.allowlistDraftSkipped()) {
				body.addChild(text("Nicht eingetragen: " + skipped.name() + " - " + skipped.reason(),
						false));
			}

			if (!this.copied.isEmpty()) {
				body.addChild(text("In die Zwischenablage kopiert: ja", false));
			}

			body.addChild(Button.builder(Component.literal("In die Zwischenablage kopieren"),
					button -> copyDraft())
				.width(280)
				.build());

			int from = Math.min(this.draftOffset, Math.max(0, this.draft.size() - DRAFT_LINES));
			int to = Math.min(this.draft.size(), from + DRAFT_LINES);

			for (String line : this.draft.subList(from, to)) {
				body.addChild(text(line.isEmpty() ? " " : line, false));
			}

			if (this.draft.size() > DRAFT_LINES) {
				LinearLayout scroll = LinearLayout.horizontal().spacing(2);

				scroll.addChild(Button.builder(Component.literal("▲"), button -> {
					this.draftOffset = Math.max(0, this.draftOffset - DRAFT_LINES);
					this.rebuildWidgets();
				})
					.width(40)
					.build());

				scroll.addChild(text("Zeile " + (from + 1) + " bis " + to + " von "
						+ this.draft.size(), false));

				scroll.addChild(Button.builder(Component.literal("▼"), button -> {
					this.draftOffset = Math.min(Math.max(0, this.draft.size() - DRAFT_LINES),
							this.draftOffset + DRAFT_LINES);
					this.rebuildWidgets();
				})
					.width(40)
					.build());

				scroll.arrangeElements();
				body.addChild(scroll);
			}
		}
	}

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
		this.rebuildWidgets();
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

	/** The page with the actions of the administrator. */
	private void addActions(LinearLayout body) {
		body.addChild(text("Pruefung", true));
		body.addChild(Button.builder(Component.literal("Pruefung erneut starten"),
				button -> SecureClientAdditionsClient.requestRecheck())
				.width(220)
				.build());
		body.addChild(Button.builder(Component.literal("Konfiguration neu laden"),
				button -> SecureClientAdditionsClient.requestRefresh())
				.width(220)
				.build());
		body.addChild(Button.builder(Component.literal("Spiel neu starten"),
				button -> ScResetter.restart(this.minecraft))
				.width(220)
				.build());

		body.addChild(text("Gesperrte Dateien", true));
		List<Path> blocked = this.data.blockedFiles();

		if (blocked.isEmpty()) {
			body.addChild(text("Es ist keine Datei gesperrt.", false));
		}

		for (Path file : blocked) {
			body.addChild(Button.builder(Component.literal(file.getFileName() + "  ->  zurueckholen"),
					button -> {
						Path restored = FileBlocking.restore(file);

						if (restored != null) {
							SecureClientAdditions.LOGGER.info("The blocked file {} was restored", restored);
						}

						this.data = null;
						this.rebuildWidgets();
					})
					.width(220)
					.build());
		}

		body.addChild(text("Server", true));

		if (!this.serverMessage.isBlank()) {
			for (String line : this.serverMessage.split("\n")) {
				body.addChild(text(line, false));
			}
		}

		if (this.selectedPlayer == null) {
			body.addChild(Button.builder(Component.literal("Online-Spieler des Servers anzeigen"),
					button -> {
						SecureClientAdditionsClient.requestOnlinePlayers();
						this.tab = TAB_ACTIONS;
						this.rebuildWidgets();
					})
					.width(260)
					.build());

			for (String player : this.players) {
				body.addChild(Button.builder(Component.literal(player + "  ->  auswaehlen"), button -> {
					this.selectedPlayer = player;
					this.tab = TAB_ACTIONS;
					this.rebuildWidgets();
				})
						.width(220)
						.build());
			}
		} else {
			body.addChild(text("Ausgewaehlt: " + this.selectedPlayer, true));
			body.addChild(Button.builder(Component.literal("Spiel schliessen"), button -> {
				SecureClientAdditionsClient.requestAdminAction("close", this.selectedPlayer);
				this.selectedPlayer = null;
				this.rebuildWidgets();
			})
					.width(220)
					.build());
			body.addChild(Button.builder(Component.literal("ModPack deaktivieren"), button -> {
				SecureClientAdditionsClient.requestAdminAction("deactivate", this.selectedPlayer);
				this.selectedPlayer = null;
				this.rebuildWidgets();
			})
					.width(220)
					.build());
			body.addChild(Button.builder(Component.literal("Informationen anzeigen"), button -> {
				SecureClientAdditionsClient.requestAdminAction("info", this.selectedPlayer);
				this.selectedPlayer = null;
				this.rebuildWidgets();
			})
					.width(220)
					.build());
			body.addChild(Button.builder(CommonComponents.GUI_BACK, button -> {
				this.selectedPlayer = null;
				this.rebuildWidgets();
			})
					.width(220)
					.build());
		}
	}

	/** The page with the test tools of the administrator. */
	private void addTests(LinearLayout body) {
		AdminSettings settings = this.data.settings();

		body.addChild(text("Die Tests des Administrators", true));
		body.addChild(text("Diese Schalter gelten nur fuer diesen Client. Sie aendern nichts am ModPack.", false));

		body.addChild(Button.builder(Component.literal("Pruefungen auch fuer mich ausfuehren: "
				+ (settings.checksForMe() ? "ja" : "nein")), button -> {
			settings.setChecksForMe(!settings.checksForMe());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		})
				.width(280)
				.build());

		body.addChild(Button.builder(Component.literal("Nur melden, nichts sperren: "
				+ (settings.dryRun() ? "ja" : "nein")), button -> {
			settings.setDryRun(!settings.dryRun());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		})
				.width(280)
				.build());

		body.addChild(Button.builder(Component.literal("Blockliste anwenden: "
				+ (settings.applyBlocklist() ? "ja" : "nein")), button -> {
			settings.setApplyBlocklist(!settings.applyBlocklist());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		})
				.width(280)
				.build());

		body.addChild(Button.builder(Component.literal("Meldungen an den Server: "
				+ (settings.reportToServer() ? "ja" : "nein")), button -> {
			settings.setReportToServer(!settings.reportToServer());
			settings.save();
			this.data = null;
			this.rebuildWidgets();
		})
				.width(280)
				.build());

		body.addChild(text("Mods", true));
		body.addChild(text("Ein Klick erlaubt die Mod, ein weiterer sperrt sie, ein dritter nimmt die "
				+ "Handregel wieder zurueck.", false));

		for (InstalledArtefacts.Artefact mod : this.data.mods()) {
			String id = mod.id() == null ? mod.name() : mod.id();
			boolean allowed = settings.isAllowedByHand(id);
			boolean blocked = settings.isBlockedByHand(id);

			String state = allowed ? "erlaubt" : blocked ? "gesperrt" : "normal";

			body.addChild(Button.builder(Component.literal(mod.name() + "  [" + state + "]"), button -> {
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
			})
					.width(280)
					.build());
		}
	}

	/** The footer with the button that closes the menu. */
	protected void addFooter() {
		this.layout.addToFooter(Button.builder(CommonComponents.GUI_BACK, button -> this.onClose())
				.width(200)
				.build());
	}

	protected void repositionElements() {
		this.layout.arrangeElements();
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(null);
		}
	}

	/** A line of text. */
	private MultiLineTextWidget text(String line, boolean centered) {
		return text(Component.literal(line), centered);
	}

	/** A line of text. */
	private MultiLineTextWidget text(Component line, boolean centered) {
		return FocusableTextWidget.builder(line, font, 2)
				.maxWidth(this.width - 40)
				.alwaysShowBorder(false)
				.backgroundFill(FocusableTextWidget.BackgroundFill.NEVER)
				.build()
				.setCentered(centered);
	}

	/** Opens a link in the browser of the player. */
	private void open(String url) {
		try {
			Blaze3D.openUri(URI.create(url));
		} catch (Throwable t) {
			SecureClientAdditions.LOGGER.warn("The link {} could not be opened: {}", url, t.toString());
		}
	}

	/** A list without the given value. */
	private static List<String> without(List<String> values, String value) {
		return values.stream().filter(entry -> !entry.equalsIgnoreCase(value)).toList();
	}

	/** A list with the given value. */
	private static List<String> with(List<String> values, String value) {
		List<String> result = new java.util.ArrayList<>(values);

		if (!result.contains(value)) {
			result.add(value);
		}

		return result;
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
