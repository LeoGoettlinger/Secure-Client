package com.samplecraft.secureclientadditions.client;

import java.util.List;

import com.samplecraft.secureclientadditions.config.ScConfig;
import com.samplecraft.secureclientadditions.config.ScConfigService;

import net.fabricmc.fabric.api.client.screen.v1.Screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * Replaces the "Mehrspieler" button of the main menu with a "Server Spielen" button that connects
 * directly to the server of the mod pack.
 */
public final class ScTitleScreen {
	/** Translation key of the vanilla multiplayer button. */
	public static final String MULTIPLAYER_KEY = "menu.multiplayer";

	private ScTitleScreen() {
	}

	/** Adds the "Server Spielen" button and removes the vanilla multiplayer button. */
	public static void decorate(TitleScreen screen) {
		Minecraft client = Minecraft.getInstance();
		ScConfig.Data config = ScConfigService.get().config();

		List<AbstractWidget> widgets = Screens.getWidgets(screen);
		AbstractWidget multiplayer = findMultiplayerButton(widgets);

		if (multiplayer == null) {
			// The vanilla button does not exist (yet) - the server button is added anyway.
			addServerButton(screen, widgets, client, config);
			return;
		}

		Button serverButton = Button.builder(serverLabel(config), button -> connect(client, config))
				.pos(multiplayer.getX(), multiplayer.getY())
				.size(multiplayer.getWidth(), multiplayer.getHeight())
				.build();

		int index = widgets.indexOf(multiplayer);

		if (index >= 0) {
			widgets.set(index, serverButton);
		} else {
			widgets.add(serverButton);
		}
	}

	private static void addServerButton(TitleScreen screen, List<AbstractWidget> widgets, Minecraft client,
			ScConfig.Data config) {
		int width = 200;
		int height = 20;
		int x = screen.width / 2 - width / 2;
		int y = screen.height / 4 + 48 + 24 * 2;

		Button serverButton = Button.builder(serverLabel(config), button -> connect(client, config))
				.pos(x, y)
				.size(width, height)
				.build();

		widgets.add(serverButton);
	}

	/** The label of the replacement button. */
	public static Component serverLabel(ScConfig.Data config) {
		String label = config.serverLabel();

		if (label == null || label.isBlank()) {
			return Component.literal("Server Spielen");
		}

		return Component.literal(label);
	}

	private static void connect(Minecraft client, ScConfig.Data config) {
		SecureClientAdditionsClient.connectToServer(client, config);
	}

	/**
	 * Finds the vanilla multiplayer button. The button is identified by its translation key, so
	 * that the lookup also works with other languages.
	 */
	private static AbstractWidget findMultiplayerButton(List<AbstractWidget> widgets) {
		for (AbstractWidget widget : widgets) {
			if (widget.getMessage().getContents() instanceof TranslatableContents translatable
					&& MULTIPLAYER_KEY.equals(translatable.getKey())) {
				return widget;
			}
		}

		// Fallback for the case that the translation key changed.
		for (AbstractWidget widget : widgets) {
			if (!(widget instanceof Button)) {
				continue;
			}

			String message = widget.getMessage().getString().toLowerCase(java.util.Locale.ROOT);

			if (message.contains("multiplayer") || message.contains("mehrspieler")) {
				return widget;
			}
		}

		return null;
	}
}
