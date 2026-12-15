package com.samplecraft.secureclientadditions.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A request of the administrator of a client to the server.
 *
 * <p>The administrator can close the game of another player, deactivate the mod pack for
 * him or ask for the information about his installation - all of it from the admin menu of
 * the client, without a command on the server.</p>
 *
 * <p>The server checks the rights itself: only a player who is on the list of the
 * administrators may send such a request, and only for another player. A client that fakes
 * the request has no effect.</p>
 *
 * @param action what should happen - see {@link Action}
 * @param target the name of the player the action is meant for
 */
public record AdminActionPayload(String action, String target) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<AdminActionPayload> TYPE =
			new CustomPacketPayload.Type<>(ScNetwork.ADMIN_ACTION_ID);
	public static final StreamCodec<FriendlyByteBuf, AdminActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, AdminActionPayload::action,
			ByteBufCodecs.STRING_UTF8, AdminActionPayload::target,
			AdminActionPayload::new
	);

	/**
	 * The actions the administrator can ask for.
	 */
	public enum Action {
		/** The game of the player is closed. */
		CLOSE("close"),

		/** The mod pack is deactivated for the player. */
		DEACTIVATE("deactivate"),

		/** The information about the installation of the player is sent to him. */
		INFO("info"),

		/** The list of the players that are online is sent to the administrator. */
		LIST("list");

		private final String id;

		Action(String id) {
			this.id = id;
		}

		public String id() {
			return this.id;
		}

		/**
		 * The action with the given name.
		 *
		 * @param id the name of the action
		 * @return the action or {@code null} if the name is unknown
		 */
		public static Action of(String id) {
			if (id == null) {
				return null;
			}

			for (Action action : values()) {
				if (action.id.equalsIgnoreCase(id.trim())) {
					return action;
				}
			}

			return null;
		}
	}

	@Override
	public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
