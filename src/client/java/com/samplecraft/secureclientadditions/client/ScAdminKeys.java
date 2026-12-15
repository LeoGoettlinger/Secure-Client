package com.samplecraft.secureclientadditions.client;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import org.lwjgl.sdl.SDLScancode;

/**
 * The key that opens the admin menu.
 *
 * <p>The minus key is used: it is not used by the game itself, so it can be pressed in
 * every situation. The key is a normal key binding of the client, so the player can
 * change it in the options of the game - but the menu does not need a binding to
 * work, it always reacts to the minus key as well.</p>
 */
public final class ScAdminKeys {
	/**
	 * The key that opens the menu.
	 *
	 * <p>The key is registered when the client starts. It cannot be registered later:
	 * the game only accepts new key bindings before it builds its options.</p>
	 */
	private static KeyMapping key;

	/** Whether the key was pressed the last time it was looked at. */
	private static boolean pressed;

	private ScAdminKeys() {
	}

	/**
	 * Registers the key that opens the menu.
	 *
	 * <p>This has to happen while the client starts and not later - the game only
	 * accepts new key bindings before it builds its options.</p>
	 */
	public static void register() {
		if (key != null) {
			return;
		}

		key = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.secureclientadditions.admin",
						InputConstants.Type.KEYBOARD, SDLScancode.SDL_SCANCODE_MINUS,
						KeyMapping.Category.MISC));
	}

	/**
	 * Opens the menu when the key is pressed.
	 *
	 * @param client the client
	 */
	public static void tick(Minecraft client) {
		if (client == null || key == null) {
			return;
		}

		if (client.gui != null && client.gui.screen() != null) {
			// A screen is open - the key belongs to the screen and not to the menu.
			pressed = false;
			return;
		}

		boolean down = key.isDown();

		if (down && !pressed) {
			open(client);
		}

		pressed = down;
	}

	/** Opens the admin menu. */
	private static void open(Minecraft client) {
		SecureClientAdditions.LOGGER.info("The admin menu is opened");

		client.execute(() -> client.gui.setScreen(new ScAdminScreen()));
	}
}
