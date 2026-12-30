#!/usr/bin/env bash
# Baut die Stubs, mit denen der Quellbaum ohne Minecraft und Fabric geprueft
# werden kann. Der Testlauf in der CI prueft den echten Build - diese Datei
# ist nur ein Weg, lokal schnell zu sehen, ob der Code ueberhaupt
# uebersetzt wird.
#
#   bash scripts/build_stubs.sh
#
# Danach:
#
#   ECJ=/pfad/zu/ecj.jar
#   JAVA=/pfad/zu/java
#   $JAVA -cp $ECJ org.eclipse.jdt.internal.compiler.batch.Main \
#       -nowarn -proc:none -d /tmp/out -source 21 -target 21 -cp /tmp/stubs/out \
#       $(find src/main/java src/client/java -name "*.java")
set -euo pipefail

STUBS="${1:-/tmp/stubs}"
SRC="$STUBS/src"
OUT="$STUBS/out"

rm -rf "$SRC" "$OUT"
mkdir -p "$SRC" "$OUT"

mkdir -p "$SRC"/com/google/gson "$SRC"/org/slf4j/Logger \
    "$SRC"/net/fabricmc/loader/api/metadata "$SRC"/net/fabricmc/api \
    "$SRC"/net/minecraft/client/gui/screens "$SRC"/net/minecraft/client \
    "$SRC"/net/minecraft/client/input "$SRC"/com/mojang/blaze3d \
    "$SRC"/net/minecraft/network/chat "$SRC"/net/minecraft/resources \
    "$SRC"/net/minecraft "$SRC"/com/mojang/authlib \
    "$SRC"/net/minecraft/server "$SRC"/net/minecraft/server/level \
    "$SRC"/net/minecraft/commands "$SRC"/net/minecraft/commands/arguments \
    "$SRC"/net/minecraft/server/permissions \
    "$SRC"/com/mojang/brigadier "$SRC"/com/mojang/brigadier/builder \
    "$SRC"/com/mojang/brigadier/context "$SRC"/com/mojang/brigadier/exceptions \
    "$SRC"/com/mojang/brigadier/arguments \
    "$SRC"/net/fabricmc/fabric/api/event/lifecycle/v1 \
    "$SRC"/net/fabricmc/fabric/api/client/event/lifecycle/v1 \
    "$SRC"/net/fabricmc/fabric/api/command/v2 \
    "$SRC"/net/minecraft/server/packs/repository \
    "$SRC"/com/samplecraft/secureclientadditions/client \
    "$SRC"/org/junit/jupiter/api \
    "$SRC"/io/netty/buffer "$SRC"/net/minecraft/network/codec \
    "$SRC"/net/minecraft/network/protocol/common/custom \
    "$SRC"/net/fabricmc/fabric/api/networking/v1

# --- Gson ---
cat > "$SRC"/com/google/gson/JsonElement.java <<'EOF'
package com.google.gson;

public abstract class JsonElement implements Iterable<JsonElement> {
	public JsonObject getAsJsonObject() { return null; }
	public JsonObject getAsJsonObject(String key) { return null; }
	public JsonArray getAsJsonArray() { return null; }
	public JsonArray getAsJsonArray(String key) { return null; }
	public String getAsString() { return null; }
	public boolean getAsBoolean() { return false; }
	public int getAsInt() { return 0; }
	public long getAsLong() { return 0; }
	public double getAsDouble() { return 0; }
	public boolean isJsonObject() { return false; }
	public boolean isJsonArray() { return false; }
	public boolean isJsonNull() { return false; }
	public boolean isJsonPrimitive() { return false; }
	public java.util.Iterator<JsonElement> iterator() {
		return java.util.Collections.<JsonElement>emptyList().iterator();
	}
}
EOF

cat > "$SRC"/com/google/gson/JsonObject.java <<'EOF'
package com.google.gson;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class JsonObject extends JsonElement {
	private final Map<String, JsonElement> values = new LinkedHashMap<>();

	public JsonElement get(String key) { return values.get(key); }
	public boolean has(String key) { return values.containsKey(key); }
	public void add(String key, JsonElement value) { values.put(key, value); }
	public JsonElement remove(String key) { return values.remove(key); }
	public void addProperty(String key, String value) { values.put(key, new JsonPrimitive(value)); }
	public void addProperty(String key, boolean value) { values.put(key, new JsonPrimitive(value)); }
	public void addProperty(String key, int value) { values.put(key, new JsonPrimitive(value)); }
	public void addProperty(String key, long value) { values.put(key, new JsonPrimitive(value)); }
	public Set<Map.Entry<String, JsonElement>> entrySet() { return values.entrySet(); }
	@Override public boolean isJsonObject() { return true; }
	@Override public JsonObject getAsJsonObject() { return this; }
	@Override public JsonObject getAsJsonObject(String key) {
		JsonElement e = values.get(key);
		return e instanceof JsonObject ? (JsonObject) e : null;
	}
	@Override public JsonArray getAsJsonArray(String key) {
		JsonElement e = values.get(key);
		return e instanceof JsonArray ? (JsonArray) e : null;
	}
	@Override public java.util.Iterator<JsonElement> iterator() { return values.values().iterator(); }
}
EOF

cat > "$SRC"/com/google/gson/GsonBuilder.java <<'EOF'
package com.google.gson;

/**
 * The builder of the json writer - the stub only knows what the mod uses.
 */
public class GsonBuilder {
	public GsonBuilder setPrettyPrinting() { return this; }
	public GsonBuilder disableHtmlEscaping() { return this; }
	public Gson create() { return new Gson(); }
}
EOF

cat > "$SRC"/com/google/gson/Gson.java <<'EOF'
package com.google.gson;

/**
 * The json writer - the stub writes the elements in the order they were added.
 *
 * <p>Die Ausgabe sieht wie die des echten Gson mit {@code setPrettyPrinting()} aus:
 * eine Zeile pro Eintrag, zwei Leerzeichen pro Ebene und ein Leerzeichen nach dem
 * Doppelpunkt. Die Tests pruefen an manchen Stellen genau darauf.</p>
 */
