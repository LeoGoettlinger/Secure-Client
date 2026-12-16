package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * Tests the folder the loader takes its mods from.
 *
 * <p>This is the folder a launcher hands to the loader with {@code fabric.modsFolder}. The
 * official NoRisk launcher does that: the mods of a profile lie in a folder of its own and
 * not in {@code <gameDir>/mods}. A mod that looks in the wrong folder either leaves a hack
 * client in the game or - in the case of the mod itself - locks itself out of its own
 * update.</p>
 */
class ModsFolderTest {
	@Test
	void withoutPropertyTheGameDirectoryIsUsed() {
		Path game = Path.of("/home/player/.minecraft");

		assertEquals(Path.of("/home/player/.minecraft/mods"), ModsFolder.resolve(null, game));
	}

	@Test
	void anEmptyPropertyIsIgnored() {
		Path game = Path.of("/home/player/.minecraft");

		assertEquals(Path.of("/home/player/.minecraft/mods"), ModsFolder.resolve("", game));
		assertEquals(Path.of("/home/player/.minecraft/mods"), ModsFolder.resolve("   ", game));
	}

	@Test
	void thePropertyOfTheLoaderWins() {
		// The layout of the official NoRisk launcher: the mods of a profile lie in a
		// folder of their own, the game directory is somewhere else entirely.
		Path game = Path.of("/home/player/.minecraft");
		Path launcher = Path.of("/home/player/AppData/Roaming/norisk/NoRiskClientV3/data"
				+ "/profiles/Fabric 26.3/mods/nrc-26.3-fabric");

		assertEquals(launcher, ModsFolder.resolve(launcher.toString(), game));
	}

	@Test
	void aRelativePropertyIsMadeAbsolute() {
		Path game = Path.of("/home/player/.minecraft");

		Path result = ModsFolder.resolve("mods/nrc-26.3-fabric", game);

		assertTrue(result.isAbsolute(), "the folder must be absolute: " + result);
		assertEquals(Path.of("mods/nrc-26.3-fabric").toAbsolutePath().normalize(), result);
	}

	@Test
	void aFolderWithASpaceIsKept() {
		// The launcher uses the name of the profile as a folder - "Fabric 26.3" has a
		// space in it. The path must not be cut in two.
		Path launcher = Path.of("/home/player/profiles/Fabric 26.3/mods/nrc-26.3-fabric");

		Path result = ModsFolder.resolve(launcher.toString(), Path.of("/home/player/.minecraft"));

		assertEquals(launcher, result);
		assertEquals("Fabric 26.3", result.getParent().getParent().getFileName().toString());
	}

	@Test
	void aBrokenPropertyFallsBackToTheGameDirectory() {
		Path game = Path.of("/home/player/.minecraft");

		// A null byte cannot be part of a path.
		Path result = ModsFolder.resolve("bad\0path", game);

		assertEquals(Path.of("/home/player/.minecraft/mods"), result);
	}

	@Test
	void aModInTheFolderIsRecognised() {
		Path folder = Path.of("/home/player/profiles/Fabric 26.3/mods/nrc-26.3-fabric");
		Path mod = folder.resolve("secure-client-additions-1.1.4.jar");

		assertTrue(ModsFolder.liesIn(mod, folder));
	}

	@Test
	void aModOutsideTheFolderIsNotRecognised() {
		Path folder = Path.of("/home/player/profiles/Fabric 26.3/mods/nrc-26.3-fabric");

		// The wrong folder: this is where the mod looked before the fix. With the wrong
		// folder the mod would have locked itself out of its own update.
		Path wrong = Path.of("/home/player/.minecraft/mods/secure-client-additions-1.1.4.jar");

		assertFalse(ModsFolder.liesIn(wrong, folder));
	}

	@Test
	void aFolderWithASimilarNameIsNotTheFolder() {
		// "mods-2" starts with "mods" as a text, but it is a different folder.
		Path folder = Path.of("/home/player/.minecraft/mods");
		Path other = Path.of("/home/player/.minecraft/mods-2/hack-client.jar");

		assertFalse(ModsFolder.liesIn(other, folder));
	}

	@Test
	void nothingIsRecognisedWhenNothingIsKnown() {
		assertFalse(ModsFolder.liesIn(null, Path.of("/home/player/.minecraft/mods")));
		assertFalse(ModsFolder.liesIn(Path.of("/home/player/.minecraft/mods/x.jar"), null));
	}

	@Test
	void theForgePropertyIsUsedWhenTheFabricOneIsNotSet() {
		// The official launcher sets "nrc.modsFolder" for Forge and NeoForge and
		// "fabric.modsFolder" for Fabric. On Forge only the first one is set.
		Path game = Path.of("/home/player/.minecraft");
		Path launcher = Path.of("/home/player/.minecraft/mods/nrc-1.20.1-forge");

		assertEquals(launcher, ModsFolder.resolve(null, launcher.toString(), game));
	}

	@Test
	void theFabricPropertyWinsWhenBothAreSet() {
		// The launcher sets only one of them. If both are set, the Fabric one is the one
		// the running loader reads.
		Path game = Path.of("/home/player/.minecraft");
		Path fabric = Path.of("/home/player/.minecraft/mods/nrc-26.3-fabric");
		Path forge = Path.of("/home/player/.minecraft/mods/nrc-1.20.1-forge");

		assertEquals(fabric, ModsFolder.resolve(fabric.toString(), forge.toString(), game));
	}

	@Test
	void withoutBothPropertiesTheGameDirectoryIsUsed() {
		Path game = Path.of("/home/player/.minecraft");

		assertEquals(Path.of("/home/player/.minecraft/mods"),
				ModsFolder.resolve(null, null, game));
		assertEquals(Path.of("/home/player/.minecraft/mods"),
				ModsFolder.resolve("", "   ", game));
	}
}
