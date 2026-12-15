package com.samplecraft.secureclientadditions;

/**
 * What the mod does with an installed file that does not fit the allow list.
 *
 * <p>The mod never deletes a file of the player. A file that is not allowed is blocked: it is
 * renamed to {@code <name>.disabled} and is therefore not loaded the next time the game
 * starts. The file itself stays on the disk - the player can see it, can move it back and can
 * put it into the allow list.</p>
 */
public enum ArtefactAction {
	/** Nothing happens at all - the file is exactly as it should be. */
	NONE("nichts"),

	/** The file is reported: to the log, to the player and to the server. */
	REPORT("gemeldet"),

	/** The file belongs to the mod pack and is downloaded again from the mod pack repository. */
	REPAIR("wiederhergestellt"),

	/** The file is blocked: it is renamed and is not loaded the next time the game starts. */
	BLOCK("gesperrt");

	private final String label;

	ArtefactAction(String label) {
		this.label = label;
	}

	/** The name of the action that is shown to the player. */
	public String label() {
		return this.label;
	}

	/** Whether the action changes something on the disk. */
	public boolean changesFiles() {
		return this == REPAIR || this == BLOCK;
	}
}
