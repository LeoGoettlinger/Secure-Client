package com.samplecraft.secureclientadditions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Tests the detection of injections that are made through the virtual machine.
 *
 * <p>An agent that is started with {@code -javaagent} is only one way to change the running
 * game. The tests make sure that the other ways are found as well - they are the ways a
 * ghost client would use to get into the game.</p>
 */
class JvmInjectionTest {
	/** The options of a normal game. They must not be reported. */
	private static final List<String> NORMAL = List.of(
			"-Xmx4096M",
			"-Dfile.encoding=UTF-8",
			"-XX:+UseG1GC",
			"-Djava.library.path=/tmp/natives");

	@Test
	void normalOptionsAreNoInjection() {
		assertEquals(List.of(), JvmInjection.find(NORMAL, Map.of(), Path.of("/tmp/game")));
	}

	@Test
	void aClassPathThatIsPutInFrontIsFound() {
		List<JvmInjection.Injection> found = JvmInjection.find(
				List.of("-Xbootclasspath/a:/tmp/evil.jar"), Map.of(), Path.of("/tmp/game"));

		assertEquals(1, found.size());
		assertEquals("Klassenpfad", found.get(0).kind());
	}

	@Test
	void theFileOfAClassPathIsNamed() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path jar = directory.resolve("evil.jar");
		Files.write(jar, new byte[] { 1, 2, 3 });

		List<JvmInjection.Injection> found = JvmInjection.find(
				List.of("-Xbootclasspath/a:" + jar), Map.of(), Path.of("/tmp/game"));

