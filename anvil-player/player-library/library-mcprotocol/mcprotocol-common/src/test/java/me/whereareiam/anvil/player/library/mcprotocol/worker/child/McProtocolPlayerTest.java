package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import com.fasterxml.jackson.databind.JsonNode;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.player.type.DisconnectCause;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ServerboundChat;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.channel.model.EventDescriptor;
import me.whereareiam.anvil.player.api.channel.model.OperationDescriptor;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.PlayerConnectionEvent;
import me.whereareiam.anvil.player.api.model.ViewRotation;
import me.whereareiam.anvil.player.api.text.model.Text;
import me.whereareiam.anvil.player.api.worker.NativeSessions;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.SessionPort;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientProfile;
import me.whereareiam.anvil.player.library.mcprotocol.type.WorkerControlOperation;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.RecordingClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.RecordingClient.Session;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerEvent;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerConnection;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerCredentials;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerCapabilities;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerProfile;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageWriter;
import me.whereareiam.anvil.player.worker.WorkerExtensions;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McProtocolPlayerTest {
	private final ByteArrayOutputStream output = new ByteArrayOutputStream();
	private final RecordingClient client = new RecordingClient();
	private final UUID uuid = UUID.randomUUID();

	@Test
	void opensSessionsThroughTheClientWithLoginAndThePlayersLanguage() {
		try (McProtocolPlayer<Session> player = player("token")) {
			player.connect();
			player.connect();

			ClientLogin login = client.logins().getFirst();
			assertEquals(1, client.logins().size());
			assertEquals("Alice", login.profile().name());
			assertEquals(uuid, login.profile().uniqueId());
			assertEquals("token", login.credentials().accessToken());
			assertEquals("1.20.5", login.minecraftVersion());
			assertEquals("ru_ru", login.settings().locale());
			assertEquals(8, login.settings().viewDistance());
			assertEquals("localhost", login.connection().host());
			assertEquals(25565, login.connection().port());
			assertEquals("lobby.example.test", login.connection().virtualHost());
			assertEquals("127.0.0.2", login.connection().sourceAddress());
			assertFalse(login.toString().contains("token"));
			assertSame(client.sessions().getFirst(), player.sessions(client).current());
		}
	}

	@Test
	void reportsConnectionEventsAndViewOnlyForTheCurrentSession() {
		try (McProtocolPlayer<Session> player = player(null)) {
			player.connect();
			Session first = client.sessions().getFirst();
			player.rejoin();
			Session second = client.sessions().get(1);

			client.listener(first).loggedIn(first, granted("Alice"));
			client.listener(first).teleported(first, 10, 20);
			client.listener(first).disconnected(first, DisconnectCause.SERVER, "replaced");
			client.listener(second).loggedIn(second, granted("Alice_Renamed"));
			client.listener(second).teleported(second, 30, 40);
			client.listener(second).disconnected(second, DisconnectCause.SERVER, "kicked anvil:requested-kick");
			client.listener(second).disconnected(second, DisconnectCause.CONNECTION_LOST, "closed");

			assertEquals(new ViewRotation(30, 40), player.viewRotation());
			assertEquals(List.of("Disconnected by Anvil"), client.disconnects());
			assertEquals(List.of(
					new PlayerConnectionEvent(true, null, null, new PlayerProfile("Alice_Renamed", uuid)),
					new PlayerConnectionEvent(false, "kicked anvil:requested-kick", DisconnectCause.SERVER, null)
			), events());
		}
	}

	@Test
	void reportsTheProfileGrantedAtTheLoginSuccessOnlyForTheCurrentSession() {
		try (McProtocolPlayer<Session> player = player(null)) {
			player.connect();
			Session first = client.sessions().getFirst();
			player.rejoin();
			Session second = client.sessions().get(1);

			client.listener(first).granted(first, granted("Alice"));
			client.listener(second).granted(second, granted("Alice_Renamed"));

			assertEquals(List.of(new PlayerProfile("Alice_Renamed", uuid)), grants());
		}
	}

	@Test
	void connectsAnewAfterAKickWhoseConnectionIsStillOpen() {
		try (McProtocolPlayer<Session> player = player(null)) {
			player.connect();
			Session kicked = client.sessions().getFirst();
			client.listener(kicked).disconnected(kicked, DisconnectCause.SERVER, "anvil:kicked");
			assertTrue(client.connected(kicked));

			player.connect();

			assertEquals(2, client.sessions().size());
			assertFalse(client.connected(kicked));
			assertSame(client.sessions().get(1), player.sessions(client).current());
			assertEquals(1, events().size());
		}
	}

	@Test
	void prefersTheServersReasonOverAConnectionThatClosedFirst() {
		try (McProtocolPlayer<Session> player = player(null)) {
			player.connect();
			Session session = client.sessions().getFirst();

			client.listener(session).disconnected(session, DisconnectCause.CONNECTION_LOST, "disconnect.endOfStream");
			client.listener(session).disconnected(session, DisconnectCause.SERVER, "anvil:kicked");
			// The closed connection's report, due after its grace period, never follows the server's reason.
			await("one disconnect").during(Duration.ofMillis(600)).atMost(Duration.ofSeconds(5))
					.until(() -> events().size() == 1);

			assertEquals(List.of(new PlayerConnectionEvent(false, "anvil:kicked", DisconnectCause.SERVER, null)), events());
		}
	}

	@Test
	void reportsAClosedConnectionOnceNoReasonFollowsAndARefusedEncryptionAtOnce() {
		try (McProtocolPlayer<Session> player = player(null)) {
			player.connect();
			Session first = client.sessions().getFirst();
			client.listener(first).disconnected(first, DisconnectCause.CONNECTION_LOST, "disconnect.endOfStream");
			assertEquals(List.of(), events());
			await("the closed connection").atMost(Duration.ofSeconds(5)).until(() -> !events().isEmpty());
			assertEquals(DisconnectCause.CONNECTION_LOST, events().getFirst().cause());

			player.rejoin();
			Session second = client.sessions().get(1);
			client.listener(second).disconnected(second, DisconnectCause.AUTHENTICATION_REQUIRED, "encryption");
			assertEquals(DisconnectCause.AUTHENTICATION_REQUIRED, events().get(1).cause());
		}
	}

	@Test
	void endsTheSessionsBindingsBeforeReportingItsDisconnect() {
		try (McProtocolPlayer<Session> player = player(null)) {
			List<String> bindings = new ArrayList<>();
			player.sessions(client).bind(nativeSession -> {
				bindings.add("attach");
				return () -> bindings.add("close with " + events().size() + " events");
			});
			player.connect();
			Session session = client.sessions().getFirst();

			client.listener(session).disconnected(session, DisconnectCause.SERVER, "anvil:kicked");

			assertEquals(List.of("attach", "close with 0 events"), bindings);
			assertEquals(1, events().size());
		}
	}

	@Test
	void followsEachConnectionThroughTheSessionsItOpens() {
		try (McProtocolPlayer<Session> player = player(null)) {
			List<String> connections = new ArrayList<>();
			player.bindConnection(() -> {
				connections.add("opened");
				return () -> connections.add("ended");
			});
			player.connect();
			player.rejoin();

			assertEquals(List.of("opened", "ended", "opened"), connections);
		}
	}

	@Test
	void refusesTheCurrentSessionWhileDisconnected() {
		try (McProtocolPlayer<Session> player = player(null)) {
			NativeSessions<Session> sessions = player.sessions(client);
			assertThrows(IllegalStateException.class, sessions::current);
			player.connect();
			player.disconnect();
			assertThrows(IllegalStateException.class, sessions::current);
		}
	}

	@Test
	void handsItsSessionsOnlyToAPortOfTheClientsSessionType() {
		try (McProtocolPlayer<Session> player = player(null)) {
			SessionPort<String> other = () -> String.class;
			var refused = assertThrows(ProtocolUnavailableException.class, () -> player.sessions(other));

			assertEquals("requires native session java.lang.String, but the player's sessions are "
					+ Session.class.getName(), refused.getMessage());
		}
	}

	@Test
	void deliversOnlyThePacketsOfTheCurrentSessionToProtocolListeners() {
		try (McProtocolPlayer<Session> player = player(null)) {
			List<ClientboundSystemChat> received = new ArrayList<>();
			player.protocol(JavaProtocol.class).listen(ClientboundSystemChat.class, received::add);
			player.connect();
			Session first = client.sessions().getFirst();
			player.rejoin();
			Session second = client.sessions().get(1);

			client.listener(first).received(first, new ClientboundSystemChat(Text.literal("replaced"), false));
			client.listener(second).received(second, new ClientboundSystemChat(Text.literal("current"), false));

			assertEquals(List.of(new ClientboundSystemChat(Text.literal("current"), false)), received);
		}
	}

	@Test
	void sendsProtocolPacketsOnTheCurrentSession() {
		try (McProtocolPlayer<Session> player = player(null)) {
			player.connect();
			player.rejoin();
			Session current = client.sessions().get(1);

			player.protocol(JavaProtocol.class).send(new ServerboundChat("hello there"));

			assertEquals(List.of(), client.sent(client.sessions().getFirst()));
			assertEquals(List.of(new ServerboundChat("hello there")), client.sent(current));
		}
	}

	@Test
	void speaksOnlyTheJavaEditionProtocol() {
		try (McProtocolPlayer<Session> player = player(null)) {
			ProtocolUnavailableException refused = assertThrows(ProtocolUnavailableException.class, () -> player.protocol(Runnable.class));

			assertEquals("the mcprotocol worker speaks " + JavaProtocol.class.getName() + ", not java.lang.Runnable",
					refused.getMessage());
		}
	}

	@Test
	void executesOperationsAndEmitsEventsThroughTheWorkerTransport() {
		var echo = new OperationDescriptor<>("example.echo", String.class, String.class);
		var changed = new EventDescriptor<>("example.changed", String.class);
		WorkerExtension extension = extension("example", (player, operations) -> {
			operations.register(echo, request -> {
				player.emit(changed, player.name() + ":" + request);
				return player.name() + ":" + request;
			});
			return () -> { };
		});
		var codec = new WorkerMessageCodec();

		try (McProtocolPlayer<Session> player = player(null, extension)) {
			JsonNode response = player.execute(echo.id(), codec.envelope("hello"));

			assertEquals("Alice:hello", codec.open(response, String.class));
			String line = output.toString(StandardCharsets.UTF_8).strip();
			WorkerEvent event = (WorkerEvent) codec.decodeMessage(line).orElseThrow();
			assertEquals(changed.id(), event.event());
			assertEquals("Alice:hello", codec.open(event.payload(), String.class));
		}
	}

	@Test
	void makesAnExtensionUnavailableWhenNoSelectedSegmentProvidesItsAdapter() {
		WorkerExtension extension = extension("adapted", (player, operations) -> {
			player.adapter(Runnable.class);
			return () -> { };
		});

		try (McProtocolPlayer<Session> player = player(null, extension)) {
			WorkerPlayerCapabilities report = player.initialize();

			assertEquals(Set.of(), report.capabilities());
			String reason = "no mcprotocol segment selected for Minecraft 1.21.11 provides an adapter for "
					+ Runnable.class.getName();
			assertEquals(Map.of("adapted", reason), report.unavailable());
		}
	}

	@Test
	void releasesTheProtocolListenersOfAnExtensionThatFailsToLink() {
		List<String> received = new ArrayList<>();
		WorkerExtension partial = extension("partial", (player, operations) -> {
			player.protocol(JavaProtocol.class)
					.listen(ClientboundSystemChat.class, packet -> received.add("partial " + packet.text().plain()));
			throw new NoClassDefFoundError("org/example/MissingPacket");
		});
		WorkerExtension listening = extension("listening", (player, operations) -> {
			JavaProtocol protocol = player.protocol(JavaProtocol.class);

			Subscription subscription = protocol.listen(ClientboundSystemChat.class,
					packet -> received.add("listening " + packet.text().plain()));

			return subscription::close;
		});

		try (McProtocolPlayer<Session> player = player(null, partial, listening)) {
			player.connect();
			Session session = client.sessions().getFirst();
			client.listener(session).received(session, new ClientboundSystemChat(Text.literal("welcome"), false));

			assertEquals(List.of("listening welcome"), received);
		}
	}

	private McProtocolPlayer<Session> player(String accessToken, WorkerExtension... extensions) {
		var options = WorkerPlayerOptions.builder()
				.profile(WorkerProfile.builder().name("Alice").uniqueId(uuid).build())
				.minecraftVersion("1.20.5")
				.language("ru_ru")
				.client(WorkerClient.of(PlayerClient.vanilla()))
				.credentials(accessToken == null ? null : WorkerCredentials.builder().accessToken(accessToken).build())
				.connection(WorkerConnection.builder().host("localhost").port(25565)
						.virtualHost("lobby.example.test").sourceAddress("127.0.0.2").build())
				.build();
		var player = new McProtocolPlayer<>(options, client, SegmentRoots.none(), new PlayerExtensionChannel("player",
				new WorkerMessageWriter(new PrintStream(output, true, StandardCharsets.UTF_8)),
				new WorkerExtensions(McProtocolClient.LIBRARY_ID, WorkerControlOperation.wireNames(),
						List.of(extensions))));
		player.initialize();
		return player;
	}

	private static WorkerExtension extension(
			String id,
			BiFunction<PlayerBindingContext, OperationRegistry, WorkerBinding> binding
	) {
		return new WorkerExtension() {
			@Override
			public @NotNull String id() {
				return id;
			}

			@Override
			public @NotNull WorkerBinding bind(
					@NotNull PlayerBindingContext player,
					@NotNull OperationRegistry operations
			) {
				return binding.apply(player, operations);
			}
		};
	}

	private ClientProfile granted(String name) {
		return ClientProfile.builder().name(name).uniqueId(uuid).build();
	}

	private List<PlayerProfile> grants() {
		WorkerMessageCodec codec = new WorkerMessageCodec();
		List<PlayerProfile> grants = new ArrayList<>();
		for (String line : output.toString(StandardCharsets.UTF_8).lines().toList()) {
			WorkerEvent event = (WorkerEvent) codec.decodeMessage(line).orElseThrow();
			assertEquals(PlayerConnectionEvent.GRANTED.id(), event.event());
			grants.add(codec.open(event.payload(), PlayerProfile.class));
		}

		return grants;
	}

	private List<PlayerConnectionEvent> events() {
		WorkerMessageCodec codec = new WorkerMessageCodec();
		List<PlayerConnectionEvent> events = new ArrayList<>();
		for (String line : output.toString(StandardCharsets.UTF_8).lines().toList()) {
			WorkerEvent event = (WorkerEvent) codec.decodeMessage(line).orElseThrow();
			assertEquals(PlayerConnectionEvent.CHANGED.id(), event.event());
			events.add(codec.open(event.payload(), PlayerConnectionEvent.class));
		}

		return events;
	}
}