public class Gson {
	public String toJson(JsonElement element) {
		StringBuilder builder = new StringBuilder();

		write(element, builder, 0);

		return builder.toString();
	}

	public void toJson(JsonElement element, java.io.Writer writer) throws java.io.IOException {
		writer.write(toJson(element));
		writer.flush();
	}

	private void write(JsonElement element, StringBuilder builder, int depth) {
		if (element == null) {
			builder.append("null");
			return;
		}

		if (element instanceof JsonObject object) {
			if (object.entrySet().isEmpty()) {
				builder.append("{}");
				return;
			}

			builder.append("{\n");
			boolean first = true;

			for (java.util.Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (!first) {
					builder.append(",\n");
				}

				first = false;
				indent(builder, depth + 1);
				builder.append('"').append(escape(entry.getKey())).append("\": ");
				write(entry.getValue(), builder, depth + 1);
			}

			builder.append('\n');
			indent(builder, depth);
			builder.append('}');
			return;
		}

		if (element instanceof JsonArray array) {
			if (array.size() == 0) {
				builder.append("[]");
				return;
			}

			builder.append("[\n");
			boolean first = true;

			for (JsonElement item : array) {
				if (!first) {
					builder.append(",\n");
				}

				first = false;
				indent(builder, depth + 1);
				write(item, builder, depth + 1);
			}

			builder.append('\n');
			indent(builder, depth);
			builder.append(']');
			return;
		}

		if (element instanceof JsonPrimitive primitive) {
			String value = primitive.getAsString();

			if (value != null && (value.equals("true") || value.equals("false")
					|| value.equals("null"))) {
				builder.append(value);
				return;
			}

			builder.append('"').append(escape(value)).append('"');
			return;
		}

		builder.append("null");
	}

	private void indent(StringBuilder builder, int depth) {
		for (int i = 0; i < depth; i++) {
			builder.append("  ");
		}
	}

	private String escape(String value) {
		if (value == null) {
			return "";
		}

		return value.replace("\\", "\\\\").replace("\"", "\\\"")
				.replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
	}
}
EOF

cat > "$SRC"/com/google/gson/JsonArray.java <<'EOF'
package com.google.gson;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class JsonArray extends JsonElement {
	private final List<JsonElement> values = new ArrayList<>();

	public int size() { return values.size(); }
	public JsonElement get(int i) { return values.get(i); }
	@Override public Iterator<JsonElement> iterator() { return values.iterator(); }
	public void add(JsonElement e) { values.add(e); }
	@Override public boolean isJsonArray() { return true; }
	@Override public JsonArray getAsJsonArray() { return this; }
}
EOF

cat > "$SRC"/com/google/gson/JsonPrimitive.java <<'EOF'
package com.google.gson;

public class JsonPrimitive extends JsonElement {
	private final Object value;

	public JsonPrimitive(Object value) {
		if (value instanceof Double d && d == Math.floor(d) && !d.isInfinite()) {
			this.value = Integer.valueOf(d.intValue());
		} else {
			this.value = value;
		}
	}

	@Override public String getAsString() { return String.valueOf(value); }
	@Override public boolean getAsBoolean() { return Boolean.parseBoolean(String.valueOf(value)); }
	@Override public int getAsInt() {
		if (value instanceof Integer i) { return i; }
		return Integer.parseInt(String.valueOf(value));
	}
	@Override public long getAsLong() {
		if (value instanceof Integer i) { return i.longValue(); }
		return Long.parseLong(String.valueOf(value));
	}
	@Override public double getAsDouble() { return ((Number) value).doubleValue(); }
	@Override public boolean isJsonPrimitive() { return true; }
}
EOF

cat > "$SRC"/com/google/gson/JsonNull.java <<'EOF'
package com.google.gson;

public class JsonNull extends JsonElement {
	@Override public boolean isJsonNull() { return true; }
}
EOF

# Ein einfacher JSON-Parser - er kennt genau die Teile, die der Mod benutzt.
cat > "$SRC"/com/google/gson/JsonParser.java <<'EOF'
package com.google.gson;

public class JsonParser {
	public static JsonElement parseString(String text) {
		if (text == null) { return null; }
		try {
			return new Parser(text).parseValue();
		} catch (RuntimeException e) {
			return null;
		}
	}

	public static JsonElement parseString(String text, boolean lenient) {
		return parseString(text);
	}

	public static JsonElement parseReader(java.io.Reader reader) {
		if (reader == null) { return null; }
		try {
			return parseString(readAll(reader));
		} catch (java.io.IOException e) {
			return null;
		}
	}

	private static String readAll(java.io.Reader reader) throws java.io.IOException {
		StringBuilder text = new StringBuilder();
		char[] buffer = new char[4096];
		int read;
		while ((read = reader.read(buffer)) > 0) {
			text.append(buffer, 0, read);
		}
		return text.toString();
	}

	private static final class Parser {
		private final String text;
		private int position;

		Parser(String text) { this.text = text; }

		JsonElement parseValue() {
			skipWhitespace();
			if (position >= text.length()) { throw new IllegalStateException("leer"); }
			char c = text.charAt(position);
			switch (c) {
			case '{': return parseObject();
			case '[': return parseArray();
			case '"': return new JsonPrimitive(parseStringValue());
			case 't': expect("true"); return new JsonPrimitive(Boolean.TRUE);
			case 'f': expect("false"); return new JsonPrimitive(Boolean.FALSE);
			case 'n': expect("null"); return new JsonNull();
			default: return new JsonPrimitive(parseNumber());
			}
		}

		JsonObject parseObject() {
			JsonObject object = new JsonObject();
			position++;
			skipWhitespace();
			if (peek() == '}') { position++; return object; }
			while (true) {
				skipWhitespace();
				String key = parseStringValue();
				skipWhitespace();
				colon();
				skipWhitespace();
				object.add(key, parseValue());
				skipWhitespace();
				char c = peek();
				if (c == ',') { position++; continue; }
				if (c == '}') { position++; return object; }
				throw new IllegalStateException("erwartet , oder }");
			}
		}

