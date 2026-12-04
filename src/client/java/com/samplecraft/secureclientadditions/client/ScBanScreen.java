package com.samplecraft.secureclientadditions.client;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Screen that is shown when the player is banned or the usage of the client is deactivated. The
 * screen shows the reason and the duration of the deactivation.
 */
public class ScBanScreen extends Screen {
	private final String mode;
	private final String reason;
	private final String duration;
	private final boolean permanent;

	private HeaderAndFooterLayout layout;

	public ScBanScreen(String mode, String reason, String duration, boolean permanent) {
		super(title(mode));
		this.mode = mode;
		this.reason = reason == null || reason.isBlank() ? "Kein Grund angegeben." : reason;
		this.duration = duration == null || duration.isBlank() ? "permanent" : duration;
		this.permanent = permanent;
	}

	private static Component title(String mode) {
		if ("ban".equalsIgnoreCase(mode)) {
			return Component.literal("Gesperrt");
		}

		if ("closed".equalsIgnoreCase(mode)) {
			return Component.literal("Spiel geschlossen");
		}

		return Component.literal("Deaktiviert");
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
		LinearLayout body = LinearLayout.vertical().spacing(6);
		body.defaultCellSetting().alignHorizontallyCenter();

		body.addChild(FocusableTextWidget.builder(Component.literal("Grund: " + this.reason), font, 3)
				.maxWidth(this.width - 40)
				.alwaysShowBorder(false)
				.backgroundFill(FocusableTextWidget.BackgroundFill.NEVER)
				.build()
				.setCentered(true));

		body.addChild(FocusableTextWidget.builder(Component.literal("Dauer: " + this.duration), font, 3)
				.maxWidth(this.width - 40)
				.alwaysShowBorder(false)
				.backgroundFill(FocusableTextWidget.BackgroundFill.NEVER)
				.build()
				.setCentered(true));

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
		SecureClientAdditions.LOGGER.info("Ban screen closed");

		if (this.minecraft != null) {
			this.minecraft.stop();
		}
	}

	/** The mode of the deactivation, for example {@code ban} or {@code deactivation}. */
	public String mode() {
		return this.mode;
	}

	/** The reason of the deactivation. */
	public String reason() {
		return this.reason;
	}

	/** The duration of the deactivation. */
	public String duration() {
		return this.duration;
	}

	/** Whether the deactivation never expires. */
	public boolean permanent() {
		return this.permanent;
	}
}
