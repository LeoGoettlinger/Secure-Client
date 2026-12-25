package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.samplecraft.secureclientadditions.config.ScConfig;

/**
 * Tests the comparison of the loaded mods with the allow list.
 *
 * <p>The comparison is what the administrator of the mod pack sees in the menu: does the
 * mod pack that is loaded right now fit to the allow list? A comparison that is wrong
 * either hides a mod that does not belong to the pack or reports one that does.</p>
 */
class ModPackCompareTest {
	@Test
	void anEmptyListFitsToAnEmptyAllowList() {
		ModPackCompare.Report report = ModPackCompare.compare(List.of(), List.of(), List.of());

		assertTrue(report.matches(), "ohne Mods passt alles");
		assertEquals(0, report.loaded());
	}

	@Test
	void aModThatIsNamedFits() {
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("sodium", "Sodium", "0.6.0", "a".repeat(64))),
				List.of(entry("Sodium", "sodium", null, null)),
				List.of());

		assertTrue(report.matches(), "die Mod ist in der Allowlist");
		assertEquals(ModPackCompare.State.ALLOWED, report.findings().get(0).state());
		assertEquals(1, report.covered());
	}

	@Test
	void aModThatIsNotNamedIsADeviation() {
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("createfly", "Create Fly", "0.9", "b".repeat(64))),
				List.of(entry("Sodium", "sodium", null, null)),
				List.of());

		assertFalse(report.matches(), "eine fremde Mod passt nicht");
		assertEquals(1, report.deviations().size());
		assertEquals(ModPackCompare.State.NOT_ALLOWED, report.findings().get(0).state());
	}

	@Test
	void aDifferentHashIsADeviation() {
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("waypoints", "Waypoints", "1.2.3", "c".repeat(64))),
				List.of(entry("Waypoints", "waypoints", "1.2.3", "d".repeat(64))),
				List.of());

		assertFalse(report.matches(), "ein anderer SHA-256 passt nicht");
		assertEquals(ModPackCompare.State.HASH_MISMATCH, report.findings().get(0).state());
	}

	@Test
	void aDifferentVersionIsADeviation() {
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("waypoints", "Waypoints", "1.2.4", "c".repeat(64))),
				List.of(entry("Waypoints", "waypoints", "1.2.3", "c".repeat(64))),
				List.of());

		assertFalse(report.matches(), "eine andere Version passt nicht");
		assertEquals(ModPackCompare.State.VERSION_MISMATCH, report.findings().get(0).state());
	}

	@Test
	void theModItselfIsAlwaysAllowed() {
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("secureclientadditions", "Secure Client Additions", "1.1.6", "e".repeat(64))),
				List.of(),
				List.of());

		assertTrue(report.matches(), "die Mod selbst ist immer erlaubt");
		assertEquals(ModPackCompare.State.ALWAYS_ALLOWED, report.findings().get(0).state());
	}

	@Test
	void theModsOfTheLoaderAreAlwaysAllowed() {
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("fabric-api", "Fabric API", "0.100.0", "f".repeat(64))),
				List.of(),
				List.of());

		assertTrue(report.matches(), "die Mods des Loaders sind immer erlaubt");
	}

	@Test
	void theGameItselfIsAllowedOutsideOfTheModsFolder() {
		ModPackCompare.LoadedMod minecraft = new ModPackCompare.LoadedMod("minecraft", "Minecraft",
				"26.3", "", "minecraft.jar", false, false, ArtefactOwner.INSTALLATION);

		ModPackCompare.Report report = ModPackCompare.compare(List.of(minecraft), List.of(),
				List.of());

		assertTrue(report.matches(), "das Spiel selbst wird nicht geprueft");
	}

	@Test
	void theGameItselfIsCheckedInTheModsFolder() {
		// Eine Datei im Mods-Ordner gehoert dem Spieler - auch wenn sie sich
		// "minecraft" nennt.
		ModPackCompare.LoadedMod minecraft = new ModPackCompare.LoadedMod("minecraft", "Minecraft",
				"26.3", "", "minecraft.jar", false, true, ArtefactOwner.PLAYER);

		ModPackCompare.Report report = ModPackCompare.compare(List.of(minecraft), List.of(),
				List.of());

		assertFalse(report.matches(), "eine Datei im Mods-Ordner wird geprueft");
	}

	@Test
	void aBlockedNameIsADeviation() {
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("doomsday", "Doomsday Client", "1.0", "a".repeat(64))),
				List.of(entry("Doomsday Client", "doomsday", null, null)),
				List.of("doomsday"));

		assertFalse(report.matches(), "eine gesperrte Mod passt nicht");
		assertEquals(ModPackCompare.State.BLOCKED, report.findings().get(0).state());
	}

	@Test
	void theModsOfTheLauncherAreComparedToo() {
		// Die Mods des Launchers werden vom Client nie gesperrt - der Administrator
		// soll sie aber sehen, wenn seine Allowlist sie nicht nennt.
		ModPackCompare.LoadedMod entityculling = new ModPackCompare.LoadedMod("entityculling",
				"EntityCulling", "1.0", "a".repeat(64), "entityculling.jar", true, false,
				ArtefactOwner.LAUNCHER);

		ModPackCompare.Report report = ModPackCompare.compare(List.of(entityculling), List.of(),
				List.of());

		assertFalse(report.matches(), "eine Mod des Launchers, die nicht in der Allowlist steht, "
				+ "wird gezeigt");
		assertEquals(ModPackCompare.State.NOT_ALLOWED, report.findings().get(0).state());
	}

	@Test
	void theEntriesThatAreNotLoadedAreNamed() {
		// Die beiden Nightly-Packs sind Alternativen zum Produktionspack: sie stehen
		// in der Allowlist, werden aber nicht geladen.
		ModPackCompare.Report report = ModPackCompare.compare(
				List.of(mod("sodium", "Sodium", "0.6.0", "a".repeat(64))),
				List.of(
						entry("Sodium", "sodium", null, null),
						entry("nrc-mini", "nrc-mini", null, null),
						entry("nrc-standalone", "nrc-standalone", null, null)),
				List.of());

		assertTrue(report.matches(), "die nicht geladenen Eintraege sind kein Fehler");
		assertEquals(List.of("nrc-mini", "nrc-standalone"), report.notLoaded());
	}

	@Test
	void theEntryIsFoundByTheNameOfTheFile() {
		// Die Datei heisst "sodium-0.6.0.jar" und die Allowlist nennt nur den
		// Dateinamen - weder die Mod-ID noch der Anzeigename stehen drin.
		ModPackCompare.LoadedMod sodium = new ModPackCompare.LoadedMod("sodium", "Sodium",
				"0.6.0", "a".repeat(64), "sodium-0.6.0.jar", false, true, ArtefactOwner.PLAYER);

		ModPackCompare.Report report = ModPackCompare.compare(List.of(sodium),
				List.of(entry("sodium-0.6.0", null, null, null)), List.of());

		assertTrue(report.matches(), "die Mod wird ueber den Dateinamen gefunden");
		assertEquals(List.of(), report.notLoaded());
	}

	@Test
	void aJarThatIsNotLoadedIsNoFinding() {
		// Eine JAR in der Instanz, die der Loader nicht geladen hat, laeuft nicht
		// im Spiel - die Pruefung meldet sie nicht als Abweichung. Der Entwurf
		// der Allowlist nimmt sie trotzdem auf (siehe AllowlistWriterTest).
		ModPackCompare.LoadedMod asleep = new ModPackCompare.LoadedMod("sleepy", "Sleepy",
				"1.0", "a".repeat(64), "sleepy.jar", false, true,
				ArtefactOwner.PLAYER, false);

		ModPackCompare.Report report = ModPackCompare.compare(List.of(asleep), List.of(),
				List.of());

		assertTrue(report.matches(), "eine nicht geladene JAR ist keine Abweichung");
		assertEquals(0, report.loaded(), "geladen ist nur, was laeuft");
	}

	@Test
	void aJarThatIsNotLoadedDoesNotCountAsLoaded() {
		// Der Eintrag der Allowlist, zu dem nur die nicht geladene JAR gehoert,
		// steht weiterhin unter "nicht geladen" - die JAR macht ihn nicht zum
		// laufenden Teil des Spiels.
		ModPackCompare.LoadedMod asleep = new ModPackCompare.LoadedMod("sleepy", "Sleepy",
				"1.0", "a".repeat(64), "sleepy.jar", false, true,
				ArtefactOwner.PLAYER, false);

		ModPackCompare.Report report = ModPackCompare.compare(List.of(asleep),
				List.of(entry("Sleepy", "sleepy", null, null)), List.of());

		assertEquals(List.of("Sleepy"), report.notLoaded());
	}

	/** A mod that is loaded. */
	private static ModPackCompare.LoadedMod mod(String id, String name, String version, String hash) {
		return new ModPackCompare.LoadedMod(id, name, version, hash, id + ".jar", false, true,
				ArtefactOwner.PLAYER);
	}

	/** An entry of the allow list. */
	private static ScConfig.AllowedEntry entry(String name, String id, String version, String hash) {
		return new ScConfig.AllowedEntry(name, id, null, hash, version, null, null, null, "launcher");
	}
}
