package com.samplecraft.secureclientadditions;

/**
 * Who owns an installed file.
 *
 * <p>The ownership decides what the mod is allowed to do with a file. Only files that belong
 * to the mod pack itself - to the secure client additions or to a mod pack that the
 * administrator put together - may be maintained by the mod. Everything that belongs to the
 * launcher of the player or to the player himself is never touched: it is not deleted, not
 * replaced, not restored and not blocked.</p>
 *
 * <p>The ownership is read from the path of the file and from the launcher of the player:</p>
 *
 * <ul>
 *   <li>{@link #SECURE_CLIENT} - the file lies in the cache of the mod or is the mod itself.</li>
 *   <li>{@link #LAUNCHER} - the file comes from the launcher: the mod cache of the launcher, the
 *       folder the launcher gave the loader with {@code fabric.modsFolder} or the list of mods
 *       the launcher handed to the loader with {@code fabric.addMods}.</li>
 *   <li>{@link #PLAYER} - the file lies in the game directory: a mod, a resource pack or a shader
 *       that the player or the launcher put there.</li>
 *   <li>{@link #INSTALLATION} - the file lies outside of the game: the java runtime, the
 *       libraries of the loader, an injected agent of the system.</li>
 * </ul>
 */
public enum ArtefactOwner {
	/** The file belongs to the mod pack and may be maintained by the mod. */
	SECURE_CLIENT("Secure Client"),
	/** The file belongs to the launcher of the player and is never touched. */
	LAUNCHER("Launcher"),
	/** The file belongs to the player and may be blocked, but never deleted. */
	PLAYER("Spieler"),
	/** The file belongs to the installation and is never touched. */
	INSTALLATION("Installation");

	private final String label;

	ArtefactOwner(String label) {
		this.label = label;
	}

	/** The name of the owner that is shown to the player. */
	public String label() {
		return this.label;
	}
}
