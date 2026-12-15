package com.samplecraft.secureclientadditions.client;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;

import com.samplecraft.secureclientadditions.FileBlocking;
import com.samplecraft.secureclientadditions.SecureClientAdditions;
import com.samplecraft.secureclientadditions.config.AdminSettings;

import com.mojang.blaze3d.Blaze3D;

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
 * <p>The settings of the menu are the settings of the administrator of this client. They
 * live in their own file and do not change the settings of the mod pack.</p>
 */
public class ScAdminScreen extends Screen {
	/** The pages of the menu. */
	private static final String[] TABS = { "Übersicht", "Daten", "Links", "Aktionen", "Tests" };

	private int tab;
	private String selectedPlayer;
	private List<String> players = List.of();
	private String serverMessage = "";
	private ScAdminData data;
	private HeaderAndFooterLayout layout;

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
			case 1 -> addData(body);
			case 2 -> addLinks(body);
			case 3 -> addActions(body);
			case 4 -> addTests(body);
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
						this.tab = 3;
						this.rebuildWidgets();
					})
					.width(260)
					.build());

			for (String player : this.players) {
				body.addChild(Button.builder(Component.literal(player + "  ->  auswaehlen"), button -> {
					this.selectedPlayer = player;
					this.tab = 3;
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
		return FocusableTextWidget.builder(Component.literal(line), font, 2)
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
		this.tab = 3;
		this.data = null;
		this.rebuildWidgets();
	}
}
