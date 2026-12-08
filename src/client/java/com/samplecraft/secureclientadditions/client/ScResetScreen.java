package com.samplecraft.secureclientadditions.client;

import java.util.List;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Screen that is shown while the client is reset to the allowed state. The game is restarted
 * afterwards.
 */
public class ScResetScreen extends Screen {
	private final List<ArtefactChecker.Violation> violations;
	private final boolean blocked;
	private HeaderAndFooterLayout layout;

	public ScResetScreen(List<ArtefactChecker.Violation> violations) {
		this(violations, false);
	}

	/**
	 * Creates the screen.
	 *
	 * @param violations the violations that were found
	 * @param blocked whether the game must not be played on. A not allowed file that could not
	 *     be removed would keep running, so the player must not be able to simply close the
	 *     screen and play with it.
	 */
	public ScResetScreen(List<ArtefactChecker.Violation> violations, boolean blocked) {
		super(Component.literal("Secure Client"));
		this.violations = violations;
		this.blocked = blocked;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return !this.blocked;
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

		body.addChild(FocusableTextWidget.builder(
				Component.literal(this.blocked
						? "Das Spiel wurde gestoppt, weil eine nicht erlaubte Datei oder eine "
								+ "Injektion gefunden wurde, die nicht entfernt werden kann. Bitte die "
								+ "Datei aus dem mods-Ordner entfernen und die Startargumente des "
								+ "Launchers pruefen (z. B. -javaagent), danach das Spiel erneut starten."
						: "Nicht erlaubte Dateien wurden entfernt. Das Spiel wird neu gestartet ..."),
				font, 2)
				.maxWidth(this.width - 40)
				.alwaysShowBorder(false)
				.backgroundFill(FocusableTextWidget.BackgroundFill.NEVER)
				.build()
				.setCentered(true));

		for (ArtefactChecker.Violation violation : this.violations) {
			body.addChild(FocusableTextWidget.builder(Component.literal("- " + violation), font, 2)
					.maxWidth(this.width - 40)
					.alwaysShowBorder(false)
					.backgroundFill(FocusableTextWidget.BackgroundFill.NEVER)
					.build()
					.setCentered(false));
		}

		body.arrangeElements();
		this.layout.addToContents(body);
	}

	protected void addFooter() {
		if (this.blocked) {
			// There is no way back into the game - a not allowed file would keep running.
			return;
		}

		this.layout.addToFooter(Button.builder(CommonComponents.GUI_BACK, button -> this.onClose())
				.width(200)
				.build());
	}

	protected void repositionElements() {
		this.layout.arrangeElements();
	}

}
