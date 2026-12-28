package com.samplecraft.secureclientadditions.client;

import java.util.List;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Screen that tells the player what is wrong with his game and how he changes it.
 *
 * <p>Two places use it:</p>
 *
 * <ul>
 *   <li><strong>At the start of the game</strong> ({@link Mode#STARTUP}): it is shown once on
 *       the title screen, and it can be closed - the player goes back to the main menu and
 *       can play singleplayer. The block only applies to joining a server.</li>
 *   <li><strong>When he joins a server</strong> ({@link Mode#JOIN}): the connection is not
 *       made while the check is not clean. The player fixes his game - a resource pack is
 *       activated or deactivated right here - and presses "Erneut pruefen", which runs the
 *       check again and either shows the remaining problems or connects.</li>
 * </ul>
 *
 * <p>Nothing on this screen changes a file. The mod never deletes, renames or downloads
 * anything - the player does that himself.</p>
 */
public class ScProblemScreen extends Screen {
	/** Where the screen appears. */
	public enum Mode {
		/** At the start of the game, on the title screen - closable, singleplayer stays open. */
		STARTUP,

		/** Instead of joining a server - the join is blocked until the check is clean. */
		JOIN
	}

	private List<ArtefactChecker.Violation> violations;
	private final Mode mode;
	private final Screen back;
	private final Runnable onClean;
	private HeaderAndFooterLayout layout;

	/**
	 * Creates the screen.
	 *
	 * @param violations what the check found
	 * @param mode where the screen appears
	 * @param back the screen to return to when it is closed
	 * @param onClean what runs when "Erneut pruefen" finds nothing any more (the join) -
	 *     {@code null} at the start of the game
	 */
	public ScProblemScreen(List<ArtefactChecker.Violation> violations, Mode mode, Screen back,
			Runnable onClean) {
		super(Component.literal("Secure Client"));
		this.violations = violations == null ? List.of() : violations;
		this.mode = mode;
		this.back = back;
		this.onClean = onClean;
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
		this.addContents();
		this.addFooter();
		this.layout.visitWidgets(this::addRenderableWidget);
		this.repositionElements();
	}

	protected void addTitle() {
		this.layout.addTitleHeader(this.title, this.font);
	}

	protected void addContents() {
		LinearLayout body = LinearLayout.vertical().spacing(2);

		String head = this.mode == Mode.JOIN
				? "Dein Spiel passt nicht zur Allowlist des ModPacks - deshalb kannst du "
						+ "diesem Server gerade nicht beitreten. Aendere die Dateien unten "
						+ "und druecke dann auf \"Erneut pruefen\"."
				: "Einige Dateien deines Spiels passen nicht zur Allowlist des ModPacks. "
						+ "Du kannst weiterspielen - auf einem Server kannst du aber erst "
						+ "beitreten, wenn alles passt. Unten steht, was zu aendern ist.";

		body.addChild(text(head,
				true));

		for (ArtefactChecker.Violation violation : this.violations) {
			body.addChild(text("- " + violation.kind().label() + " \"" + displayName(violation)
					+ "\": " + violation.reason() + " - " + violation.fix(), false));
		}

		body.arrangeElements();
		this.layout.addToContents(body);
	}

	/** One text block of the screen. */
	private MultiLineTextWidget text(String content, boolean centered) {
		return FocusableTextWidget.builder(Component.literal(content), font, 2)
				.maxWidth(this.width - 40)
				.alwaysShowBorder(false)
				.backgroundFill(FocusableTextWidget.BackgroundFill.NEVER)
				.build()
				.setCentered(centered);
	}

	/** The name of a violation, for the player: the name of the file, then the id. */
	private static String displayName(ArtefactChecker.Violation violation) {
		if (violation.name() != null && !violation.name().isBlank()) {
			return violation.name();
		}

		if (violation.id() != null && !violation.id().isBlank()) {
			return violation.id();
		}

		return violation.file() == null ? "" : violation.file().getFileName().toString();
	}

	protected void addFooter() {
		// "Erneut pruefen" - the player changed something (a resource pack is
		// activated or deactivated right in the game) and wants to know at once
		// whether he may join now, instead of restarting the game.
		this.layout.addToFooter(Button.builder(Component.literal("Erneut pruefen"), button -> recheck())
				.width(200)
				.build());

		this.layout.addToFooter(Button.builder(CommonComponents.GUI_BACK, button -> this.onClose())
				.width(200)
				.build());
	}

	/** Runs the check again and either connects or shows what is left. */
	private void recheck() {
		if (this.minecraft == null) {
			return;
		}

		// Der Bildschirm bleibt, waehrend die Pruefung laeuft - sie hasht die
		// Dateien und braucht einen Moment. Das Ergebnis kommt zurueck auf
		// den Client-Thread.
		SecureClientAdditionsClient.checkNow(this.minecraft, this::applyRecheck);
	}

	/** Applies the result of "Erneut pruefen". */
	private void applyRecheck(ArtefactChecker.Result result) {
		if (result == null || result.isClean()) {
			// Alles passt - beim Beitreten geht es weiter zum Server, am
			// Hauptmenue zurueck in das Menue, aus dem der Spieler kam.
			if (this.onClean != null) {
				this.onClean.run();
			} else {
				this.onClose();
			}

			return;
		}

		this.violations = result.violations();
		this.rebuildWidgets();
	}

	@Override
	public void onClose() {
		// Zurueck in das Menue, aus dem der Spieler kam (das Hauptmenue, oder
		// der Bildschirm, von dem aus er beitreten wollte). Der Beitritt
		// wurde nicht ausgefuehrt - das ist der ganze Zweck dieser Sperre.
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(this.back);
		}
	}

	protected void repositionElements() {
		this.layout.arrangeElements();
	}
}
