package me.whereareiam.anvil.player.api.worker;

import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.player.ViewRotation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Native lifecycle controls, protocols, adapters, native sessions, rotation, and event delivery supplied to one
 * player's binding. This context remains associated with that player until destruction. Bindings that speak the
 * player's {@link #protocol(Class) protocol} never touch native sessions: they follow connections through
 * {@link #bindConnection(Supplier)}, and only external segmented code reaches the library's sessions, through
 * {@link #sessions(SessionPort)} with the {@link SessionPort} adapter that works on them.
 */
public interface PlayerBindingContext {
	/**
	 * Returns the authenticated player name.
	 *
	 * @return player name
	 */
	@NotNull String name();

	/**
	 * Returns the client profile identity.
	 *
	 * @return client UUID
	 */
	@NotNull UUID uniqueId();

	/**
	 * Returns the Minecraft version of the player's client, the one the player was created for. A binding reads it to
	 * reproduce what that version's client does differently, such as how it moves; whether a packet exists is the
	 * protocol's to tell, through its {@code supports}.
	 *
	 * <pre>{@code
	 * boolean edgeBackOff = player.clientVersion().isAtLeast(MinecraftVersion.parse("1.21.2"));
	 * }</pre>
	 *
	 * @return the client's Minecraft version
	 */
	@NotNull MinecraftVersion clientVersion();

	/**
	 * Returns the client the player presents itself as, the one it was created with: vanilla, or NeoForge with the
	 * payload channels it claims at every login. A binding reads it to act only on what the client claimed, such as
	 * sending a payload on a mod's channel.
	 *
	 * <pre>{@code
	 * boolean claimed = player.client().channels().stream().anyMatch(channel -> channel.id().equals("example:action"));
	 * }</pre>
	 *
	 * @return the player's client
	 */
	@NotNull PlayerClient client();

	/**
	 * Starts the native login sequence.
	 */
	void connect();

	/**
	 * Disconnects the current native session.
	 */
	void disconnect();

	/**
	 * Replaces the native session and starts login again.
	 */
	void rejoin();

	/**
	 * Follows the player's connections without touching the library's sessions: the listener runs before each
	 * connection of the player starts logging in, and the subscription it returns closes when that connection ends,
	 * before the player reports the disconnect, and at the latest before a new connection replaces it. Closing the
	 * returned subscription also closes the current connection's.
	 *
	 * <pre>{@code
	 * Subscription connections = player.bindConnection(() -> {
	 *     player.emit(ExampleChannel.RESET, null);
	 *     return state::clear;
	 * });
	 * }</pre>
	 *
	 * <p>Every context follows connections, whether or not it has native sessions; a library implements it with the
	 * kit's {@code ConnectionBindings} or {@code NativeSessionBindings}.</p>
	 *
	 * @param listener starts the state of a new connection and returns what ends it
	 * @return registration that stops following connections when closed
	 */
	@NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener);

	/**
	 * Returns the latest shared yaw and pitch, including server corrections.
	 *
	 * @return immutable view rotation in degrees
	 */
	@NotNull ViewRotation viewRotation();

	/**
	 * Records the view rotation used by native operations. This updates shared state without
	 * sending a packet; the native implementation remains responsible for transmitting its action.
	 *
	 * @param rotation new yaw and pitch in degrees
	 */
	void viewRotation(@NotNull ViewRotation rotation);

	/**
	 * Emits a typed player event to the host's subscribers of this player's channel.
	 *
	 * @param event registered event schema
	 * @param payload event value, or {@code null} for a {@link Void} event
	 * @param <E> event payload type
	 */
	<E> void emit(@NotNull EventDescriptor<E> event, @Nullable E payload);

	/**
	 * Returns the protocol this player speaks, such as the Java Edition protocol, for the binding to listen to the
	 * packets the player receives and to send its own. The protocol belongs to the player, not to one connection: a
	 * listener receives the packets of whichever connection is current, and sending uses the current connection.
	 *
	 * <pre>{@code
	 * public WorkerBinding bind(PlayerBindingContext player, OperationRegistry operations) {
	 *     JavaProtocol protocol = player.protocol(JavaProtocol.class);
	 *     Subscription chat = protocol.listen(ClientboundSystemChat.class, packet -> ...);
	 *     return chat::close;
	 * }
	 * }</pre>
	 *
	 * <p>A context outside a library worker, such as a test double, speaks no protocol; this default reports that.</p>
	 *
	 * @param type protocol interface, such as {@code JavaProtocol}
	 * @param <P> protocol type
	 * @return the player's protocol of that type
	 * @throws ProtocolUnavailableException when the player does not speak that protocol; the worker reports the
	 * binding's capability as unavailable with the exception's message
	 */
	default <P> @NotNull P protocol(@NotNull Class<P> type) {
		throw new ProtocolUnavailableException("This player binding context speaks no " + type.getName());
	}

	/**
	 * Returns the adapter of a library-neutral port for this player's library release: the implementation that the
	 * segment selected for the release provides. The wiring of a capability with segments of its own, such as an
	 * external capability that sends packets the player's protocol does not model, obtains every release-specific
	 * implementation this way, never through a service lookup of its own, so the worker's segment selection and
	 * linkage self-check decide what it receives. Call it while binding, not in the extension's constructor.
	 *
	 * <pre>{@code
	 * public WorkerBinding bind(PlayerBindingContext player, OperationRegistry operations) {
	 *     TeleportPackets<?> packets = player.adapter(TeleportPackets.class);
	 *     return new TeleportBinding<>(packets).bind(player, operations);
	 * }
	 * }</pre>
	 *
	 * <p>A context outside a library worker, such as a test double, provides no adapters; this default reports
	 * that.</p>
	 *
	 * @param port port interface the adapter implements
	 * @param <P> port type
	 * @return the adapter, which is stateless and may serve other players of the same worker
	 * @throws ProtocolUnavailableException when no segment for the release provides the port, the providing segment
	 * failed its linkage self-check, or more than one adapter is provided; the worker reports the binding's
	 * capability as unavailable with the exception's message
	 */
	default <P> @NotNull P adapter(@NotNull Class<P> port) {
		throw new ProtocolUnavailableException("This player binding context provides no adapter for " + port.getName());
	}

	/**
	 * Returns the player's native sessions for an adapter that works on them: the adapter, taken from
	 * {@link #adapter(Class)}, names the session type its segment's releases use, and the sessions come typed by it.
	 * Call it while binding, not in the extension's constructor. Capture the port's session type in a generic method,
	 * so the adapter and the sessions agree without a cast:
	 *
	 * <pre>{@code
	 * public WorkerBinding bind(PlayerBindingContext player, OperationRegistry operations) {
	 *     TeleportPackets<?> packets = player.adapter(TeleportPackets.class);
	 *     return bind(player, packets);
	 * }
	 *
	 * private <S> WorkerBinding bind(PlayerBindingContext player, TeleportPackets<S> packets) {
	 *     NativeSessions<S> sessions = player.sessions(packets);
	 *     return sessions.bind(session -> packets.listen(session, request -> ...))::close;
	 * }
	 * }</pre>
	 *
	 * <p>A context whose library has no native sessions, such as a test double or an in-process library, keeps this
	 * default, which reports that.</p>
	 *
	 * @param port the adapter that works on the player's sessions
	 * @param <S> native session type of the port
	 * @return the player's sessions, typed by the port
	 * @throws ProtocolUnavailableException when the player has no native sessions or they are not of the port's
	 * {@link SessionPort#sessionType() session type}; the worker reports the binding's capability as unavailable with
	 * the exception's message
	 */
	default <S> @NotNull NativeSessions<S> sessions(@NotNull SessionPort<S> port) {
		throw new ProtocolUnavailableException("This player binding context has no native sessions for "
				+ port.sessionType().getName());
	}
}
