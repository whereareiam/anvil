package me.whereareiam.anvil.player.api.model.player;

import lombok.Value;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.player.type.DisconnectCause;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Reports a native player's connection transition: the profile granted at login, or the reason a connection
 * ended.
 */
@Value
public class PlayerConnectionEvent {
	/**
	 * Connection state events emitted by the protocol library after login or disconnect.
	 */
	public static final @NotNull EventDescriptor<PlayerConnectionEvent> CHANGED = new EventDescriptor<>(
			"player.connection", PlayerConnectionEvent.class
	);
	/**
	 * The profile the server or proxy granted in its login success, reported as soon as it arrives: before the client
	 * enters the game, and also while a proxy keeps the client on the loading screen without a server.
	 */
	public static final @NotNull EventDescriptor<PlayerProfile> GRANTED = new EventDescriptor<>(
			"player.granted", PlayerProfile.class
	);
	/**
	 * Permanent destruction event emitted after the protocol library releases its resources.
	 */
	public static final @NotNull EventDescriptor<Void> DESTROYED = new EventDescriptor<>("player.destroyed", Void.class);

	/**
	 * Whether the native player is connected after this transition.
	 */
	boolean connected;
	/**
	 * Optional explanation supplied for a disconnect.
	 */
	@Nullable String reason;
	/**
	 * What ended the connection; null while connected and for libraries that do not report it.
	 */
	@Nullable DisconnectCause cause;
	/**
	 * Profile the joined server or proxy granted in its login success, which a proxy or login plugin may have
	 * changed from the profile the client asked for; null for a disconnect.
	 */
	@Nullable PlayerProfile granted;
}
