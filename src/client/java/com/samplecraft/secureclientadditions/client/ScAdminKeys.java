package com.samplecraft.secureclientadditions.client;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.minecraft.client.Minecraft;

import org.lwjgl.glfw.GLFW;

/**
 * The key that opens the admin menu.
 *
 * <p>The minus key is used: it is not used by the game itself, so it can be pressed in
 * every situation. The key is read directly from the window of the game, so that the menu
 * can be opened without a binding in the options of the game.</p>
 */
public final class ScAdminKeys {
	/** The key that opens the menu. */
	public static final int KEY = GLFW.GLFW_KEY_MINUS;

	/** Whether the key was pressed the last time it was looked at. */
	private static boolean pressed;

	private ScAdminKeys() {
	}

	/**
	 * Opens the menu when the key is pressed.
	 *
	 * @param client the client
	 */
	public static void tick(Minecraft client) {
		if (client == null) {
			return;
		}

		if (client.gui != null && client.gui.screen() != null) {
			// A screen is open - the key belongs to the screen and not to the menu.
			pressed = false;
			return;
		}

		boolean down;

		try {
			long window = client.getWindow().getWindow();
			down = GLFW.glfwGetKey(window, KEY) == GLFW.GLFW_PRESS;
		} catch (Throwable t) {
			pressed = false;
			return;
		}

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