		assertEquals(1, found.size());
		assertNotNull(found.get(0).file());
		assertEquals(jar.toAbsolutePath().normalize(), found.get(0).file());
	}

	@Test
	void aPatchedModuleIsFound() {
		List<JvmInjection.Injection> found = JvmInjection.find(
				List.of("--patch-module", "java.base=/tmp/evil.jar"), Map.of(), Path.of("/tmp/game"));

		assertEquals(1, found.size());
		assertEquals("Modul", found.get(0).kind());
	}

	@Test
	void aProgramThatIsStartedOnACrashIsFound() {
		List<JvmInjection.Injection> found = JvmInjection.find(
				List.of("-XX:OnError=calc.exe"), Map.of(), Path.of("/tmp/game"));

		assertEquals(1, found.size());
		assertEquals("Programmstart", found.get(0).kind());
	}

	@Test
	void aReplacedClassLoaderIsFound() {
		List<JvmInjection.Injection> found = JvmInjection.find(
				List.of("-Djava.system.class.loader=Evil"), Map.of(), Path.of("/tmp/game"));

		assertEquals(1, found.size());
		assertEquals("Klassenlader", found.get(0).kind());
	}

	@Test
	void aChangedLogConfigurationIsFound() {
		List<JvmInjection.Injection> found = JvmInjection.find(
				List.of("-Dlog4j2.configurationFile=/tmp/evil.xml"), Map.of(), Path.of("/tmp/game"));

		assertEquals(1, found.size());
		assertEquals("Konfiguration", found.get(0).kind());
	}

	@Test
	void anAgentInAnEnvironmentVariableIsFound() {
		List<JvmInjection.Injection> found = JvmInjection.find(NORMAL,
				Map.of("JAVA_TOOL_OPTIONS", "-javaagent:/tmp/evil.jar"), Path.of("/tmp/game"));

		assertEquals(1, found.size());
		assertEquals("Umgebungsvariable", found.get(0).kind());
		assertEquals("JAVA_TOOL_OPTIONS", found.get(0).name());
	}

	@Test
	void aHarmlessEnvironmentVariableIsNoInjection() {
		List<JvmInjection.Injection> found = JvmInjection.find(NORMAL,
				Map.of("JAVA_TOOL_OPTIONS", "-Dfile.encoding=UTF-8"), Path.of("/tmp/game"));

		assertEquals(List.of(), found);
	}

	@Test
	void anOptionThatIsAlreadyOnTheCommandLineIsNotReportedTwice() {
		List<JvmInjection.Injection> found = JvmInjection.find(
				List.of("-javaagent:/tmp/evil.jar"),
				Map.of("JAVA_TOOL_OPTIONS", "-javaagent:/tmp/evil.jar"),
				Path.of("/tmp/game"));

		assertEquals(List.of(), found);
	}

	@Test
	void aClassPathEntryInTheGameDirectoryIsFound() throws IOException {
		Path game = Files.createTempDirectory("secure-client");
		Path jar = game.resolve("evil.jar");
		Files.write(jar, new byte[] { 1 });

		List<JvmInjection.Injection> found = JvmInjection.find(NORMAL,
				Map.of("CLASSPATH", jar.toString()), game);

		assertEquals(1, found.size());
		assertEquals("Klassenpfad", found.get(0).kind());
	}

	@Test
	void aClassPathEntryOfTheLauncherIsNoInjection() throws IOException {
		Path game = Files.createTempDirectory("secure-client");
		Path library = Files.createTempDirectory("secure-client-libs");
		Path jar = library.resolve("library.jar");
		Files.write(jar, new byte[] { 1 });

		List<JvmInjection.Injection> found = JvmInjection.find(NORMAL,
				Map.of("CLASSPATH", jar.toString()), game);

		assertEquals(List.of(), found);
	}

	@Test
	void anAgentIsDangerous() {
		assertTrue(JvmInjection.isDangerous("-javaagent:/tmp/evil.jar"));
		assertTrue(JvmInjection.isDangerous("-agentpath:/tmp/evil.so"));
		assertTrue(JvmInjection.isDangerous("-agentlib:evil"));
		assertFalse(JvmInjection.isDangerous("-Xmx4096M"));
		assertFalse(JvmInjection.isDangerous("-Dfile.encoding=UTF-8"));
	}

	@Test
	void theSocketOfTheAttachMechanismIsBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path socket = directory.resolve(".java_pid1234");
		Files.write(socket, new byte[0]);

		assertTrue(JvmInjection.blockAttachSocket(socket));

		// The place is taken by a directory. The virtual machine cannot start its
		// listener then, and the tool that wants to attach itself rejects the file
		// because it is no socket.
		assertTrue(Files.isDirectory(socket, java.nio.file.LinkOption.NOFOLLOW_LINKS));
	}

	@Test
	void aSocketThatIsNotThereIsBlockedAsWell() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path socket = directory.resolve(".java_pid1234");

		assertFalse(Files.exists(socket));
		assertTrue(JvmInjection.blockAttachSocket(socket));
		assertTrue(Files.isDirectory(socket, java.nio.file.LinkOption.NOFOLLOW_LINKS));
	}

	@Test
	void aPlaceThatIsAlreadyBlockedStaysBlocked() throws IOException {
		Path directory = Files.createTempDirectory("secure-client");
		Path socket = directory.resolve(".java_pid1234");
		Files.createDirectories(socket);

		assertTrue(JvmInjection.blockAttachSocket(socket));
		assertTrue(Files.isDirectory(socket, java.nio.file.LinkOption.NOFOLLOW_LINKS));
	}

	@Test
	void nothingIsNoError() {
		assertFalse(JvmInjection.blockAttachSocket(null));
	}

	@Test
	void theSocketOfTheRunningProcessIsNamed() {
		List<Path> sockets = JvmInjection.attachSockets();

		assertFalse(sockets.isEmpty());

		String pid = String.valueOf(ProcessHandle.current().pid());

		for (Path socket : sockets) {
			assertTrue(socket.getFileName().toString().startsWith(".java_pid"));
			assertEquals(pid, socket.getFileName().toString().substring(".java_pid".length()));
		}

		assertNull(JvmInjection.fromArgument(null));
	}
}
