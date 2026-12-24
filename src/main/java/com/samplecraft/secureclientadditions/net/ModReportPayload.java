package com.samplecraft.secureclientadditions.net;

import java.nio.charset.StandardCharsets;
import java.util.List;

import io.netty.buffer.ByteBuf;

import com.samplecraft.secureclientadditions.SecureClientAdditions;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The report of the client about its own installation.
 *
 * <p>The client sends it after the check, so that the server knows what is really in the
 * game of the player - and not only what the client says about itself. The report names
 * every loaded mod with its version and its hash and says who owns it. The server compares
 * that with the allow list of the mod pack and acts when a mod of the player is not
 * allowed.</p>
 *
 * <p>The report is a json object:</p>
 *
 * <pre>
 * {
 *   "username": "Sample_Craft",
 *   "status": "checks-ok",
 *   "modVersion": "1.1.6",
 *   "clientVersion": "26.3",
 *   "mods": [ { "id": "sodium", "name": "Sodium", "version": "0.6.0",
 *               "sha256": "...", "owner": "Launcher" } ],
 *   "findings": [ { "kind": "Mod", "id": "hackclient", "name": "Hack Client",
 *                   "version": "1.0.0", "sha256": "...", "owner": "Spieler",
 *                   "action": "gesperrt", "reason": "nicht auf der Allowlist",
 *                   "path": "..." } ]
 * }
 * </pre>
 *
 * <p>The payload is written without a length in front of it, so that the server of the mod
 * pack reads the json the same way the official NoRisk Client server API does - see
 * {@link NoRiskPayload}.</p>
 */
public record ModReportPayload(String json) implements CustomPacketPayload {
	/** The channel of the report. */
	public static final Identifier CHANNEL =
			Identifier.fromNamespaceAndPath(SecureClientAdditions.MOD_ID, "mod_report");

	/**
	 * The version of the report.
	 *
	 * <p>The server needs to know whether the client speaks the protocol that the server
	 * understands. A client of an older version does not name the resource packs, the
	 * shaders and the injections - the server could not check the whole installation and
	 * would let a file through that it should not let through.</p>
	 *
	 * <p>The version is part of the report and therefore part of the proof: a client
	 * cannot pretend to speak a newer protocol than it does. A report of an old client
	 * could be changed on the way so that it looks like a new one - with the version in
	 * the proof, such a change is noticed.</p>
	 */
	public static final String PROTOCOL_VERSION = "2";

	/** The type of the payload. */
	public static final CustomPacketPayload.Type<ModReportPayload> TYPE =
			new CustomPacketPayload.Type<>(CHANNEL);

	/** The codec writes the json as raw utf8 bytes. */
	public static final StreamCodec<ByteBuf, ModReportPayload> CODEC = new StreamCodec<ByteBuf, ModReportPayload>() {
		@Override
		public ModReportPayload decode(ByteBuf buffer) {
			byte[] bytes = new byte[buffer.readableBytes()];
			buffer.readBytes(bytes);

			return new ModReportPayload(new String(bytes, StandardCharsets.UTF_8));
		}

		@Override
		public void encode(ByteBuf buffer, ModReportPayload payload) {
			buffer.writeBytes(payload.json().getBytes(StandardCharsets.UTF_8));
		}
	};

	/**
	 * The status of a report.
	 */
	public enum Status {
		/** Everything fits the allow list. */
		OK("checks-ok"),

		/** Something was found that is only reported - the files of the launcher. */
		REPORTED("checks-reported"),

		/** A file of the player was blocked. */
		BLOCKED("checks-blocked"),

		/** Something could not be blocked - the game was stopped. */
		FAILED("checks-failed");

		private final String id;

		Status(String id) {
			this.id = id;
		}

		public String id() {
			return this.id;
		}
	}

