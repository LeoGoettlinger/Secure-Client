package com.samplecraft.secureclientadditions.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Tests the helpers of the reset.
 *
 * <p>Both are used when the game is started again: the command line of the running game is
 * split into its parts, and the file that is installed is checked with its hash.</p>
 */
class ScResetterTest {
	@Test
	void aSimpleCommandLineIsSplit() {
		assertArrayEquals(new String[] {"java", "-jar", "minecraft.jar"},
				ScResetter.splitCommand("java -jar minecraft.jar"));
	}

	@Test
	void aPathWithASpaceStaysTogether() {
		// The profile of the official launcher has a space in its name. Without the
		// Anfuehrungszeichen wuerde der Pfad zerrissen und das Spiel nicht starten.
		assertArrayEquals(new String[] {"java", "-Dfabric.modsFolder=/home/player/Fabric 26.3/mods"},
				ScResetter.splitCommand("java \"-Dfabric.modsFolder=/home/player/Fabric 26.3/mods\""));
	}

	@Test
	void anEmptyCommandLineGivesNothing() {
		assertEquals(0, ScResetter.splitCommand("").length);
		assertEquals(0, ScResetter.splitCommand("   ").length);
	}

	@Test
	void severalSpacesAreOneSeparator() {
		assertArrayEquals(new String[] {"java", "-jar", "minecraft.jar"},
				ScResetter.splitCommand("java   -jar    minecraft.jar"));
	}

	@Test
	void anEmptyPartIsDropped() {
		// Zwei Anfuehrungszeichen hintereinander ergeben ein leeres Argument. Ein leeres
		// Argument wird nicht weitergegeben - ein Argument ohne Inhalt waere fuer das
		// Spiel sinnlos.
		assertArrayEquals(new String[] {"java", "-jar"},
				ScResetter.splitCommand("java \"\" -jar"));
	}

	@Test
	void theHashOfAFileIsTheKnownOne() {
		// Der Hash von "abc" ist in der Norm festgeschrieben.
		assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
				ScResetter.hash("abc".getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void differentContentHasADifferentHash() {
		String first = ScResetter.hash("abc".getBytes(StandardCharsets.UTF_8));
		String second = ScResetter.hash("abd".getBytes(StandardCharsets.UTF_8));

		assertTrue(!first.equals(second));
		assertEquals(64, first.length(), "The hash is not a SHA-256");
	}

	@Test
	void anEmptyFileHasTheKnownHash() {
		assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
				ScResetter.hash(new byte[0]));
	}
}
