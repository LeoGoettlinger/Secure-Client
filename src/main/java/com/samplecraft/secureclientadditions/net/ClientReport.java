package com.samplecraft.secureclientadditions.net;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Reads the report of the client.
 *
 * <p>The server has to know what the client found. The report is a piece of JSON that
 * the client sends; the server reads it, checks it against the allow list and keeps
 * what it needs.</p>
 *
 * <p>This reading lives in its own class, apart from the server itself: it needs no
 * Minecraft, and it can therefore be checked with a test. The fields of the report
 * change whenever the client learns something new - a forgotten field would be
 * noticed by the compiler here, and not only by the server at runtime.</p>
 */
public final class ClientReport {
	/** The name of the field with the list of the mods. */
	private static final String FIELD_MODS = "mods";

	/** The name of the field with the findings of the check. */
	private static final String FIELD_FINDINGS = "findings";

	/** The name of the field with the version of the protocol. */
	private static final String FIELD_PROTOCOL = "protocol";

	/** The names of the four lists that a complete report has to have. */
	private static final List<String> REQUIRED_LISTS =
			List.of("mods", "resourcePacks", "shaders", "agents");

	private ClientReport() {
	}

	/**
	 * The version of the protocol that the client speaks.
	 *
	 * @param report the report of the client
	 * @return the version, or an empty string when the client did not name one
	 */
	public static String protocol(JsonObject report) {
		return report == null ? "" : string(report, FIELD_PROTOCOL);
	}

	/**
	 * Whether the report is complete.
	 *
	 * <p>A complete report names the mods, the resource packs, the shaders and the
	 * injections - all four lists. A report that leaves one of them out does not say
	 * that the player has none of them, it says nothing at all about them. The server
	 * cannot check what it does not know, and a player whose installation cannot be
	 * checked may not play.</p>
	 *
	 * @param report the report of the client
	 * @return whether the report has all four lists
	 */
	public static boolean isComplete(JsonObject report) {
		if (report == null) {
			return false;
		}

		for (String name : REQUIRED_LISTS) {
			JsonElement element = report.get(name);

			if (element == null || !element.isJsonArray()) {
				return false;
			}
		}

		return true;
	}

	/**
	 * Whether the client speaks the protocol that the server understands.
	 *
	 * @param report the report of the client
	 * @return whether the protocol is the right one
	 */
	public static boolean speaksProtocol(JsonObject report) {
		return ModReportPayload.PROTOCOL_VERSION.equals(protocol(report).trim());
	}

	/** The version of the protocol that this server understands. */
	public static String expectedProtocol() {
		return ModReportPayload.PROTOCOL_VERSION;
	}

