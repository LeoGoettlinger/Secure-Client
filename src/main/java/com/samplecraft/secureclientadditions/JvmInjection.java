package com.samplecraft.secureclientadditions;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Finds injections into the running game that are made through the virtual machine.
 *
 * <p>An agent that is started with {@code -javaagent} is only one of the ways to change a
 * running game from the outside. The virtual machine itself offers more: classes that are put
 * in front of the class path of the game, a class loader that is replaced, a program that is
 * started when the game crashes, or options that are smuggled into the virtual machine through
 * an environment variable. All of them are read from the command line of the running process
 * and from the environment it was started with.</p>
 *
 * <p>What cannot be seen from inside the game is an agent that is attached to the running
 * process from the outside with the attach interface of the virtual machine. The socket that
 * the attach mechanism uses is therefore closed - see {@link #blockRuntimeAttach()}.</p>
 */
public final class JvmInjection {
	/** The options that add code to the game. */
	private static final List<String> DANGEROUS_OPTIONS = List.of(
			"-javaagent:",
			"-agentpath:",
			"-agentlib:",
			"-xbootclasspath",
			"--patch-module",
			"-xx:onerror=",
			"-xx:onoutofmemoryerror=",
			"-djava.system.class.loader=",
			"-djava.security.manager=",
			"-djava.endorsed.dirs=",
			"-dlog4j2.configurationfile=",
			"-dlog4j.configuration=");

	/** The environment variables that the virtual machine reads extra options from. */
	private static final List<String> OPTION_VARIABLES = List.of(
			"JDK_JAVA_OPTIONS",
			"JAVA_TOOL_OPTIONS",
			"_JAVA_OPTIONS");

	private JvmInjection() {
	}

	/**
	 * A single injection into the running game.
	 *
	 * @param kind what kind of injection it is
	 * @param name the short name of the injection
	 * @param detail the option that caused it
	 * @param file the file that belongs to the injection, if there is one
	 */
	public record Injection(String kind, String name, String detail, Path file) {
		@Override
		public String toString() {
			return kind + " '" + name + "'" + (detail.isEmpty() ? "" : " (" + detail + ")");
		}
	}

	/**
	 * Finds every injection that the command line or the environment of the game contains.
	 *
	 * @param arguments the arguments the virtual machine was started with
	 * @param environment the environment the game was started with
	 * @param gameDirectory the directory of the game
	 * @return the injections that were found
	 */
	public static List<Injection> find(List<String> arguments, Map<String, String> environment,
			Path gameDirectory) {
		List<Injection> found = new ArrayList<>();

		if (arguments != null) {
			for (String argument : arguments) {
				Injection injection = fromArgument(argument);

				if (injection != null) {
					found.add(injection);
				}
			}
		}

		if (environment != null) {
			found.addAll(fromEnvironment(environment, gameDirectory, arguments));
		}

		return found;
	}

	/**
	 * Reads the injections of the running game.
	 *
	 * @param gameDirectory the directory of the game
	 * @return the injections that were found
	 */
	public static List<Injection> findInGame(Path gameDirectory) {
		List<String> arguments;

		try {
			arguments = java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments();
		} catch (Exception e) {
			arguments = List.of();
		}

		return find(arguments, System.getenv(), gameDirectory);
	}

	/** Builds the injection of a single command line option. */
	static Injection fromArgument(String argument) {
		if (argument == null || argument.isBlank()) {
			return null;
		}

		String lower = argument.toLowerCase(Locale.ROOT);

		if (lower.startsWith("-xbootclasspath")) {
			return new Injection("Klassenpfad", "-Xbootclasspath", argument.trim(), fileOfBootClassPath(argument));
		}

		if (lower.startsWith("--patch-module")) {
			return new Injection("Modul", "--patch-module", argument.trim(), null);
		}

		if (lower.startsWith("-xx:onerror=") || lower.startsWith("-xx:onoutofmemoryerror=")) {
			return new Injection("Programmstart", lower.substring(0, lower.indexOf('=')), argument.trim(), null);
		}

		if (lower.startsWith("-djava.system.class.loader=")) {
			return new Injection("Klassenlader", "java.system.class.loader", argument.trim(), null);
		}

		if (lower.startsWith("-djava.security.manager=")) {
			return new Injection("Sicherheitsmanager", "java.security.manager", argument.trim(), null);
		}

		if (lower.startsWith("-dlog4j")) {
			return new Injection("Konfiguration", "log4j", argument.trim(), null);
		}

		return null;
	}

	/**
	 * Builds the injections that the environment of the game contains.
	 *
	 * @param environment the environment the game was started with
	 * @param gameDirectory the directory of the game
	 * @param arguments the arguments the virtual machine was started with - an option that
	 *     is already there is not reported twice
	 */
	static List<Injection> fromEnvironment(Map<String, String> environment, Path gameDirectory,
			List<String> arguments) {
		List<Injection> found = new ArrayList<>();

		for (String variable : OPTION_VARIABLES) {
			String value = environment.get(variable);

			if (value == null || value.isBlank()) {
				continue;
			}

			for (String option : value.trim().split("\\s+")) {
				String lower = option.toLowerCase(Locale.ROOT);

				if (!isDangerous(lower)) {
					continue;
				}

				if (isAlreadyKnown(option, arguments)) {
					// The option is also on the command line and is reported there.
					continue;
				}

				found.add(new Injection("Umgebungsvariable", variable, value.trim(), null));
				break;
			}
		}

		String classPath = environment.get("CLASSPATH");

		if (classPath != null && gameDirectory != null) {
			for (String entry : classPath.split(Pattern.quote(File.pathSeparator))) {
				if (entry.isBlank()) {
					continue;
				}

				Path path;

				try {
					path = Path.of(entry).toAbsolutePath().normalize();
				} catch (Exception e) {
					continue;
				}

				// A class path entry that lies in the directory of the game belongs to the
				// installation of the player - the libraries of the launcher lie outside of
				// it and are not reported.
				if (!path.startsWith(gameDirectory)) {
					continue;
				}

				if (!Files.isRegularFile(path)) {
					continue;
				}

				found.add(new Injection("Klassenpfad", "CLASSPATH", entry.trim(), path));
			}
		}

		return found;
	}

	/** Whether an option is already part of the command line of the game. */
	static boolean isAlreadyKnown(String option, List<String> arguments) {
		if (arguments == null) {
			return false;
		}

		for (String argument : arguments) {
			if (argument != null && argument.trim().equalsIgnoreCase(option)) {
				return true;
			}
		}

		return false;
	}

	/** Whether an option adds code to the game. */
	static boolean isDangerous(String option) {
		String lower = option.toLowerCase(Locale.ROOT);

		for (String dangerous : DANGEROUS_OPTIONS) {
			if (lower.startsWith(dangerous)) {
				return true;
			}
		}

		return false;
	}

	/** The file that a boot class path option points to. */
	static Path fileOfBootClassPath(String argument) {
		int colon = argument.indexOf(':');

		if (colon < 0) {
			return null;
		}

		for (String entry : argument.substring(colon + 1).split(Pattern.quote(File.pathSeparator))) {
			if (entry.isBlank()) {
				continue;
			}

			try {
				Path path = Path.of(entry).toAbsolutePath().normalize();

				if (Files.isRegularFile(path)) {
					return path;
				}
			} catch (Exception e) {
				// An option that cannot be read is no file of the game.
			}
		}

		return null;
	}

	/**
	 * Blocks the socket that the attach mechanism of the virtual machine uses.
	 *
	 * <p>With the attach mechanism an agent can be loaded into a running process from the
	 * outside - that is the way a ghost client gets into a game that does not load it as a
	 * mod. On Linux and macOS the socket of the mechanism is a file in the temporary directory.
	 * The file is <em>not</em> simply removed: the virtual machine starts its listener again
	 * as soon as the file is missing. Instead a directory takes the place of the socket. The
	 * virtual machine cannot start its listener then, and the tool that wants to attach itself
	 * to the game rejects the file because it is no socket. The tools that use the attach
	 * mechanism as well - {@code jcmd} and {@code jstack} - do not work on the game any more,
	 * that is the price of it.</p>
	 *
	 * <p>On Windows the mechanism uses a named pipe instead of a file. There is nothing that can
	 * be done about it from inside the game.</p>
	 *
	 * @return whether the socket was blocked
	 */
	public static boolean blockRuntimeAttach() {
		List<Path> sockets = attachSockets();
		boolean blocked = false;

		for (Path socket : sockets) {
			if (blockAttachSocket(socket)) {
				blocked = true;
			}
		}

		if (blocked) {
			removeOnExit(sockets);
		}

		return blocked;
	}

	/**
	 * The paths at which the socket of the attach mechanism can appear.
	 *
	 * <p>Linux uses the temporary directory of the system, macOS the private one of the user.
	 * Both are used, so that the mechanism is blocked no matter which one the virtual machine
	 * chooses.</p>
	 *
	 * @return the paths of the socket
	 */
	static List<Path> attachSockets() {
		List<Path> sockets = new ArrayList<>();
		String name = ".java_pid" + ProcessHandle.current().pid();

		addSocket(sockets, Path.of("/tmp", name));
		addSocket(sockets, Path.of(System.getProperty("java.io.tmpdir", "/tmp"), name));

		return sockets;
	}

	/** Adds a path to the list, if it is not in it already. */
	private static void addSocket(List<Path> sockets, Path socket) {
		if (!sockets.contains(socket)) {
			sockets.add(socket);
		}
	}

	/**
	 * Blocks the socket of the attach mechanism.
	 *
	 * @param socket the path of the socket
	 * @return whether the socket was blocked
	 */
	static boolean blockAttachSocket(Path socket) {
		if (socket == null) {
			return false;
		}

		try {
			if (Files.isDirectory(socket, LinkOption.NOFOLLOW_LINKS)) {
				// The place is already taken by a directory - the mechanism is blocked.
				return true;
			}

			if (Files.exists(socket, LinkOption.NOFOLLOW_LINKS)) {
				// A socket that is already there is removed, the directory takes its place.
				Files.deleteIfExists(socket);
			}

			Files.createDirectories(socket);

			return true;
		} catch (IOException | SecurityException e) {
			return false;
		}
	}

	/**
	 * Removes the directories that block the socket when the game ends.
	 *
	 * <p>They are named after the process, so a new game gets its own place. A game that is
	 * killed leaves the directory behind - it is empty and in the temporary directory.</p>
	 */
	private static void removeOnExit(List<Path> sockets) {
		try {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				for (Path socket : sockets) {
					try {
						Files.deleteIfExists(socket);
					} catch (IOException e) {
						// The directory stays behind - it is empty and harmless.
					}
				}
			}));
		} catch (IllegalStateException e) {
			// The game is already shutting down.
		}
	}
}