		JsonArray parseArray() {
			JsonArray array = new JsonArray();
			position++;
			skipWhitespace();
			if (peek() == ']') { position++; return array; }
			while (true) {
				skipWhitespace();
				array.add(parseValue());
				skipWhitespace();
				char c = peek();
				if (c == ',') { position++; continue; }
				if (c == ']') { position++; return array; }
				throw new IllegalStateException("erwartet , oder ]");
			}
		}

		String parseStringValue() {
			quote();
			StringBuilder builder = new StringBuilder();
			while (true) {
				char c = text.charAt(position++);
				if (c == '"') { return builder.toString(); }
				if (c != '\\') { builder.append(c); continue; }
				char escaped = text.charAt(position++);
				switch (escaped) {
				case 'n': builder.append('\n'); break;
				case 't': builder.append('\t'); break;
				case 'r': builder.append('\r'); break;
				case 'b': builder.append('\b'); break;
				case 'f': builder.append('\f'); break;
				case 'u':
					builder.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
					position += 4;
					break;
				default: builder.append(escaped); break;
				}
			}
		}

		double parseNumber() {
			int start = position;
			while (position < text.length() && "+-0123456789.eE".indexOf(text.charAt(position)) >= 0) {
				position++;
			}
			return Double.parseDouble(text.substring(start, position));
		}

		void expect(String word) {
			if (!text.startsWith(word, position)) { throw new IllegalStateException("erwartet " + word); }
			position += word.length();
		}

		void colon() {
			if (peek() != ':') { throw new IllegalStateException("erwartet :"); }
			position++;
		}

		void quote() {
			if (peek() != '"') { throw new IllegalStateException("erwartet Anfuehrungszeichen"); }
			position++;
		}

		char peek() {
			if (position >= text.length()) { throw new IllegalStateException("zu Ende"); }
			return text.charAt(position);
		}

		void skipWhitespace() {
			while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
				position++;
			}
		}
	}
}
EOF

# --- SLF4J ---
cat > "$SRC"/org/slf4j/Logger.java <<'EOF'
package org.slf4j;

public interface Logger {
	void info(String msg, Object... args);
	void warn(String msg, Object... args);
	void error(String msg, Object... args);
	void debug(String msg, Object... args);
}
EOF

cat > "$SRC"/org/slf4j/LoggerFactory.java <<'EOF'
package org.slf4j;

/**
 * A logger that writes to the console.
 *
 * <p>The stub must not return {@code null}: a program that writes a message would then
 * stop with an error instead of continuing. The messages are printed, so the local test
 * run shows what the code has done.</p>
 */
public class LoggerFactory {
	public static Logger getLogger(String name) { return new ConsoleLogger(name); }
	public static Logger getLogger(Class<?> c) { return new ConsoleLogger(c.getName()); }

	private static final class ConsoleLogger implements Logger {
		private final String name;

		ConsoleLogger(String name) { this.name = name; }

		private void write(String level, String msg, Object... args) {
			String text = msg;

			if (args != null && args.length > 0) {
				text = msg;

				for (int i = 0; i < args.length; i++) {
					text = text.replace("{}", String.valueOf(args[i]));
				}
			}

			System.out.println("[" + level + "] " + name + " - " + text);
		}

		public void info(String msg, Object... args) { write("INFO", msg, args); }
		public void warn(String msg, Object... args) { write("WARN", msg, args); }
		public void error(String msg, Object... args) { write("ERROR", msg, args); }
		public void debug(String msg, Object... args) { write("DEBUG", msg, args); }
	}
}
EOF

# --- Fabric ---
cat > "$SRC"/net/fabricmc/loader/api/metadata/ModVersion.java <<'EOF'
package net.fabricmc.loader.api.metadata;

public interface ModVersion {
	String getFriendlyString();
}
EOF

cat > "$SRC"/net/fabricmc/loader/api/metadata/ModMetadata.java <<'EOF'
package net.fabricmc.loader.api.metadata;

public interface ModMetadata {
	String getId();
	String getName();
	ModVersion getVersion();
}
EOF

cat > "$SRC"/net/fabricmc/loader/api/metadata/ModOrigin.java <<'EOF'
package net.fabricmc.loader.api.metadata;

import java.nio.file.Path;
import java.util.List;

public interface ModOrigin {
	Kind getKind();
	List<Path> getPaths();
	String getParentModId();
	String getParentSubLocation();

	enum Kind {
		PATH, NESTED, UNKNOWN
	}
}
EOF

cat > "$SRC"/net/fabricmc/loader/api/ModContainer.java <<'EOF'
package net.fabricmc.loader.api;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;

public interface ModContainer {
	ModMetadata getMetadata();
	List<Path> getRootPaths();
	ModOrigin getOrigin();
}
EOF

cat > "$SRC"/net/fabricmc/loader/api/FabricLoader.java <<'EOF'
package net.fabricmc.loader.api;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FabricLoader {
	/**
	 * The loader of the game.
	 *
	 * <p>Der echte Loader wirft, solange er nicht bereit ist. Der Stub macht das
	 * genauso: sonst merkt der lokale Testlauf nicht, dass der Code den Loader
	 * zu frue benutzt - und der Aerger faellt dann erst in der CI auf.</p>
	 */
	static FabricLoader getInstance() {
		if (StubLoader.READY) {
			return StubLoader.INSTANCE;
		}

		throw new IllegalStateException("Call this after the loader is initialized");
	}
	Path getGameDir();
	Optional<ModContainer> getModContainer(String id);
	Collection<ModContainer> getAllMods();

	/** The stub of the loader. */
	final class StubLoader implements FabricLoader {
		/** The one instance of the stub. */
		static final StubLoader INSTANCE = new StubLoader();

		/**
		 * Whether the loader is ready.
		 *
		 * <p>Der Test kann den Loader bereit machen, damit der Code, der den
		 * Spielordner braucht, mit einem echten Ordner laeuft.</p>
		 */
		public static boolean READY = false;

		@Override
		public Path getGameDir() {
			return Path.of(System.getProperty("secureclientadditions.stub.gameDir",
					System.getProperty("java.io.tmpdir")));
		}

		@Override
		public Optional<ModContainer> getModContainer(String id) {
			return Optional.empty();
		}

		@Override
		public Collection<ModContainer> getAllMods() {
			return List.of();
		}
	}
}
EOF

