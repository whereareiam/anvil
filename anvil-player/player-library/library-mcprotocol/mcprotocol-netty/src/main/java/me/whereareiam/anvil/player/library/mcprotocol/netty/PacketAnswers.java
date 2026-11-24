package me.whereareiam.anvil.player.library.mcprotocol.netty;

import org.jetbrains.annotations.NotNull;

/**
 * What a release's client answers on its own to a packet before anything else sees it, as the vanilla client answers
 * a teleport by accepting it before it acts on its new position. {@link ReceivedFrames} calls it on the channel's
 * thread before it delivers the packet to the session's listener, so whatever the player's bindings send in reaction
 * to the packet, such as the move that follows an accepted teleport, reaches the server after the answer.
 *
 * <pre>{@code
 * PacketAnswers<Session, Packet> answers = (session, packet) -> {
 *     if (packet instanceof ClientboundPlayerPositionPacket position)
 *         session.send(new ServerboundAcceptTeleportationPacket(position.getTeleportId()));
 * };
 * }</pre>
 *
 * @param <S> native session type of the release
 * @param <P> packet type of the release
 */
@FunctionalInterface
public interface PacketAnswers<S, P> {
	/**
	 * Answers a packet the session received, before the session's listener sees it.
	 *
	 * @param session the session that received the packet, through which the answer is sent
	 * @param packet the packet as the release decoded it
	 */
	void answer(@NotNull S session, @NotNull P packet);
}
