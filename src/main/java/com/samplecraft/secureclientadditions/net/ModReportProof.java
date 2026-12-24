package com.samplecraft.secureclientadditions.net;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The proof that a report belongs to the connection it was sent in.
 *
 * <p>The server sends a random number when the player joins. The client answers with its
 * report and the proof: the hash of the random number together with the list of the mods
 * that are really loaded. The server computes the hash itself and compares it.</p>
 *
 * <p>Two things follow from that:</p>
 *
 * <ul>
 *   <li>A report that was recorded cannot be used a second time - the random number of
 *       every connection is different, and the server only accepts the report that answers
 *       the number it has just sent.</li>
 *   <li>The list of the mods belongs to the report: a report whose list was changed after
 *       the fact does not have the right proof any more.</li>
 * </ul>
 *
 * <p>What the proof does <em>not</em> do: it does not prove that the client tells the
 * truth. A client that was written by an attacker can lie about its mods - only the
 * behaviour of the player on the server can show that. The proof makes the report
 * untamperable on the way, nothing more.</p>
 */
public final class ModReportProof {
	private ModReportProof() {
	}

	/**
	 * The text the hash is built from.
	 *
	 * <p>The mods are sorted by their id, so that the order in which the client found them
	 * does not matter. The owner is not part of the text: the server checks the list of the
	 * mods itself and does not take the claim of the client for it.</p>
	 *
	 * <p>The name of the file <em>is</em> part of the text. The allow list may name a
	 * file and not only a mod - the name of the file decides whether the file on the
	 * disk is the file that the allow list allows. A name that is not covered by the
	 * proof could be changed on the way, and the server would then check a file that
	 * the client never reported.</p>
	 *
	 * @param nonce the random number of the server
	 * @param mods the mods that are loaded
	 * @return the text
	 */
	public static String text(String nonce, List<ModReportPayload.ModInfo> mods) {
		return text(nonce, mods, List.of(), List.of(), List.of());
	}

	/**
	 * The text the hash is built from, with the resource packs, the shaders and the
	 * injections.
	 *
	 * <p>The artefacts belong to the proof for the same reason as the file name of a mod:
	 * the allow list may name a file, and a name that is not covered by the proof could be
	 * changed on the way. The server would then check a file that the client never
	 * reported.</p>
	 *
	 * @param nonce the random number of the server
	 * @param mods the mods that are loaded
	 * @param resourcePacks the resource packs of the player
	 * @param shaders the shaders of the player
	 * @param agents the injections of the player
	 * @return the text
	 */
	public static String text(String nonce, List<ModReportPayload.ModInfo> mods,
			List<ModReportPayload.ArtefactInfo> resourcePacks,
			List<ModReportPayload.ArtefactInfo> shaders,
			List<ModReportPayload.ArtefactInfo> agents) {
		List<ModReportPayload.ModInfo> sorted = new ArrayList<>();

		if (mods != null) {
			sorted.addAll(mods);
		}

		sorted.sort(Comparator.comparing(mod -> mod.id() == null ? "" : mod.id(),
				Comparator.nullsFirst(String::compareTo)));

		StringBuilder builder = new StringBuilder();
		builder.append(nonce == null ? "" : nonce);

		for (ModReportPayload.ModInfo mod : sorted) {
			builder.append('|').append(mod.id() == null ? "" : mod.id());
			builder.append(':').append(mod.sha256() == null ? "" : mod.sha256());
			builder.append(':').append(mod.file() == null ? "" : mod.file());
		}

		artefacts(builder, "pack", resourcePacks);
		artefacts(builder, "shader", shaders);
		artefacts(builder, "agent", agents);

		return builder.toString();
	}

	/** Writes a list of artefacts into the text of the proof. */
	private static void artefacts(StringBuilder builder, String what,
			List<ModReportPayload.ArtefactInfo> artefacts) {
		List<ModReportPayload.ArtefactInfo> sorted = new ArrayList<>();

		if (artefacts != null) {
			sorted.addAll(artefacts);
		}

		sorted.sort(Comparator.comparing(artefact -> artefact.name() == null ? "" : artefact.name(),
				Comparator.nullsFirst(String::compareTo)));

		for (ModReportPayload.ArtefactInfo artefact : sorted) {
			builder.append('|').append(what);
			builder.append(':').append(artefact.name() == null ? "" : artefact.name());
			builder.append(':').append(artefact.sha256() == null ? "" : artefact.sha256());
			builder.append(':').append(artefact.version() == null ? "" : artefact.version());
			builder.append(':').append(artefact.file() == null ? "" : artefact.file());
		}
	}

	/**
	 * The proof of a report.
	 *
	 * @param nonce the random number of the server
	 * @param mods the mods that are loaded
	 * @return the hash of the text, or an empty string if it could not be computed
	 */
	public static String compute(String nonce, List<ModReportPayload.ModInfo> mods) {
		return compute(nonce, mods, List.of(), List.of(), List.of());
	}

	/**
	 * The proof of a report, with the resource packs, the shaders and the injections.
	 *
	 * @param nonce the random number of the server
	 * @param mods the mods that are loaded
	 * @param resourcePacks the resource packs of the player
	 * @param shaders the shaders of the player
	 * @param agents the injections of the player
	 * @return the hash of the text
	 */
	public static String compute(String nonce, List<ModReportPayload.ModInfo> mods,
			List<ModReportPayload.ArtefactInfo> resourcePacks,
			List<ModReportPayload.ArtefactInfo> shaders,
			List<ModReportPayload.ArtefactInfo> agents) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");

			return java.util.HexFormat.of().formatHex(digest.digest(text(nonce, mods,
					resourcePacks, shaders, agents).getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			return "";
		}
	}

	/**
	 * Whether the proof of a report is the right one.
	 *
	 * @param nonce the random number the server sent
	 * @param mods the mods the client reported
	 * @param proof the proof the client sent
	 * @return whether the proof fits
	 */
	public static boolean matches(String nonce, List<ModReportPayload.ModInfo> mods, String proof) {
		return matches(nonce, mods, proof, List.of(), List.of(), List.of());
	}

	/**
	 * Whether the proof of a report is the right one, with the resource packs, the
	 * shaders and the injections.
	 *
	 * @param nonce the random number the server sent
	 * @param mods the mods the client reported
	 * @param proof the proof the client sent
	 * @param resourcePacks the resource packs the client reported
	 * @param shaders the shaders the client reported
	 * @param agents the injections the client reported
	 * @return whether the proof fits
	 */
	public static boolean matches(String nonce, List<ModReportPayload.ModInfo> mods, String proof,
			List<ModReportPayload.ArtefactInfo> resourcePacks,
			List<ModReportPayload.ArtefactInfo> shaders,
			List<ModReportPayload.ArtefactInfo> agents) {
		if (proof == null || proof.isBlank()) {
			return false;
		}

		String expected = compute(nonce, mods, resourcePacks, shaders, agents);

		return !expected.isEmpty() && expected.equalsIgnoreCase(proof.trim());
	}
}