cat > "$SRC"/net/fabricmc/api/ModInitializer.java <<'EOF'
package net.fabricmc.api;

public interface ModInitializer {
	void onInitialize();
}
EOF

# --- Minecraft ---
cat > "$SRC"/net/minecraft/network/chat/Component.java <<'EOF'
package net.minecraft.network.chat;

public interface Component {
	String getString();

	static Component literal(String text) {
		return () -> text;
	}
}
EOF

cat > "$SRC"/net/minecraft/resources/Identifier.java <<'EOF'
package net.minecraft.resources;

public class Identifier {
	public static Identifier fromNamespaceAndPath(String namespace, String path) {
		return new Identifier();
	}

	public static Identifier withDefaultNamespace(String path) {
		return new Identifier();
	}

	public String getNamespace() { return ""; }

	public String getPath() { return ""; }
}
EOF

cat > "$SRC"/net/minecraft/server/packs/repository/Pack.java <<'EOF'
package net.minecraft.server.packs.repository;
import net.minecraft.network.chat.Component;

public interface Pack {
	String getId();
	Component getTitle();
}
EOF

cat > "$SRC"/net/minecraft/server/packs/repository/PackRepository.java <<'EOF'
package net.minecraft.server.packs.repository;
import java.util.List;

public interface PackRepository {
	List<Pack> getSelectedPacks();
}
EOF

cat > "$SRC"/net/minecraft/client/gui/screens/Screen.java <<'EOF'
package net.minecraft.client.gui.screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** Der Bildschirm des Spiels - nur die Teile, die der Client braucht. */
public class Screen {
	public int width;
	public int height;
	public Font font;
	public Component title;
	protected Minecraft minecraft;

	public Screen(Component title) {
		this.title = title;
	}

	public void onClose() {}
	public void setScreen(Screen s) {}
	public void resize(int width, int height) {}
	protected void init() {}
	protected void rebuildWidgets() {}
	public void renderBackground() {}
	public boolean isPauseScreen() { return false; }

	public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics,
			int mouseX, int mouseY, float partialTick) {}

	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,
			boolean doubleClick) {
		return false;
	}

	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return false;
	}
}
EOF

cat > "$SRC"/net/minecraft/client/gui/Font.java <<'EOF'
package net.minecraft.client.gui;

import net.minecraft.network.chat.Component;

/** Die Schrift des Spiels - nur die Breite eines Textes wird gebraucht. */
public class Font {
	public int width(String text) { return text.length() * 6; }
	public int width(Component text) { return width(text.getString()); }
}
EOF

cat > "$SRC"/net/minecraft/client/gui/GuiGraphicsExtractor.java <<'EOF'
package net.minecraft.client.gui;

import net.minecraft.network.chat.Component;

/** Der Zeichner des Spiels - nur die Teile, die der Admin-Bildschirm braucht. */
public class GuiGraphicsExtractor {
	public void fill(int x1, int y1, int x2, int y2, int color) {}
	public void text(Font font, Component text, int x, int y, int color) {}
	public void centeredText(Font font, Component text, int x, int y, int color) {}
	public void drawString(Font font, String text, int x, int y, int color) {}
}
EOF

cat > "$SRC"/net/minecraft/client/KeyboardHandler.java <<'EOF'
package net.minecraft.client;

/** Die Tastatur des Spiels - nur die Zwischenablage wird gebraucht. */
public class KeyboardHandler {
	public void setClipboard(String text) {}
}
EOF

cat > "$SRC"/net/minecraft/client/input/MouseButtonEvent.java <<'EOF'
package net.minecraft.client.input;

/** Der Klick der Maus - nur die Stelle wird gebraucht. */
public class MouseButtonEvent {
	public double x() { return 0; }
	public double y() { return 0; }
	public int button() { return 0; }
}
EOF

cat > "$SRC"/com/mojang/blaze3d/Blaze3D.java <<'EOF'
package com.mojang.blaze3d;

import java.util.concurrent.Callable;

/** Der_client des Spiels - nur der Zeitgeber wird gebraucht. */
public final class Blaze3D {
	public static long getTickTime() { return 0; }

	public static void openUri(java.net.URI uri) {}