	/**
	 * A mod of the running game.
	 *
	 * @param id the id of the mod
	 * @param name the name of the mod
	 * @param version the version of the mod
	 * @param sha256 the hash of the file the mod was loaded from
	 * @param owner who owns the file of the mod
	 * @param file the name of the file the mod was loaded from
	 */
	public record ModInfo(String id, String name, String version, String sha256, String owner,
			String file) {
		/**
		 * Whether the mod was loaded from a file whose hash is known.
		 *
		 * <p>Without a hash the server cannot compare the file with the allow list.</p>
		 *
		 * @return whether the hash is known
		 */
		public boolean hasHash() {
			return sha256 != null && !sha256.isBlank();
		}

		/**
		 * Whether the name of the file is known.
		 *
		 * <p>The name of the file belongs to the report, because the allow list may
		 * name a file and not only a mod. Only with the name of the file the server
		 * can tell whether the file on the disk is the file that the allow list
		 * allows.</p>
		 *
		 * @return whether the name of the file is known
		 */
		public boolean hasFile() {
			return file != null && !file.isBlank();
		}
	}

	/**
	 * A resource pack, a shader or an injection that the player has.
	 *
	 * <p>The report names them as well as the mods, so that the server can check them too.
	 * The client only reports them - it never manages the files of the player.</p>
	 *
	 * @param kind what kind of file it is
	 * @param name the name of the file
	 * @param version the version of the file
	 * @param sha256 the hash of the file
	 * @param owner who owns the file
	 * @param file the name of the file in the game directory
	 */
	public record ArtefactInfo(String kind, String name, String version, String sha256, String owner,
			String file) {
		/** Whether the hash of the file is known. */
		public boolean hasHash() {
			return sha256 != null && !sha256.isBlank();
		}

		/** Whether the name of the file is known. */
		public boolean hasFile() {
			return file != null && !file.isBlank();
		}
	}

	/**
	 * A finding of the check.
	 *
	 * @param kind the kind of the artefact
	 * @param id the id of the artefact
	 * @param name the name of the artefact
	 * @param version the version of the artefact
	 * @param sha256 the hash of the file
	 * @param owner who owns the file
	 * @param action what the client did with the file
	 * @param reason what the check found
	 * @param path the path of the file
	 */
	public record Finding(String kind, String id, String name, String version, String sha256,
			String owner, String action, String reason, String path) {
	}

	/**
	 * Builds the report of the client.
	 *
	 * @param username the name of the player
	 * @param status what the check found
	 * @param modVersion the version of the mod
	 * @param clientVersion the version of the game
	 * @param mods the mods that are loaded
	 * @param findings the findings of the check
	 * @return the payload
	 */
	public static ModReportPayload report(String username, Status status, String modVersion,
			String clientVersion, List<ModInfo> mods, List<Finding> findings) {
		return report(username, status, modVersion, clientVersion, mods, findings, "", "");
	}

	/**
	 * Builds the report of the client.
	 *
	 * @param username the name of the player
	 * @param status what the check found
	 * @param modVersion the version of the mod
	 * @param clientVersion the version of the game
	 * @param mods the mods that are loaded
	 * @param findings the findings of the check
	 * @param nonce the random number of the server
	 * @param proof the hash of the random number and the list of the mods
	 * @return the payload
	 */
	public static ModReportPayload report(String username, Status status, String modVersion,
			String clientVersion, List<ModInfo> mods, List<Finding> findings, String nonce, String proof) {
		return report(username, status, modVersion, clientVersion, mods, findings, nonce, proof,
				List.of(), List.of(), List.of());
	}

