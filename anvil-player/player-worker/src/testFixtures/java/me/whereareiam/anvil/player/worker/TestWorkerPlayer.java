package me.whereareiam.anvil.player.worker;

import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.player.ViewRotation;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * A worker player for the tests of worker extensions, which the test drives as a library's worker drives its players:
 * {@link #connect()} opens a new connection and runs every connection binding for it, {@link #disconnect()} ends the
 * connection and closes them, through the same {@link ConnectionBindings} every library uses. It has no native
 * sessions and speaks no edition protocol, so an extension that needs either refuses it with
 * {@code ProtocolUnavailableException}; an edition's kit offers a player that speaks its protocol.
 *
 * <p>The player keeps what extensions emit, by event, and the view rotation they set. It starts disconnected, as a
 * worker's player does when its extensions bind, and presents itself as a vanilla client unless its test names
 * another.</p>
 *
 * <pre>{@code
 * TestWorkerPlayer player = new TestWorkerPlayer("Alice");
 * WorkerBinding binding = extension.bind(player, new TestOperations());
 * player.connect();
 * List<HeldCookies> held = player.emitted(CookiesChannel.HELD);
 * }</pre>
 */
public class TestWorkerPlayer implements PlayerBindingContext {
	/**
	 * The library the test players belong to, which their protocols name when they refuse something.
	 */
	public static final String LIBRARY_ID = "test";
	/**
	 * The client version of a test player unless its test names another: Minecraft 1.21.11.
	 */
	public static final MinecraftVersion CLIENT_VERSION = MinecraftVersion.parse("1.21.11");

	private final String name;
	private final UUID uniqueId;
	private final MinecraftVersion clientVersion;
	private final PlayerClient client;
	private final ConnectionBindings connections = new ConnectionBindings();
	private final WorkerProtocols noProtocols = WorkerProtocols.builder(LIBRARY_ID).build();
	private final List<Emitted> emitted = new CopyOnWriteArrayList<>();
	private volatile boolean connected;
	private volatile @NotNull ViewRotation rotation = new ViewRotation(0, 0);

	/**
	 * Creates a disconnected player of the {@link #CLIENT_VERSION default client version} whose unique ID derives from
	 * its name, as an offline player's does.
	 *
	 * @param name the player's name
	 */
	public TestWorkerPlayer(@NotNull String name) {
		this(name, CLIENT_VERSION);
	}

	/**
	 * Creates a disconnected player of a client version whose unique ID derives from its name, as an offline player's
	 * does.
	 *
	 * @param name the player's name
	 * @param clientVersion the Minecraft version of the player's client
	 */
	public TestWorkerPlayer(@NotNull String name, @NotNull MinecraftVersion clientVersion) {
		this(name, clientVersion, PlayerClient.vanilla());
	}

	/**
	 * Creates a disconnected player of a client version that presents itself as a client, such as a NeoForge client
	 * with the payload channels it claims, whose unique ID derives from its name, as an offline player's does.
	 *
	 * @param name the player's name
	 * @param clientVersion the Minecraft version of the player's client
	 * @param client the client the player presents itself as
	 */
	public TestWorkerPlayer(@NotNull String name, @NotNull MinecraftVersion clientVersion, @NotNull PlayerClient client) {
		this.name = name;
		this.uniqueId = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
		this.clientVersion = clientVersion;
		this.client = client;
	}

	@Override
	public @NotNull String name() {
		return name;
	}

	@Override
	public @NotNull UUID uniqueId() {
		return uniqueId;
	}

	@Override
	public @NotNull MinecraftVersion clientVersion() {
		return clientVersion;
	}

	@Override
	public @NotNull PlayerClient client() {
		return client;
	}

	/**
	 * Opens a new connection, unless one is open, and runs every connection binding for it.
	 */
	@Override
	public synchronized void connect() {
		if (connected) return;

		connected = true;
		connections.start();
	}

	/**
	 * Ends the open connection, if any, and closes its bindings.
	 */
	@Override
	public synchronized void disconnect() {
		if (!connected) return;

		connected = false;
		connections.end();
		disconnected();
	}

	@Override
	public synchronized void rejoin() {
		disconnect();
		connect();
	}

	/**
	 * Tells whether a connection is open.
	 *
	 * @return whether the player is connected
	 */
	public boolean connected() {
		return connected;
	}

	/**
	 * Refuses what only an open connection carries, as a library's player does while disconnected.
	 *
	 * @throws IllegalStateException when the player is not connected
	 */
	protected void requireConnected() {
		if (!connected) throw new IllegalStateException("Player '" + name + "' is not connected");
	}

	@Override
	public @NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener) {
		return connections.register(listener);
	}

	@Override
	public @NotNull ViewRotation viewRotation() {
		return rotation;
	}

	@Override
	public void viewRotation(@NotNull ViewRotation rotation) {
		this.rotation = rotation;
	}

	@Override
	public <E> void emit(@NotNull EventDescriptor<E> event, @Nullable E payload) {
		emitted.add(new Emitted(event.id(), payload));
	}

	/**
	 * Returns the payloads extensions emitted for one event, in the order they emitted them.
	 *
	 * @param event the event
	 * @param <E> payload type
	 * @return the payloads, {@code null} for an event emitted without one
	 */
	public <E> @NotNull List<E> emitted(@NotNull EventDescriptor<E> event) {
		return emitted.stream()
				.filter(emitted -> emitted.id().equals(event.id()))
				.map(emitted -> event.payloadType().cast(emitted.payload()))
				.toList();
	}

	/**
	 * Returns the IDs of every event extensions emitted, in the order they emitted them.
	 *
	 * @return the event IDs
	 */
	public @NotNull List<String> emittedEvents() {
		return emitted.stream().map(Emitted::id).toList();
	}

	@Override
	public <P> @NotNull P protocol(@NotNull Class<P> type) {
		return protocols().protocol(type);
	}

	/**
	 * Returns the protocols the player speaks; none, unless an edition's player speaks its own.
	 *
	 * @return the spoken protocols
	 */
	protected @NotNull WorkerProtocols protocols() {
		return noProtocols;
	}

	/**
	 * Runs once the player's connection ended, after the bindings of its connection closed, as a library tells its
	 * protocol that the connection closed.
	 */
	protected void disconnected() {
	}

	private record Emitted(String id, @Nullable Object payload) {
	}
}
