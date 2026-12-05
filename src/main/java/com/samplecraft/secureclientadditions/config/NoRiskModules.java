package com.samplecraft.secureclientadditions.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The NoRisk Client modules that a server is allowed to switch off.
 *
 * <p>The NoRisk Client is a utility client with cosmetics, emotes, animations and comfort
 * modules - it is not a cheat client. The list below mirrors the enum
 * {@code gg.norisk.core.payloads.models.Modules} of the official
 * <a href="https://github.com/NoRiskClient/nrc-server-api">NoRisk Server API</a>, which is the
 * supported way for a server to deactivate modules on a client.</p>
 *
 * <p>The mod pack may use the name of the enum ({@code ZOOM}), the name of the module
 * ({@code ZoomModule}) or a loose spelling ({@code zoom module}). Everything is normalised to the
 * name of the enum, because that is what is sent over the network.</p>
 *
 * <p>The enum of the server API was renamed in the commit {@code 512777fe6}: the four constants
 * {@code FULL_BRIGHT_MODULE}, {@code ZOOM_MODULE}, {@code FREE_LOOK_MODULE} and
 * {@code NO_FOG_MODULE} are now called {@code FULL_BRIGHT}, {@code ZOOM}, {@code FREE_LOOK} and
 * {@code NO_FOG}. The old names are still accepted as input, so that mod packs written for an
 * older version of the API keep working, but they are normalised to the new names.</p>
 */
public final class NoRiskModules {
	/** The module names of the official server API, in the order of the enum. */
	public static final List<String> ALL = List.of(
			"FOV_CHANGER",
			"FULL_BRIGHT",
			"ZOOM",
			"FREE_LOOK",
			"NO_FOG",
			"ARROW_TRAIL",
			"PACK_TWEAKS",
			"ITEM_MODEL",
			"AUTO_TEXT",
			"ITEM_HIGHLIGHTER",
			"TNT_TIMER",
			"WEATHER_CHANGER",
			"TIME_CHANGER"
	);

	/** All spellings that are accepted for a module, mapped to the name of the enum. */
	private static final Map<String, String> ALIASES = new LinkedHashMap<>();

	static {
		register("FOV_CHANGER", "FovChanger", "Fov");
		register("FULL_BRIGHT", "FullBrightModule", "FullBright", "FULL_BRIGHT_MODULE");
		register("ZOOM", "ZoomModule", "Zoom", "ZOOM_MODULE");
		register("FREE_LOOK", "FreeLookModule", "FreeLook", "FREE_LOOK_MODULE");
		register("NO_FOG", "NoFogModule", "NoFog", "NO_FOG_MODULE");
		register("ARROW_TRAIL", "ArrowTrail");
		register("PACK_TWEAKS", "PackTweaks");
		register("ITEM_MODEL", "ItemModel");
		register("AUTO_TEXT", "AutoText");
		register("ITEM_HIGHLIGHTER", "ItemHighlighter");
		register("TNT_TIMER", "TntTimer");
		register("WEATHER_CHANGER", "WeatherChanger");
		register("TIME_CHANGER", "TimeChanger");
	}

	private NoRiskModules() {
	}

	private static void register(String canonical, String... aliases) {
		ALIASES.put(normalize(canonical), canonical);

		for (String alias : aliases) {
			ALIASES.put(normalize(alias), canonical);
		}
	}

	private static String normalize(String value) {
		StringBuilder builder = new StringBuilder();

		for (char c : value.toLowerCase(Locale.ROOT).toCharArray()) {
			if (Character.isLetterOrDigit(c)) {
				builder.append(c);
			}
		}

		return builder.toString();
	}

	/** The name of the enum for a module, if the module is known. */
	public static Optional<String> canonical(String name) {
		if (name == null || name.isBlank()) {
			return Optional.empty();
		}

		return Optional.ofNullable(ALIASES.get(normalize(name)));
	}

	/**
	 * The names of the enum for a list of modules. Unknown modules are skipped, the order of the
	 * list is kept.
	 */
	public static List<String> canonicalAll(List<String> names) {
		List<String> result = new ArrayList<>();

		if (names == null) {
			return result;
		}

		for (String name : names) {
			canonical(name).ifPresent(value -> {
				if (!result.contains(value)) {
					result.add(value);
				}
			});
		}

		return result;
	}
}
