package me.whereareiam.anvil.capability.payloads.channel;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.channel.OperationDescriptor;

/**
 * The channel contract between the host payloads capability and its worker extensions: the capability ID both register
 * under, the operation through which the host sends a payload, and the event the worker emits for each payload the
 * server sends on a channel the player claimed.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PayloadsChannel {
	/**
	 * Capability ID of the host provider and of every edition's worker extension.
	 */
	public static final String ID = "me.whereareiam.anvil.payloads";
	/**
	 * Sends a payload on a channel the player claimed, in the game phase of its current connection.
	 */
	public static final OperationDescriptor<ChannelPayload, Void> SEND = new OperationDescriptor<>(
			"payloads.send", ChannelPayload.class, Void.class
	);
	/**
	 * A payload the server sent on a channel the player claimed.
	 */
	public static final EventDescriptor<ChannelPayload> RECEIVED = new EventDescriptor<>(
			"payloads.received", ChannelPayload.class
	);
}
