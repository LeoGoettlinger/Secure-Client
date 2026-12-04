package com.samplecraft.secureclientadditions.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Screen that shows the information the server sends with the {@code /sc info} command.
 */
public class ScInfoScreen extends Screen {
	private final String message;
	private HeaderAndFooterLayout layout;

	public ScInfoScreen(String title, String message) {
		super(Component.literal(title == null || title.isBlank() ? "Secure Client" : title));
		this.message = message == null ? "" : message;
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

		for (String line : this.message.split("\n")) {
			body.addChild(FocusableTextWidget.builder(Component.literal(line), font, 2)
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

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.gui.setScreen(null);
		}
	}
}
