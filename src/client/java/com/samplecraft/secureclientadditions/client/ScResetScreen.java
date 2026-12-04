package com.samplecraft.secureclientadditions.client;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	private HeaderAndFooterLayout layout;

	public ScResetScreen(List<ArtefactChecker.Violation> violations) {
		super(Component.literal("Secure Client"));
		this.violations = violations;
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
				Component.literal("Nicht erlaubte Dateien wurden entfernt. Das Spiel wird neu gestartet ..."),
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
		this.layout.addToFooter(Button.builder(CommonComponents.GUI_BACK, button -> this.onClose())
				.width(200)
				.build());
	}

	protected void repositionElements() {
		this.layout.arrangeElements();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractBackground(graphics, mouseX, mouseY, delta);
	}
}