	/**
	 * Builds the report of the client with the resource packs, the shaders and the
	 * injections.
	 *
	 * <p>The three lists let the server check the whole installation of the player and not
	 * only the mods. The client only reports - it never deletes a file of the player.</p>
	 *
	 * @param username the name of the player
	 * @param status what the check found
	 * @param modVersion the version of the mod
	 * @param clientVersion the version of the game
	 * @param mods the mods that are loaded
	 * @param findings the findings of the check
	 * @param nonce the random number of the server
	 * @param proof the hash of the random number and the list of the mods
	 * @param resourcePacks the resource packs of the player
	 * @param shaders the shaders of the player
	 * @param agents the injections of the player
	 * @return the payload
	 */
	public static ModReportPayload report(String username, Status status, String modVersion,
			String clientVersion, List<ModInfo> mods, List<Finding> findings, String nonce, String proof,
			List<ArtefactInfo> resourcePacks, List<ArtefactInfo> shaders, List<ArtefactInfo> agents) {
		StringBuilder builder = new StringBuilder();
		builder.append("{\"username\":\"").append(escape(username)).append("\"");
		builder.append(",\"status\":\"").append(escape(status.id())).append("\"");
		builder.append(",\"nonce\":\"").append(escape(nonce)).append("\"");
		builder.append(",\"proof\":\"").append(escape(proof)).append("\"");
		builder.append(",\"modVersion\":\"").append(escape(modVersion)).append("\"");
		builder.append(",\"clientVersion\":\"").append(escape(clientVersion)).append("\"");
		builder.append(",\"protocol\":\"").append(escape(PROTOCOL_VERSION)).append("\"");
		builder.append(",\"mods\":[");

		for (int i = 0; i < mods.size(); i++) {
			ModInfo mod = mods.get(i);

			if (i > 0) {
				builder.append(',');
			}

			builder.append("{\"id\":\"").append(escape(mod.id())).append("\"");
			builder.append(",\"name\":\"").append(escape(mod.name())).append("\"");
			builder.append(",\"version\":\"").append(escape(mod.version())).append("\"");
			builder.append(",\"sha256\":\"").append(escape(mod.sha256())).append("\"");
			builder.append(",\"owner\":\"").append(escape(mod.owner())).append("\"");
			builder.append(",\"file\":\"").append(escape(mod.file())).append("\"}");
		}

		builder.append("],\"resourcePacks\":");
		artefacts(builder, resourcePacks);

		builder.append(",\"shaders\":");
		artefacts(builder, shaders);

		builder.append(",\"agents\":");
		artefacts(builder, agents);

		builder.append(",\"findings\":[");

		for (int i = 0; i < findings.size(); i++) {
			Finding finding = findings.get(i);

			if (i > 0) {
				builder.append(',');
			}

			builder.append("{\"kind\":\"").append(escape(finding.kind())).append("\"");
			builder.append(",\"id\":\"").append(escape(finding.id())).append("\"");
			builder.append(",\"name\":\"").append(escape(finding.name())).append("\"");
			builder.append(",\"version\":\"").append(escape(finding.version())).append("\"");
			builder.append(",\"sha256\":\"").append(escape(finding.sha256())).append("\"");
			builder.append(",\"owner\":\"").append(escape(finding.owner())).append("\"");
			builder.append(",\"action\":\"").append(escape(finding.action())).append("\"");
			builder.append(",\"reason\":\"").append(escape(finding.reason())).append("\"");
			builder.append(",\"path\":\"").append(escape(finding.path())).append("\"}");
		}

		builder.append("]}");

		return new ModReportPayload(builder.toString());
	}

	/** Writes a list of artefacts into the json. */
	private static void artefacts(StringBuilder builder, List<ArtefactInfo> artefacts) {
		builder.append('[');

		List<ArtefactInfo> list = artefacts == null ? List.<ArtefactInfo>of() : artefacts;

		for (int i = 0; i < list.size(); i++) {
			ArtefactInfo artefact = list.get(i);

			if (i > 0) {
				builder.append(',');
			}

			builder.append("{\"kind\":\"").append(escape(artefact.kind())).append("\"");
			builder.append(",\"name\":\"").append(escape(artefact.name())).append("\"");
			builder.append(",\"version\":\"").append(escape(artefact.version())).append("\"");
			builder.append(",\"sha256\":\"").append(escape(artefact.sha256())).append("\"");
			builder.append(",\"owner\":\"").append(escape(artefact.owner())).append("\"");
			builder.append(",\"file\":\"").append(escape(artefact.file())).append("\"}");
		}

		builder.append(']');
	}

	/** Makes a text safe for the json. */
	private static String escape(String value) {
		if (value == null) {
			return "";
		}

		return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
	}

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	/**
	 * Registers the payload. The report is sent by the client, the registration is needed on
	 * both sides because the client and the server run the same jar.
	 */
	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
	}
}