	/**
	 * Reads the report of the client.
	 *
	 * @param json the report as it came from the client
	 * @return the report, or {@code null} when it cannot be read
	 */
	public static JsonObject parse(String json) {
		try {
			JsonElement element = JsonParser.parseString(json);

			return element instanceof JsonObject object ? object : null;
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * Reads the list of the mods out of the report.
	 *
	 * @param report the report of the client
	 * @return the mods of the report
	 */
	public static List<ModReportPayload.ModInfo> mods(JsonObject report) {
		List<ModReportPayload.ModInfo> mods = new ArrayList<>();

		if (report == null) {
			return mods;
		}

		JsonElement element = report.get(FIELD_MODS);

		if (element == null) {
			return mods;
		}

		JsonArray array;

		try {
			array = element.getAsJsonArray();
		} catch (Exception e) {
			return mods;
		}

		if (array == null) {
			return mods;
		}

		for (int i = 0; i < array.size(); i++) {
			JsonElement entry = array.get(i);

			if (!(entry instanceof JsonObject object)) {
				continue;
			}

			// Der Name der Datei gehoert in den Report: die Allowlist kann eine Datei
			// benennen und nicht nur eine Mod. Nur so weiss der Server, ob die Datei auf
			// der Platte die erlaubte ist.
			mods.add(new ModReportPayload.ModInfo(string(object, "id"), string(object, "name"),
					string(object, "version"), string(object, "sha256"), string(object, "owner"),
					string(object, "file")));
		}

		return mods;
	}

	/**
	 * Reads the findings of the check out of the report.
	 *
	 * <p>They say what the client did with every file: a file of the player that is not
	 * allowed was renamed ({@code BLOCK}), a file that the launcher manages was only
	 * reported ({@code REPORT}). The server needs that to tell the player the truth: a
	 * file that was only reported was <em>not</em> blocked.</p>
	 *
	 * @param report the report of the client
	 * @return the findings of the check
	 */
	/**
	 * Reads the resource packs out of the report.
	 *
	 * @param report the report of the client
	 * @return the resource packs of the player
	 */
	public static List<ModReportPayload.ArtefactInfo> resourcePacks(JsonObject report) {
		return artefacts(report, "resourcePacks");
	}

	/**
	 * Reads the shaders out of the report.
	 *
	 * @param report the report of the client
	 * @return the shaders of the player
	 */
	public static List<ModReportPayload.ArtefactInfo> shaders(JsonObject report) {
		return artefacts(report, "shaders");
	}

	/**
	 * Reads the injections out of the report.
	 *
	 * @param report the report of the client
	 * @return the injections of the player
	 */
	public static List<ModReportPayload.ArtefactInfo> agents(JsonObject report) {
		return artefacts(report, "agents");
	}

	/**
	 * Reads a list of files out of the report.
	 *
	 * @param report the report of the client
	 * @param name the name of the list
	 * @return the files of the player
	 */
	private static List<ModReportPayload.ArtefactInfo> artefacts(JsonObject report, String name) {
		List<ModReportPayload.ArtefactInfo> artefacts = new ArrayList<>();

		if (report == null) {
			return artefacts;
		}

		JsonElement element = report.get(name);

		if (element == null) {
			return artefacts;
		}

		JsonArray array;

		try {
			array = element.getAsJsonArray();
		} catch (Exception e) {
			return artefacts;
		}

		if (array == null) {
			return artefacts;
		}

		for (int i = 0; i < array.size(); i++) {
			JsonElement entry = array.get(i);

			if (!(entry instanceof JsonObject object)) {
				continue;
			}

			artefacts.add(new ModReportPayload.ArtefactInfo(string(object, "kind"),
					string(object, "name"), string(object, "version"), string(object, "sha256"),
					string(object, "owner"), string(object, "file")));
		}

		return artefacts;
	}

	public static List<ModReportPayload.Finding> findings(JsonObject report) {
		List<ModReportPayload.Finding> findings = new ArrayList<>();

		if (report == null) {
			return findings;
		}

		JsonElement element = report.get(FIELD_FINDINGS);

		if (element == null) {
			return findings;
		}

		JsonArray array;

		try {
			array = element.getAsJsonArray();
		} catch (Exception e) {
			return findings;
		}

		if (array == null) {
			return findings;
		}

		for (int i = 0; i < array.size(); i++) {
			JsonElement entry = array.get(i);

			if (!(entry instanceof JsonObject object)) {
				continue;
			}

			findings.add(new ModReportPayload.Finding(string(object, "kind"), string(object, "id"),
					string(object, "name"), string(object, "version"), string(object, "sha256"),
					string(object, "owner"), string(object, "action"), string(object, "reason"),
					string(object, "path")));
		}

		return findings;
	}

	/**
	 * Reads a text out of the report.
	 *
	 * @param object the piece of the report
	 * @param key the name of the field
	 * @return the text, or an empty text when the field is missing
	 */
	public static String string(JsonObject object, String key) {
		JsonElement element = object.get(key);

		if (element == null) {
			return "";
		}

		try {
			String value = element.getAsString();
			return value == null ? "" : value;
		} catch (Exception e) {
			return "";
		}
	}
}