	public static <T> T submit(Callable<T> callable) {
		try {
			return callable.call();
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
EOF

cat > "$SRC"/net/minecraft/SharedConstants.java <<'EOF'
package net.minecraft;

/** Die gemeinsamen Konstanten des Spiels - nur die Version wird gebraucht. */
public final class SharedConstants {
	public static class Version {
		public String name() { return ""; }
	}

	public static Version getCurrentVersion() { return new Version(); }
}
EOF

cat > "$SRC"/com/mojang/authlib/GameProfile.java <<'EOF'
package com.mojang.authlib;

/** Das Spielprofil - nur der Name wird gebraucht. */
public class GameProfile {
	public String name() { return ""; }
}
EOF

cat > "$SRC"/net/minecraft/client/Minecraft.java <<'EOF'
package net.minecraft.client;
import java.io.File;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.packs.repository.PackRepository;

public class Minecraft {
	public static Minecraft getInstance() { return null; }
	public void execute(Runnable r) {}
	public Screen gui = null;
	public KeyboardHandler keyboardHandler = new KeyboardHandler();
	public File gameDirectory() { return null; }
	public com.mojang.authlib.GameProfile getGameProfile() { return null; }
	public PackRepository getResourcePackRepository() { return null; }
	public void stop() {}
}
EOF

# --- Die Mod selbst ---
cat > "$SRC"/com/samplecraft/secureclientadditions/SecureClientAdditions.java <<'EOF'
package com.samplecraft.secureclientadditions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SecureClientAdditions {
	public static final String MOD_ID = "secureclientadditions";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static String version() { return "0.0.0"; }
}
EOF

cat > "$SRC"/com/samplecraft/secureclientadditions/client/ScResetScreen.java <<'EOF'
package com.samplecraft.secureclientadditions.client;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;

public class ScResetScreen extends Screen {
	public ScResetScreen(List<?> violations) {
		super(null);
	}

	public ScResetScreen(List<?> violations, boolean blocked) {
		super(null);
	}
}
EOF

# --- Der Server ---------------------------------------------------------------
cat > "$SRC"/net/minecraft/server/MinecraftServer.java <<'EOF'
package net.minecraft.server;

import java.util.List;

import net.minecraft.server.level.ServerPlayer;

/** Der Server des Spiels - nur die Spielerliste wird gebraucht. */
public class MinecraftServer {
	public PlayerList getPlayerList() { return new PlayerList(); }

	/** Die Liste der Spieler des Servers. */
	public static class PlayerList {
		public List<ServerPlayer> getPlayers() { return List.of(); }
	}
}
EOF

cat > "$SRC"/net/minecraft/server/level/ServerPlayer.java <<'EOF'
package net.minecraft.server.level;

import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.network.chat.Component;

/** Ein Spieler des Servers - nur sein Profil und seine Verbindung werden gebraucht. */
public class ServerPlayer {
	public final ServerGamePacketListenerImpl connection = new ServerGamePacketListenerImpl();

	public GameProfile getGameProfile() { return new GameProfile(); }
	public UUID getUUID() { return UUID.randomUUID(); }
	public String getName() { return ""; }

	/** Die Verbindung des Spielers zum Server. */
	public static class ServerGamePacketListenerImpl {
		public void disconnect(Component reason) {}
	}
}
EOF

cat > "$SRC"/net/minecraft/commands/CommandSourceStack.java <<'EOF'
package net.minecraft.commands;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionSource;

/** Die Quelle eines Befehls - nur der Spieler und die Rechte werden gebraucht. */
public class CommandSourceStack {
	public String getTextName() { return ""; }
	public ServerPlayer getPlayer() { return null; }
	public MinecraftServer getServer() { return null; }
	public PermissionSource permissions() { return null; }
	public void sendFailure(net.minecraft.network.chat.Component message) {}
	public void sendSuccess(java.util.function.Supplier<net.minecraft.network.chat.Component> message,
			boolean broadcast) {}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientLifecycleEvents.java <<'EOF'
package net.fabricmc.fabric.api.client.event.lifecycle.v1;

import net.minecraft.client.Minecraft;

/** Die Ereignisse des Lebenszyklus des Clients. */
public final class ClientLifecycleEvents {
	/** Wird gerufen, wenn das Spiel endet. */
	public static final Event<Minecraft> CLIENT_STOPPING = new Event<>();

	private ClientLifecycleEvents() {
	}

	/** Ein Ereignis, dem man sich anmelden kann. */
	public static final class Event<T> {
		public void register(java.util.function.Consumer<T> listener) {}
	}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents.java <<'EOF'
package net.fabricmc.fabric.api.client.event.lifecycle.v1;

import net.minecraft.client.Minecraft;

/** Die Ereignisse des Ticks des Clients. */
public final class ClientTickEvents {
	/** Wird am Ende jedes Ticks gerufen. */
	public static final Event<Minecraft> END_CLIENT_TICK = new Event<>();

	private ClientTickEvents() {
	}

	/** Ein Ereignis, dem man sich anmelden kann. */
	public static final class Event<T> {
		public void register(java.util.function.Consumer<T> listener) {}
	}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/event/lifecycle/v1/ServerLifecycleEvents.java <<'EOF' 
package net.fabricmc.fabric.api.event.lifecycle.v1;

import net.minecraft.server.MinecraftServer;

/** Die Ereignisse des Lebenszyklus des Servers. */
public final class ServerLifecycleEvents {
	/** Wird gerufen, wenn der Server gestartet ist. */
	public static final Event<MinecraftServer> SERVER_STARTED = new Event<>();

	private ServerLifecycleEvents() {
	}

	/** Ein Ereignis, dem man sich anmelden kann. */
	public static final class Event<T> {
		public void register(java.util.function.Consumer<T> listener) {}
	}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/event/lifecycle/v1/ServerTickEvents.java <<'EOF'
package net.fabricmc.fabric.api.event.lifecycle.v1;

import net.minecraft.server.MinecraftServer;

/** Die Ereignisse des Ticks des Servers. */
public final class ServerTickEvents {
	/** Wird am Ende jedes Ticks gerufen. */
	public static final Event<MinecraftServer> END_SERVER_TICK = new Event<>();

	private ServerTickEvents() {
	}

	/** Ein Ereignis, dem man sich anmelden kann. */
	public static final class Event<T> {
		public void register(java.util.function.Consumer<T> listener) {}
	}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/command/v2/CommandRegistrationCallback.java <<'EOF'
package net.fabricmc.fabric.api.command.v2;

import net.minecraft.commands.CommandSourceStack;

/** Das Ereignis, mit dem sich die Befehle anmelden lassen. */
public final class CommandRegistrationCallback {
	/** Das Ereignis selbst. */
	public static final Event EVENT = new Event();

	private CommandRegistrationCallback() {
	}

	/** Ein Ereignis, dem man sich anmelden kann. */
	public static final class Event {
		public void register(Registration listener) {}
	}

	/** Das Anmelden fuer die Befehle. */
	@FunctionalInterface
	public interface Registration {
		void register(com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> dispatcher,
				net.minecraft.commands.CommandBuildContext buildContext,
				net.minecraft.commands.Commands.CommandSelection selection);
	}
}
EOF

cat > "$SRC"/com/samplecraft/secureclientadditions/client/SecureClientAdditionsClient.java <<'EOF' 
package com.samplecraft.secureclientadditions.client;

public class SecureClientAdditionsClient {
	public static void requestRestart() {}
	public static void requestRecheck() {}
	public static void requestRefresh() {}
	public static void requestOnlinePlayers() {}
	public static void requestAdminAction(String action, String player) {}
}
EOF

# --- Netzwerk ---
cat > "$SRC"/io/netty/buffer/ByteBuf.java <<'EOF'
package io.netty.buffer;

public interface ByteBuf {
	int readableBytes();
	byte[] readBytes(int length);
	void readBytes(byte[] target);
	void writeBytes(byte[] data);
}
EOF

cat > "$SRC"/io/netty/buffer/Unpooled.java <<'EOF'
package io.netty.buffer;

public class Unpooled {
	public static ByteBuf wrappedBuffer(byte[] data) { return null; }
	public static ByteBuf buffer() { return null; }
}
EOF

cat > "$SRC"/net/minecraft/network/FriendlyByteBuf.java <<'EOF'
package net.minecraft.network;

import io.netty.buffer.ByteBuf;

public class FriendlyByteBuf {
	public FriendlyByteBuf(ByteBuf buf) {}
	public void writeUtf(String s) {}
	public void writeVarInt(int i) {}
	public void writeUUID(java.util.UUID id) {}
	public void writeBoolean(boolean b) {}
	public void writeLong(long l) {}
	public void writeByteArray(byte[] data) {}
	public String readUtf() { return null; }
	public int readVarInt() { return 0; }
	public java.util.UUID readUUID() { return null; }
	public boolean readBoolean() { return false; }
	public long readLong() { return 0; }
	public byte[] readByteArray() { return null; }
}
EOF

cat > "$SRC"/net/minecraft/network/codec/RecordBuilder.java <<'EOF'
package net.minecraft.network.codec;

@FunctionalInterface
public interface RecordBuilder<T1, T2, T3, T4, T5> {
	T5 build(T1 p1, T2 p2, T3 p3, T4 p4);
}
EOF

cat > "$SRC"/net/minecraft/network/codec/RecordBuilder2.java <<'EOF'
package net.minecraft.network.codec;

@FunctionalInterface
public interface RecordBuilder2<T1, T2, T3> {
	T3 build(T1 p1, T2 p2);
}
EOF

cat > "$SRC"/net/minecraft/network/codec/RecordBuilder1.java <<'EOF'
package net.minecraft.network.codec;

@FunctionalInterface
public interface RecordBuilder1<T1, T2> {
	T2 build(T1 p1);
}
EOF

cat > "$SRC"/net/minecraft/network/codec/StreamCodec.java <<'EOF'
package net.minecraft.network.codec;

import java.util.function.Function;

public interface StreamCodec<B, V> {
	V decode(B buffer);

	void encode(B buffer, V value);

	static <B, T1, T2, T3, T4, T5> StreamCodec<B, T5> composite(
			StreamCodec<B, T1> first,
			Function<T5, T1> get1,
			StreamCodec<B, T2> second,
			Function<T5, T2> get2,
			StreamCodec<B, T3> third,
			Function<T5, T3> get3,
			StreamCodec<B, T4> fourth,
			Function<T5, T4> get4,
			RecordBuilder<T1, T2, T3, T4, T5> builder) {
		return null;
	}

	static <B, T1, T2, T3> StreamCodec<B, T3> composite(
			StreamCodec<B, T1> first,
			Function<T3, T1> get1,
			StreamCodec<B, T2> second,
			Function<T3, T2> get2,
			RecordBuilder2<T1, T2, T3> builder) {
		return null;
	}

	static <B, T1, T2> StreamCodec<B, T2> composite(
			StreamCodec<B, T1> first,
			Function<T2, T1> get1,
			RecordBuilder1<T1, T2> builder) {
		return null;
	}
}
EOF

cat > "$SRC"/net/minecraft/network/codec/ByteBufCodecs.java <<'EOF'
package net.minecraft.network.codec;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

public class ByteBufCodecs {
	public static final StreamCodec<FriendlyByteBuf, String> STRING_UTF8 = null;
	public static final StreamCodec<FriendlyByteBuf, UUID> UUID = null;
	public static final StreamCodec<FriendlyByteBuf, Boolean> BOOL = null;
	public static final StreamCodec<FriendlyByteBuf, Long> VAR_LONG = null;
	public static final StreamCodec<FriendlyByteBuf, Integer> VAR_INT = null;
	public static final StreamCodec<FriendlyByteBuf, byte[]> BYTE_ARRAY = null;
}
EOF

cat > "$SRC"/net/minecraft/network/protocol/common/custom/CustomPacketPayload.java <<'EOF'
package net.minecraft.network.protocol.common.custom;

import net.minecraft.resources.Identifier;

public interface CustomPacketPayload {
	Type<? extends CustomPacketPayload> type();

	record Type<T extends CustomPacketPayload>(Identifier id) {
	}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/networking/v1/PayloadTypeRegistry.java <<'EOF'
package net.fabricmc.fabric.api.networking.v1;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public class PayloadTypeRegistry {
	public static <B, T extends CustomPacketPayload> PlayPayloadType<B, T> playC2S() {
		return null;
	}

	public static <B, T extends CustomPacketPayload> PlayPayloadType<B, T> clientboundPlay() {
		return null;
	}

	public static class PlayPayloadType<B, T extends CustomPacketPayload> {
		public <U extends CustomPacketPayload, S> void register(CustomPacketPayload.Type<U> type,
				StreamCodec<S, U> codec) {}
	}

	public static <B, T extends CustomPacketPayload> PlayPayloadType<B, T> serverboundPlay() {
		return null;
	}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/networking/v1/ServerPlayNetworking.java <<'EOF'
package net.fabricmc.fabric.api.networking.v1;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Das Netzwerk des Servers - nur die Empfang und das Senden werden gebraucht. */
public final class ServerPlayNetworking {
	private ServerPlayNetworking() {
	}

	/** Meldet sich fuer eine Art von Paket an. */
	public static <T extends CustomPacketPayload> void registerGlobalReceiver(
			CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
	}

	/** Ob der Server dem Spieler eine Art von Paket schicken kann. */
	public static boolean canSend(ServerPlayer player, CustomPacketPayload.Type<?> type) {
		return true;
	}

	/** Schickt dem Spieler ein Paket. */
	public static void send(ServerPlayer player, CustomPacketPayload payload) {
	}

	/** Der Empfang eines Pakets. */
	@FunctionalInterface
	public interface PlayPayloadHandler<T extends CustomPacketPayload> {
		void receive(T payload, Context context);
	}

	/** Der Zusammenhang, in dem ein Paket ankam. */
	public interface Context {
		net.minecraft.server.level.ServerPlayer player();
	}
}
EOF

cat > "$SRC"/net/fabricmc/fabric/api/networking/v1/ServerPlayConnectionEvents.java <<'EOF'
package net.fabricmc.fabric.api.networking.v1;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Die Ereignisse der Verbindung eines Spielers zum Server. */
public final class ServerPlayConnectionEvents {
	/** Wird gerufen, wenn ein Spieler den Server betritt. */
	public static final JoinEvent JOIN = new JoinEvent();

	/** Wird gerufen, wenn ein Spieler den Server verlässt. */
	public static final DisconnectEvent DISCONNECT = new DisconnectEvent();

	private ServerPlayConnectionEvents() {
	}

	/** Ein Ereignis, dem man sich anmelden kann. */
	public static final class Event<T> {
		public void register(java.util.function.Consumer<T> listener) {}
	}

	/** Das Ereignis des Eintritts. */
	@FunctionalInterface
	public interface Join {
		void onPlayReady(ServerGamePacketListenerImpl handler, java.util.function.Consumer<Object> sender,
				MinecraftServer server);
	}

	/** Das Ereignis des Austritts. */
	@FunctionalInterface
	public interface Disconnect {
		void onPlayDisconnect(ServerGamePacketListenerImpl handler, MinecraftServer server);
	}

	/** Das Ereignis, dem man sich anmelden kann - fuer die drei Werte des Ereignisses. */
	public static final class JoinEvent {
		public void register(Join listener) {}
	}

	/** Das Ereignis des Austritts, an dem man sich anmelden kann. */
	public static final class DisconnectEvent {
		public void register(Disconnect listener) {}
	}

	/** Die Verbindung eines Spielers zum Server. */
	public static class ServerGamePacketListenerImpl {
		public ServerPlayer getPlayer() { return null; }
	}
}
EOF

# --- Die Befehle des Servers -------------------------------------------------
cat > "$SRC"/com/mojang/brigadier/Command.java <<'EOF'
package com.mojang.brigadier;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

/** Ein Befehl, der ausgefuehrt wird. */
@FunctionalInterface
public interface Command<S> {
	int run(CommandContext<S> context) throws CommandSyntaxException;
}
EOF

cat > "$SRC"/com/mojang/brigadier/CommandDispatcher.java <<'EOF'
package com.mojang.brigadier;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

/** Der Verteiler der Befehle. */
public class CommandDispatcher<S> {
	public void register(LiteralArgumentBuilder<S> builder) {}
}
EOF

cat > "$SRC"/com/mojang/brigadier/builder/LiteralArgumentBuilder.java <<'EOF'
package com.mojang.brigadier.builder;

import java.util.function.Function;

import com.mojang.brigadier.CommandDispatcher;

/** Ein Teil eines Befehls. */
public class LiteralArgumentBuilder<S> {
	public LiteralArgumentBuilder<S> then(LiteralArgumentBuilder<S> child) { return this; }

	public LiteralArgumentBuilder<S> then(RequiredArgumentBuilder<S, ?> child) { return this; }

	public LiteralArgumentBuilder<S> executes(
			com.mojang.brigadier.Command<S> run) {
		return this;
	}
}
EOF

cat > "$SRC"/com/mojang/brigadier/builder/RequiredArgumentBuilder.java <<'EOF'
package com.mojang.brigadier.builder;

import java.util.function.Function;

import com.mojang.brigadier.context.CommandContext;

/** Ein Teil eines Befehls, der ein Argument braucht. */
public class RequiredArgumentBuilder<S, T> {
	public RequiredArgumentBuilder<S, T> executes(
			com.mojang.brigadier.Command<S> run) {
		return this;
	}

	/** Der Befehl, der die Ausnahme beim Ausfuehren zulaesst. */
	public interface Command<S> {
		int run(CommandContext<S> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException;
	}
}
EOF

cat > "$SRC"/com/mojang/brigadier/arguments/Argument.java <<'EOF'
package com.mojang.brigadier.arguments;

/** Ein Argument eines Befehls. */
public abstract class Argument<T> {
}
EOF

cat > "$SRC"/com/mojang/brigadier/context/CommandContext.java <<'EOF'
package com.mojang.brigadier.context;

/** Der Zusammenhang, in dem ein Befehl ausgefuehrt wird. */
public class CommandContext<S> {
	public S getSource() { return null; }
}
EOF

cat > "$SRC"/com/mojang/brigadier/exceptions/CommandSyntaxException.java <<'EOF'
package com.mojang.brigadier.exceptions;

/** Ein Fehler in der Schreibweise eines Befehls. */
public class CommandSyntaxException extends Exception {
	private static final long serialVersionUID = 1L;
}
EOF

cat > "$SRC"/net/minecraft/commands/Commands.java <<'EOF'
package net.minecraft.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;

/** Die Befehle des Spiels. */
public class Commands {
	/** Wie die Befehle gesammelt werden. */
	public enum CommandSelection {
		ALL
	}

	public static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
		return new LiteralArgumentBuilder<>();
	}

	public static RequiredArgumentBuilder<CommandSourceStack, ?> argument(String name,
			com.mojang.brigadier.arguments.Argument<?> argument) {
		return new RequiredArgumentBuilder<>();
	}
}
EOF

cat > "$SRC"/net/minecraft/commands/CommandBuildContext.java <<'EOF'
package net.minecraft.commands;

/** Der Zusammenhang, in dem die Befehle gebaut werden. */
public class CommandBuildContext {
}
EOF

cat > "$SRC"/net/minecraft/commands/arguments/EntityArgument.java <<'EOF'
package net.minecraft.commands.arguments;

import com.mojang.brigadier.arguments.Argument;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/** Das Argument, das einen Spieler nennt. */
public class EntityArgument extends Argument<ServerPlayer> {
	public static EntityArgument player() { return new EntityArgument(); }

	public static ServerPlayer getPlayer(CommandContext<CommandSourceStack> context, String name) {
		return null;
	}
}
EOF

cat > "$SRC"/net/minecraft/server/permissions/PermissionSource.java <<'EOF'
package net.minecraft.server.permissions;

/** Die Rechte einer Quelle im Spiel. */
public interface PermissionSource {
	boolean hasPermission(Permission permission);
}
EOF

cat > "$SRC"/net/minecraft/server/permissions/Permission.java <<'EOF'
package net.minecraft.server.permissions;

/** Eine Berechtigung im Spiel. */
public interface Permission {
	/** Die Berechtigung einer bestimmten Stufe. */
	record HasCommandLevel(PermissionLevel level) implements Permission {
	}
}
EOF

cat > "$SRC"/net/minecraft/server/permissions/PermissionLevel.java <<'EOF'
package net.minecraft.server.permissions;

/** Die Stufen der Berechtigung im Spiel. */
public enum PermissionLevel {
	VISITOR,
	MODERATOR,
	GAMEMASTERS,
	OWNERS
}
EOF

# --- JUnit ---
cat > "$SRC"/org/junit/jupiter/api/Test.java <<'EOF'  
package org.junit.jupiter.api;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Test {
}
EOF

cat > "$SRC"/org/junit/jupiter/api/BeforeEach.java <<'EOF'
package org.junit.jupiter.api;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface BeforeEach {
}
EOF

cat > "$SRC"/org/junit/jupiter/api/AfterEach.java <<'EOF'
package org.junit.jupiter.api;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AfterEach {
}
EOF

cat > "$SRC"/org/junit/jupiter/api/Assertions.java <<'EOF'
package org.junit.jupiter.api;

public class Assertions {
	public interface Executable {
		void execute() throws Throwable;
	}

	public static void assertTrue(boolean b) { if (!b) { throw new AssertionError("expected true"); } }
	public static void assertTrue(boolean b, String m) { if (!b) { throw new AssertionError(m); } }
	public static void assertFalse(boolean b) { if (b) { throw new AssertionError("expected false"); } }
	public static void assertFalse(boolean b, String m) { if (b) { throw new AssertionError(m); } }
	public static void assertEquals(Object a, Object b) {
		if (a == null ? b != null : !a.equals(b)) {
			throw new AssertionError("expected <" + a + "> but was <" + b + ">");
		}
	}
	public static void assertEquals(Object a, Object b, String m) {
		if (a == null ? b != null : !a.equals(b)) {
			throw new AssertionError(m + " expected <" + a + "> but was <" + b + ">");
		}
	}
	public static void assertEquals(int a, int b) {
		if (a != b) { throw new AssertionError("expected <" + a + "> but was <" + b + ">"); }
	}
	public static void assertEquals(int a, int b, String m) {
		if (a != b) { throw new AssertionError(m); }
	}
	public static void assertEquals(long a, long b) {
		if (a != b) { throw new AssertionError("expected <" + a + "> but was <" + b + ">"); }
	}
	public static void assertEquals(long a, long b, String m) {
		if (a != b) { throw new AssertionError(m); }
	}
	public static void assertEquals(double a, double b) {
		if (Double.compare(a, b) != 0) { throw new AssertionError("expected <" + a + "> but was <" + b + ">"); }
	}
	public static void assertEquals(double a, double b, double delta) {
		if (Math.abs(a - b) > delta) { throw new AssertionError("expected <" + a + "> but was <" + b + ">"); }
	}
	public static void assertNotEquals(Object a, Object b) {
		if (a == null ? b == null : a.equals(b)) {
			throw new AssertionError("expected not <" + a + ">");
		}
	}
	public static void assertNotEquals(Object a, Object b, String m) {
		if (a == null ? b == null : a.equals(b)) { throw new AssertionError(m); }
	}
	public static void assertSame(Object a, Object b) {
		if (a != b) { throw new AssertionError("expected the same <" + a + "> but was <" + b + ">"); }
	}
	public static void assertNotSame(Object a, Object b) {
		if (a == b) { throw new AssertionError("expected not the same <" + a + ">"); }
	}
	public static void assertArrayEquals(byte[] a, byte[] b) {
		if (!java.util.Arrays.equals(a, b)) {
			throw new AssertionError("the arrays are not equal");
		}
	}
	public static void assertArrayEquals(Object[] a, Object[] b) {
		if (!java.util.Arrays.equals(a, b)) {
			throw new AssertionError("the arrays are not equal");
		}
	}
	public static void assertNull(Object o) { if (o != null) { throw new AssertionError("expected null"); } }
	public static void assertNull(Object o, String m) { if (o != null) { throw new AssertionError(m); } }
	public static void assertNotNull(Object o) { if (o == null) { throw new AssertionError("expected not null"); } }
	public static void assertNotNull(Object o, String m) { if (o == null) { throw new AssertionError(m); } }
	public static void fail(String m) { throw new AssertionError(m); }
	public static void fail() { throw new AssertionError("failed"); }
	public static <T extends Throwable> T assertThrows(Class<T> type, Executable e) {
		try {
			e.execute();
		} catch (Throwable t) {
			if (type.isInstance(t)) { return type.cast(t); }
			throw new AssertionError("expected " + type.getName() + " but was " + t);
		}
		throw new AssertionError("expected " + type.getName() + " but nothing was thrown");
	}
	public static void assertDoesNotThrow(Executable e) {
		try {
			e.execute();
		} catch (Throwable t) {
			throw new AssertionError("something was thrown: " + t);
		}
	}
}
EOF

echo "Die Stubs liegen in $SRC"
echo "Zum Uebersetzen wird ein Java-Compiler gebraucht, zum Beispiel:"
echo "    ECJ=/pfad/zu/ecj.jar"
echo "    JAVA=/pfad/zu/java"
echo
echo "Die Stubs decken den Client und die gemeinsamen Klassen ab. Der Server-Ordner"
echo "braucht das echte Minecraft - der normale Gradle-Build laeuft ueber die"
echo "tatsaechlichen Abhaengigkeiten und ist die Massnahme, die zaehlt."
