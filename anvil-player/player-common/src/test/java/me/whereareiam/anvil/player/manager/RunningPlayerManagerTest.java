package me.whereareiam.anvil.player.manager;

import me.whereareiam.anvil.api.exception.AnvilException;
import me.whereareiam.anvil.api.network.model.PayloadChannel;
import me.whereareiam.anvil.api.network.type.ChannelPhase;
import me.whereareiam.anvil.api.player.PlayerCapability;
import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.player.account.AccountPool.AccountLease;
import me.whereareiam.anvil.api.player.account.model.AuthenticationAccount;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.player.model.PlayerConnection;
import me.whereareiam.anvil.api.player.model.PlayerLogin;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.player.model.PlayerState;
import me.whereareiam.anvil.api.player.model.SessionIdentity;
import me.whereareiam.anvil.api.player.type.AuthenticationMode;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.scenario.model.RemoteEndpoint;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.version.type.SupportPolicy;
import me.whereareiam.anvil.api.wait.model.Expectation;
import me.whereareiam.anvil.player.account.AccountReservations;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.ProtocolPlayerComposer;
import me.whereareiam.anvil.player.api.library.ProtocolLibrary;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.api.library.type.ProtocolFeature;
import me.whereareiam.anvil.player.api.model.GameConnection;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.player.connection.RemoteAddressResolver;
import me.whereareiam.anvil.player.library.ProtocolLibrarySelector;
import me.whereareiam.anvil.player.library.ScenarioLibraries;
import me.whereareiam.anvil.player.manager.model.PlayerEngine;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunningPlayerManagerTest {
	private final StubLookup lookup = new StubLookup();

	@TempDir
	Path temporary;

	@Test
	void createsDynamicPlayersUsingTheNativeCompatibleVersionAndAllowsNameReuse() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		SimulatedPlayer alice = manager.create("Alice");

		assertEquals(MinecraftVersion.parse("1.21.11"), alice.clientVersion());
		assertEquals(MinecraftVersion.parse("1.21.11"), library.lastRequest.clientVersion());
		assertFalse(alice instanceof AutoCloseable);
		assertEquals(1, manager.all().size());

		alice.destroy();
		assertTrue(alice.state().destroyed());
		assertTrue(manager.all().isEmpty());
		assertEquals("Alice", manager.create("Alice").name());
	}

	@Test
	void severalPlayersShareAUsernameUnderTheirOwnNames() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		manager.create("Alice");
		assertEquals("Alice", library.lastRequest.username());

		SimulatedPlayer again = manager.create(PlayerOptions.builder().name("alice-again").login(PlayerLogin.offline("Alice")).build());

		assertEquals("alice-again", again.name());
		assertEquals("alice-again", library.lastRequest.name());
		assertEquals("Alice", library.lastRequest.username());
		assertEquals(2, manager.all().size());
		assertSame(again, manager.get("alice-again"));
	}

	@Test
	void aLeasedLoginIsRefusedWithoutALease() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("alice").login(PlayerLogin.leased(AuthenticationMode.ON_REQUEST)).build()));

		assertEquals("Player 'alice' declares a leased login; create it with PlayerManager.create(PlayerOptions, AccountLease)",
				refused.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void passesThePlayersLanguageToTheLibraryAndDefaultsToEnglish() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		manager.create(PlayerOptions.builder().name("ivan").language("ru_ru").build());
		assertEquals("ru_ru", library.lastRequest.language());

		manager.create("alice");
		assertEquals("en_us", library.lastRequest.language());
	}

	@Test
	void passesANeoForgeClientToALibraryWhoseReleaseOffersOne() {
		StubLibrary library = new StubLibrary();
		library.features = Set.of(ProtocolFeature.NEOFORGE_CLIENT);
		RunningPlayerManager manager = manager(library);
		PlayerClient client = PlayerClient.neoforge(List.of(PayloadChannel.builder()
				.id("example:sync").version("1").phase(ChannelPhase.PLAY).build()));

		manager.create(PlayerOptions.builder().name("neo").client(client).build());
		assertEquals(client, library.lastRequest.client());

		manager.create("alice");
		assertEquals(PlayerClient.vanilla(), library.lastRequest.client());
	}

	@Test
	void aNeoForgeClientIsRefusedOnAReleaseWithoutOne() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("neo").client(PlayerClient.neoforge(List.of())).build()));

		assertEquals("Player 'neo' declares a NeoForge client, which protocol library 'test' does not offer for client "
				+ "version '1.21.11'", refused.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void aLanguageThatIsNoMinecraftLanguageCodeIsRefused() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("ivan").language("ru-RU").build()));

		assertEquals("Player 'ivan' declares the language 'ru-RU'; a Minecraft language code has lowercase letters "
				+ "with an optional region, such as ru_ru", refused.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void passesTheTargetVirtualHostAndSourceAddressToTheLibrary() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		manager.create(PlayerOptions.builder().name("alice").connection(PlayerConnection.builder()
				.target("server").virtualHost("lobby.example.test").sourceAddress("127.0.0.1").build()).build());

		assertEquals("lobby.example.test", library.lastRequest.connection().virtualHost());
		assertEquals(InetAddress.getLoopbackAddress(), library.lastRequest.connection().sourceAddress());
		assertEquals("127.0.0.1", library.lastRequest.connection().address().getHostString());

		manager.create("bob");
		assertNull(library.lastRequest.connection().virtualHost());
		assertNull(library.lastRequest.connection().sourceAddress());
	}

	@Test
	void composesThePlayerWithTheProcessItConnectsTo() {
		StubLibrary library = new StubLibrary();
		AtomicReference<String> target = new AtomicReference<>();
		ProtocolPlayerComposer composer = (player, connection, metadata, onDestroyed) -> {
			target.set(connection.target());
			return composer().compose(player, connection, metadata, onDestroyed);
		};

		manager(scenario(), library, new StubScenarioProcesses("server", temporary.resolve("server")), composer, ignored -> { })
				.create("alice");

		assertEquals("server", target.get());
	}

	@Test
	void aSourceAddressIsRefusedWhenTheExecutionTranslatesConnections() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = new RunningPlayerManager(scenario(),
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), TestPlayerEnvironment.containers(),
				PlayerEngine.builder()
						.libraries(workers -> new ScenarioLibraries(ignored -> library))
						.selector(selector(library))
						.onClosed(ignored -> { })
						.accounts(List::of)
						.reservations(new AccountReservations())
						.remoteAddresses(remoteAddresses())
						.build());

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("alice").connection(PlayerConnection.builder().sourceAddress("127.0.0.2").build()).build()));

		assertTrue(refused.getMessage().startsWith("Player 'alice' declares the source address 127.0.0.2, but the "
				+ "scenario's execution provider translates game connections"), refused.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void aPlayerInAContainerNetworkGetsTheProcesssAddressThereAndStillAnnouncesTheHostOutside() {
		StubLibrary library = new StubLibrary();
		containerManager(scenario(), library).create("alice");

		GameConnection connection = library.lastRequest.connection();
		assertEquals(InetSocketAddress.createUnresolved("p-server", 25565), connection.workerTarget());
		assertEquals(connection.address().getHostString(), connection.announcedHost());
	}

	@Test
	void aPlayerInAContainerNetworkCannotJoinARemoteOnTheMachinesLoopback() {
		StubLibrary library = new StubLibrary();
		lookup.addresses.put("127.0.0.1", InetAddress.getLoopbackAddress());
		AnvilScenario scenario = remoteScenario("127.0.0.1:25570");

		var refused = assertThrows(ScenarioValidationException.class, () -> containerManager(scenario, library).create("alice"));
		assertTrue(refused.getMessage().startsWith("Player 'alice' cannot join the remote 'network'"), refused.getMessage());
		assertNull(library.lastRequest);

		manager(scenario, library, new StubScenarioProcesses("server", temporary.resolve("server")), composer(), ignored -> { })
				.create("bob");
		assertEquals("bob", library.lastRequest.name());
	}

	private RunningPlayerManager containerManager(AnvilScenario scenario, StubLibrary library) {
		return new RunningPlayerManager(scenario,
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), TestPlayerEnvironment.containers(),
				PlayerEngine.builder()
						.libraries(workers -> new ScenarioLibraries(ignored -> library))
						.selector(selector(library))
						.onClosed(ignored -> { })
						.accounts(List::of)
						.reservations(new AccountReservations())
						.remoteAddresses(remoteAddresses())
						.build());
	}

	@Test
	void aSourceAddressIsRefusedForAListenerOfAnotherAddressFamily() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("alice").connection(PlayerConnection.builder().sourceAddress("::1").build()).build()));

		assertTrue(refused.getMessage().contains("a loopback source address only reaches a loopback listener of the same "
				+ "address family"), refused.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void supportsDynamicAmountsAndExplicitlyRejectsNativeVersionMismatch() {
		RunningPlayerManager manager = manager(new StubLibrary());
		for (int index = 0; index < 25; index++)
			manager.create("Bot-" + index);

		assertEquals(25, manager.all().size());
		assertThrows(AnvilException.class, () -> manager.create(PlayerOptions.builder()
				.name("WrongVersion")
				.clientVersion("26.1.2")
				.build()));

		manager.destroyAll();
		assertTrue(manager.all().isEmpty());
	}

	@Test
	void unparseableClientAndServerVersionsAreScenarioValidationFailures() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(library);

		var client = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("Snapshot")
				.clientVersion("1.21.11-pre1")
				.build()));
		assertTrue(client.getMessage().startsWith("Player 'Snapshot' declares an invalid client version"), client.getMessage());

		MinecraftServer server = MinecraftServer.builder()
				.name("server")
				.platform("test")
				.distribution(Distribution.remote("26.1-snapshot-1", "1"))
				.build();
		AnvilScenario scenario = AnvilScenario.builder().name("snapshot").entrypoint("server").server(server).build();
		RunningPlayerManager snapshot = manager(
				scenario,
				library,
				new StubScenarioProcesses("server", temporary),
				composer(),
				ignored -> { }
		);

		var serverVersion = assertThrows(ScenarioValidationException.class, () -> snapshot.create("Alice"));
		assertTrue(serverVersion.getMessage().startsWith("Server 'server' declares an invalid native Minecraft version"),
				serverVersion.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void resolvesTheCurrentProcessGenerationForEachNewPlayer() {
		StubLibrary library = new StubLibrary();
		StubScenarioProcesses processes = new StubScenarioProcesses("server", temporary.resolve("server"));
		RunningProcess original = processes.get("server");
		RunningPlayerManager manager = manager(scenario(), library, processes, composer(), ignored -> { });
		manager.create("Before");
		assertEquals(original.address(), library.lastRequest.connection().address());

		RunningProcess replacement = processes.restart("server");
		manager.create("After");

		assertEquals(replacement.address(), library.lastRequest.connection().address());
		assertEquals(25565, original.address().getPort());
		assertEquals(25566, replacement.address().getPort());
	}

	@Test
	void retainsCompositionFailureWhenLibraryPlayerCleanupAlsoFails() {
		StubLibrary library = new StubLibrary();
		IllegalStateException failure = new IllegalStateException("composition failed");
		library.destructionFailure = new IllegalStateException("destruction failed");
		ProtocolPlayerComposer composer = (player, connection, metadata, onDestroyed) -> { throw failure; };
		RunningPlayerManager manager = manager(
				scenario(),
				library,
				new StubScenarioProcesses("server", temporary),
				composer,
				ignored -> { }
		);

		assertSame(failure, assertThrows(IllegalStateException.class, () -> manager.create("Alice")));
		assertEquals(1, failure.getSuppressed().length);
		assertSame(library.destructionFailure, failure.getSuppressed()[0]);
		assertTrue(library.lastPlayer.destroyed());
		assertTrue(manager.all().isEmpty());
	}

	@Test
	void releasesRegistrationAfterCleanupFailureAndOnlyOnce() {
		StubLibrary library = new StubLibrary();
		library.destructionFailure = new IllegalStateException("destruction failed");
		AtomicInteger releases = new AtomicInteger();
		RunningPlayerManager manager = manager(scenario(), library, new StubScenarioProcesses("server", temporary), composer(),
				closed -> {
					assertTrue(closed.all().isEmpty());
					assertThrows(IllegalStateException.class, () -> closed.create("late"));
					releases.incrementAndGet();
				});
		manager.create("Alice");

		assertSame(library.destructionFailure, assertThrows(IllegalStateException.class, manager::close));
		manager.close();

		assertEquals(1, releases.get());
	}

	@Test
	void failedOnlineCreationReleasesTheAccountForTheNextAttempt() {
		StubLibrary library = new StubLibrary();
		IllegalStateException refresh = new IllegalStateException("Token refresh failed");
		library.creationFailure = refresh;
		AuthenticationAccount alice = new AuthenticationAccount("alice", "test", "Alice", null);
		RunningPlayerManager manager = onlineManager(library, new AccountReservations(), alice);
		PlayerOptions options = online("alice");

		assertSame(refresh, assertThrows(IllegalStateException.class, () -> manager.create(options)));
		library.creationFailure = null;

		assertEquals("alice", manager.create(options).name());
	}

	@Test
	void scenariosOfOneEngineCannotUseTheSameAccountAtOnce() {
		AuthenticationAccount alice = new AuthenticationAccount("alice", "test", "Alice", null);
		AccountReservations reservations = new AccountReservations();
		RunningPlayerManager first = onlineManager(new StubLibrary(), reservations, alice);
		RunningPlayerManager second = onlineManager(new StubLibrary(), reservations, alice);
		var player = first.create(online("alice"));

		assertThrows(ScenarioValidationException.class, () -> second.create(online("alice")));
		player.destroy();
		assertEquals("alice", second.create(online("alice")).name());
	}

	@Test
	void onlinePlayersRequireAnAccountOwnedByTheirSelectedLibrary() {
		StubLibrary library = new StubLibrary();
		AuthenticationAccount foreign = new AuthenticationAccount("alice", "other", "Alice", null);
		RunningPlayerManager manager = onlineManager(library, new AccountReservations(), foreign);

		var failure = assertThrows(ScenarioValidationException.class, () -> manager.create(online("alice")));

		assertTrue(failure.getMessage().contains("is not stored by protocol library 'test'"), failure.getMessage());
		assertTrue(failure.getMessage().endsWith("it is stored by [other]"), failure.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void onRequestPlayersSignInOnAnOfflineEntrypointThatOnlinePlayersCannotJoin() {
		StubLibrary library = new StubLibrary();
		AuthenticationAccount account = new AuthenticationAccount("alice", "test", "Alice", null);
		RunningPlayerManager manager = new RunningPlayerManager(scenario(),
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), TestPlayerEnvironment.machine(),
				PlayerEngine.builder()
						.libraries(workers -> new ScenarioLibraries(ignored -> library))
						.selector(selector(library))
						.onClosed(ignored -> { })
						.accounts(() -> List.of(account))
						.reservations(new AccountReservations())
						.remoteAddresses(remoteAddresses())
						.build());

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(online("alice")));
		assertEquals("Online player 'alice' requires an online-mode entrypoint; use AuthenticationMode.ON_REQUEST when a "
				+ "plugin of an offline-mode entrypoint requests authentication itself", refused.getMessage());

		assertEquals("alice", manager.create(online("alice").toBuilder()
				.login(PlayerLogin.account(AuthenticationMode.ON_REQUEST, "alice")).build()).name());
		assertEquals(AuthenticationMode.ON_REQUEST, library.lastRequest.login().authentication());
		assertEquals("alice", library.lastRequest.login().accountId());
	}

	@Test
	void anAccountIdStoredBySeveralLibrariesSignsInWithTheAccountOfTheSelectedLibrary() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = onlineManager(library, new AccountReservations(),
				new AuthenticationAccount("alice", "other", "Alice", null),
				new AuthenticationAccount("alice", "test", "Alice", null));

		assertEquals("alice", manager.create(online("alice")).name());
		assertEquals("alice", library.lastRequest.login().accountId());
	}

	@Test
	void aSessionIdentitySignsInWithoutAStoredAccountWhenTheProcessVerifiesAgainstTheSameServer() {
		StubLibrary library = new StubLibrary();
		URI sessionServer = URI.create("http://127.0.0.1:25580/session/minecraft");
		SessionIdentity identity = SessionIdentity.builder().username("Alice").uniqueId(UUID.randomUUID())
				.accessToken("token").sessionServer(sessionServer).build();
		PlayerOptions options = PlayerOptions.builder().name("alice")
				.login(PlayerLogin.session(AuthenticationMode.ONLINE, identity)).build();

		onlineManager(selector(library), library, new AccountReservations(), sessionServer).create(options);
		assertSame(identity, library.lastRequest.login().sessionIdentity());

		RunningPlayerManager mojang = onlineManager(library, new AccountReservations());
		var refused = assertThrows(ScenarioValidationException.class, () -> mojang.create(options));
		assertTrue(refused.getMessage().contains("verifies logins against Mojang"), refused.getMessage());
	}

	@Test
	void aLeasedAccountSelectsItsOwnLibraryOverTheEngineChoice() {
		StubLibrary library = new StubLibrary();
		AuthenticationAccount leased = new AuthenticationAccount("alice", "other", "Alice", null);
		ProtocolLibrarySelector selector = new ProtocolLibrarySelector(List.of("test", "other"),
				Map.of("test", library.releases(), "other", List.of(release("other-1.21.11", "1.21.11")))::get, "test",
				SupportPolicy.LENIENT, ignored -> { });
		RunningPlayerManager manager = onlineManager(selector, library, leased, new AuthenticationAccount("alice", "test", "Alice", null));
		RecordingLease lease = new RecordingLease(leased);

		manager.create("alice", lease);

		assertEquals("other", library.lastSelectedId);
		assertFalse(lease.closed);
	}

	@Test
	void aLeaseKeepsThePlayerOptionsAndSuppliesItsAccount() {
		StubLibrary library = new StubLibrary();
		AuthenticationAccount leased = new AuthenticationAccount("stored", "test", "Alice", null);
		RunningPlayerManager manager = onlineManager(new ProtocolLibrarySelector(List.of("test"),
				Map.of("test", library.releases())::get, "test", SupportPolicy.LENIENT, ignored -> { }), library, leased);
		RecordingLease lease = new RecordingLease(leased);

		manager.create(PlayerOptions.builder().name("alice").login(PlayerLogin.leased(AuthenticationMode.ON_REQUEST)).build(), lease);

		assertEquals("stored", library.lastRequest.login().accountId());
		assertEquals(AuthenticationMode.ON_REQUEST, library.lastRequest.login().authentication());
		assertFalse(lease.closed);
	}

	@Test
	void aLeaseIsRefusedForALoginThatTakesNoLeaseWithoutBeingClaimed() {
		StubLibrary library = new StubLibrary();
		AuthenticationAccount leased = new AuthenticationAccount("stored", "test", "Alice", null);
		RunningPlayerManager manager = onlineManager(new ProtocolLibrarySelector(List.of("test"),
				Map.of("test", library.releases())::get, "test", SupportPolicy.LENIENT, ignored -> { }), library, leased);
		RecordingLease lease = new RecordingLease(leased);

		assertThrows(IllegalArgumentException.class,
				() -> manager.create(PlayerOptions.builder().name("alice").build(), lease));
		assertThrows(IllegalArgumentException.class, () -> manager.create(online("alice"), lease));
		assertTrue(lease.claim());
	}

	@Test
	void aLeasedAccountWhoseLibraryCannotServeThePlayerIsRefusedAndReturned() {
		StubLibrary library = new StubLibrary();
		AuthenticationAccount leased = new AuthenticationAccount("alice", "other", "Alice", null);
		ProtocolLibrarySelector selector = new ProtocolLibrarySelector(List.of("test", "other"),
				Map.of("test", library.releases(), "other", List.of(release("other-1.20.6", "1.20.6")))::get, null,
				SupportPolicy.LENIENT, ignored -> { });
		RunningPlayerManager manager = onlineManager(selector, library, leased);
		RecordingLease lease = new RecordingLease(leased);

		var failure = assertThrows(ScenarioValidationException.class, () -> manager.create("alice", lease));

		assertEquals("Protocol library 'other' selected for player 'alice' does not support Minecraft 1.21.11. Supported: [1.20.6]",
				failure.getMessage());
		assertTrue(lease.closed);
		assertNull(library.lastRequest);
	}

	@Test
	void aLeasedAccountOfTheSelectedLibrarySignsInAndIsReturnedOnDestruction() {
		StubLibrary library = new StubLibrary();
		AuthenticationAccount leased = new AuthenticationAccount("alice", "test", "Alice", null);
		RunningPlayerManager manager = onlineManager(library, new AccountReservations(), leased);
		RecordingLease lease = new RecordingLease(leased);

		SimulatedPlayer player = manager.create("alice", lease);

		assertEquals("alice", library.lastRequest.login().accountId());
		assertFalse(lease.closed);
		player.destroy();
		assertTrue(lease.closed);
	}

	private RunningPlayerManager onlineManager(ProtocolLibrarySelector selector, StubLibrary library, AuthenticationAccount... accounts) {
		return onlineManager(selector, library, new AccountReservations(), accounts);
	}

	private RunningPlayerManager onlineManager(StubLibrary library, AccountReservations reservations, AuthenticationAccount... accounts) {
		return onlineManager(selector(library), library, reservations, accounts);
	}

	@Test
	void aPlayerJoinsARemoteWhereTheVanillaClientWouldAndAnnouncesItsHost() throws Exception {
		StubLibrary library = new StubLibrary();
		lookup.records.put("_minecraft._tcp.example.test", "5 25698 25570 play.example.test.");
		lookup.addresses.put("play.example.test.", InetAddress.getByAddress("play.example.test.", new byte[]{(byte) 203, 0, 113, 7}));
		AtomicReference<String> target = new AtomicReference<>();
		ProtocolPlayerComposer composer = (player, connection, metadata, onDestroyed) -> {
			target.set(connection.target());
			return composer().compose(player, connection, metadata, onDestroyed);
		};
		RunningPlayerManager manager = manager(remoteScenario("example.test"), library,
				new StubScenarioProcesses("server", temporary.resolve("server")), composer, ignored -> { });

		SimulatedPlayer alice = manager.create("alice");

		assertEquals(MinecraftVersion.parse("1.21.11"), alice.clientVersion());
		assertEquals("network", target.get());
		assertEquals("203.0.113.7", library.lastRequest.connection().address().getHostString());
		assertEquals(25570, library.lastRequest.connection().address().getPort());
		assertEquals("play.example.test.", library.lastRequest.connection().virtualHost());
		assertNull(library.lastRequest.connection().sourceAddress());
	}

	@Test
	void aDeclaredVirtualHostReplacesTheHostARemotePlayerWouldAnnounce() throws Exception {
		StubLibrary library = new StubLibrary();
		lookup.addresses.put("example.test", InetAddress.getByAddress("example.test", new byte[]{(byte) 203, 0, 113, 7}));
		RunningPlayerManager manager = manager(remoteScenario("example.test"), library,
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), ignored -> { });

		manager.create(PlayerOptions.builder().name("alice")
				.connection(PlayerConnection.builder().virtualHost("lobby.example.test").build()).build());

		assertEquals("lobby.example.test", library.lastRequest.connection().virtualHost());
		assertEquals(25565, library.lastRequest.connection().address().getPort());
	}

	@Test
	void aRemotePlayerCannotDeclareASourceAddress() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(remoteScenario("example.test"), library,
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), ignored -> { });

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("alice").connection(PlayerConnection.builder().sourceAddress("127.0.0.2").build()).build()));

		assertEquals("Player 'alice' declares the source address 127.0.0.2, but its target 'network' is a remote that "
				+ "Anvil does not run; a loopback source address only reaches a process of the scenario. Declare no "
				+ "source address", refused.getMessage());
		assertNull(library.lastRequest);
	}

	@Test
	void aRemotePlayerMustSpeakTheRemotesVersion() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(remoteScenario("example.test"), library,
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), ignored -> { });

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create(PlayerOptions.builder()
				.name("alice").clientVersion("1.20.6").build()));

		assertEquals("Native client version '1.20.6' does not match remote 'network' using version '1.21.11'",
				refused.getMessage());
	}

	@Test
	void theLoginOfARemotePlayerDecidesHowItSignsIn() throws Exception {
		StubLibrary library = new StubLibrary();
		lookup.addresses.put("example.test", InetAddress.getByAddress("example.test", new byte[]{(byte) 203, 0, 113, 7}));
		AuthenticationAccount account = new AuthenticationAccount("alice", "test", "Alice", null);
		RunningPlayerManager manager = new RunningPlayerManager(remoteScenario("example.test"),
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), TestPlayerEnvironment.machine(),
				PlayerEngine.builder()
						.libraries(workers -> new ScenarioLibraries(ignored -> library))
						.selector(selector(library))
						.onClosed(ignored -> { })
						.accounts(() -> List.of(account))
						.reservations(new AccountReservations())
						.remoteAddresses(remoteAddresses())
						.build());

		manager.create("bob");
		assertEquals(AuthenticationMode.OFFLINE, library.lastRequest.login().authentication());

		manager.create(online("alice"));
		assertEquals(AuthenticationMode.ONLINE, library.lastRequest.login().authentication());

		var missing = assertThrows(ScenarioValidationException.class, () -> manager.create(online("carol")));
		assertEquals("Authenticated account 'carol' is not available", missing.getMessage());
	}

	@Test
	void aRemoteWhoseHostDoesNotResolveRefusesThePlayer() {
		StubLibrary library = new StubLibrary();
		RunningPlayerManager manager = manager(remoteScenario("missing.example.test:25570"), library,
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), ignored -> { });

		var refused = assertThrows(ScenarioValidationException.class, () -> manager.create("alice"));

		assertEquals("Remote 'network' at 'missing.example.test:25570' cannot be reached: the host "
				+ "'missing.example.test' does not resolve", refused.getMessage());
		assertTrue(lookup.queried.isEmpty(), "An explicit port other than 25565 looks no SRV record up");
	}

	private AnvilScenario remoteScenario(String address) {
		return AnvilScenario.builder()
				.name("remote")
				.entrypoint("network")
				.remote(RemoteEndpoint.builder().name("network").address(address).minecraftVersion("1.21.11").build())
				.build();
	}

	private RemoteAddressResolver remoteAddresses() {
		return new RemoteAddressResolver(lookup);
	}

	private RunningPlayerManager onlineManager(
			ProtocolLibrarySelector selector,
			StubLibrary library,
			AccountReservations reservations,
			AuthenticationAccount... accounts
	) {
		return onlineManager(selector, library, reservations, null, accounts);
	}

	private RunningPlayerManager onlineManager(
			ProtocolLibrarySelector selector,
			StubLibrary library,
			AccountReservations reservations,
			@Nullable URI sessionServer,
			AuthenticationAccount... accounts
	) {
		MinecraftServer server = MinecraftServer.builder()
				.name("server")
				.platform("test")
				.distribution(Distribution.remote("1.21.11", "1"))
				.onlineMode(true)
				.sessionServer(sessionServer)
				.build();
		AnvilScenario scenario = AnvilScenario.builder().name("online").entrypoint("server").server(server).build();

		return new RunningPlayerManager(scenario,
				new StubScenarioProcesses("server", temporary.resolve("server")), composer(), TestPlayerEnvironment.machine(),
				PlayerEngine.builder()
						.libraries(workers -> new ScenarioLibraries(selected -> {
							library.lastSelectedId = selected;
							return library;
						}))
						.selector(selector)
						.onClosed(ignored -> { })
						.accounts(() -> List.of(accounts))
						.reservations(reservations)
						.remoteAddresses(remoteAddresses())
						.build());
	}

	private PlayerOptions online(String accountId) {
		return PlayerOptions.builder()
				.name(accountId)
				.login(PlayerLogin.account(AuthenticationMode.ONLINE, accountId))
				.build();
	}

	private RunningPlayerManager manager(StubLibrary library) {
		return manager(scenario(), library, new StubScenarioProcesses("server", temporary.resolve("server")), composer(), ignored -> { });
	}

	private RunningPlayerManager manager(
			AnvilScenario scenario,
			StubLibrary library,
			StubScenarioProcesses processes,
			ProtocolPlayerComposer composer,
			Consumer<PlayerManager> onClosed
	) {
		return new RunningPlayerManager(scenario, processes, composer, TestPlayerEnvironment.machine(),
				PlayerEngine.builder()
						.libraries(workers -> new ScenarioLibraries(ignored -> library))
						.selector(selector(library))
						.onClosed(onClosed)
						.accounts(List::of)
						.reservations(new AccountReservations())
						.remoteAddresses(remoteAddresses())
						.build());
	}

	private static ProtocolRelease release(String libraryVersion, String minecraft) {
		MinecraftVersion version = MinecraftVersion.parse(minecraft);
		return ProtocolRelease.builder()
				.libraryVersion(libraryVersion)
				.minecraftVersion(version)
				.verifiedVersion(version)
				.protocolNumber(1)
				.javaVersion(21)
				.feature(ProtocolFeature.ONLINE_AUTHENTICATION)
				.build();
	}

	private ProtocolLibrarySelector selector(StubLibrary library) {
		return new ProtocolLibrarySelector(List.of(library.id()), Map.of(library.id(), library.releases())::get, null,
				SupportPolicy.LENIENT, ignored -> { });
	}

	private AnvilScenario scenario() {
		MinecraftServer server = MinecraftServer.builder()
				.name("server")
				.platform("test")
				.distribution(Distribution.remote("1.21.11", "1"))
				.build();
		return AnvilScenario.builder()
				.name("players")
				.entrypoint(server.name())
				.server(server)
				.build();
	}

	private ProtocolPlayerComposer composer() {
		return (player, connection, metadata, onDestroyed) -> new SimulatedPlayer() {
			@Override
			public @NotNull String name() {
				return player.name();
			}

			@Override
			public @NotNull MinecraftVersion clientVersion() {
				return player.clientVersion();
			}

			@Override
			public @NotNull PlayerProfile requestedProfile() {
				return player.requestedProfile();
			}

			@Override
			public @Nullable PlayerProfile grantedProfile() {
				return player.grantedProfile();
			}

			@Override
			public @NotNull <C extends PlayerCapability> C capability(@NotNull Class<C> type) {
				throw new UnsupportedOperationException("No capabilities are installed in this test");
			}

			@Override
			public boolean hasCapability(@NotNull Class<? extends PlayerCapability> type) {
				return false;
			}

			@Override
			public int awaitFirst(@NotNull Duration timeout, @NotNull Expectation... expectations) {
				throw new UnsupportedOperationException();
			}

			@Override
			public @NotNull PlayerState state() {
				return PlayerState.builder().destroyed(player.destroyed()).build();
			}

			@Override
			public void destroy() {
				player.destroy();
				onDestroyed.accept(this);
			}
		};
	}

	/**
	 * Name lookups answering from maps, which records every SRV name it is asked for.
	 */
	private static final class StubLookup implements RemoteAddressResolver.Lookup {
		private final Map<String, String> records = new HashMap<>();
		private final Map<String, InetAddress> addresses = new HashMap<>();
		private final List<String> queried = new ArrayList<>();

		@Override
		public @Nullable String serviceRecord(@NotNull String name) {
			queried.add(name);
			return records.get(name);
		}

		@Override
		public @NotNull InetAddress address(@NotNull String host) throws UnknownHostException {
			InetAddress address = addresses.get(host);
			if (address == null) throw new UnknownHostException(host);

			return address;
		}
	}

	/**
	 * Lease that can be claimed once and records being returned.
	 */
	private static final class RecordingLease implements AccountLease {
		private final AuthenticationAccount account;
		private boolean claimed;
		private boolean closed;

		private RecordingLease(AuthenticationAccount account) {
			this.account = account;
		}

		@Override
		public @NotNull AuthenticationAccount account() {
			return account;
		}

		@Override
		public boolean claim() {
			if (claimed || closed) return false;

			claimed = true;
			return true;
		}

		@Override
		public void close() {
			closed = true;
		}
	}

	private static final class StubLibrary implements ProtocolLibrary {
		private String lastSelectedId;
		private PlayerRequest lastRequest;
		private StubPlayer lastPlayer;
		private RuntimeException destructionFailure;
		private RuntimeException creationFailure;
		private Set<ProtocolFeature> features = Set.of(ProtocolFeature.ONLINE_AUTHENTICATION);

		@Override
		public @NotNull String id() {
			return "test";
		}

		@Override
		public @NotNull List<ProtocolRelease> releases() {
			MinecraftVersion version = MinecraftVersion.parse("1.21.11");
			return List.of(ProtocolRelease.builder()
					.libraryVersion("test-1.21.11")
					.minecraftVersion(version)
					.verifiedVersion(version)
					.protocolNumber(1)
					.javaVersion(21)
					.features(features)
					.build());
		}

		@Override
		public @NotNull ProtocolPlayer create(@NotNull PlayerRequest request) {
			if (creationFailure != null) throw creationFailure;
			lastRequest = request;
			lastPlayer = new StubPlayer(request, releases().getFirst(), destructionFailure);
			return lastPlayer;
		}

		@Override
		public void close() { }
	}

	private static final class StubPlayer implements ProtocolPlayer {
		private final PlayerRequest request;
		private final ProtocolRelease release;
		private final PlayerProfile requested;
		private final RuntimeException destructionFailure;
		private boolean destroyed;

		private StubPlayer(PlayerRequest request, ProtocolRelease release, RuntimeException destructionFailure) {
			this.request = request;
			this.release = release;
			this.destructionFailure = destructionFailure;
			this.requested = new PlayerProfile(request.name(), UUID.nameUUIDFromBytes(("OfflinePlayer:" + request.name())
					.getBytes(StandardCharsets.UTF_8)));
		}

		@Override
		public @NotNull String name() {
			return request.name();
		}

		@Override
		public @NotNull MinecraftVersion clientVersion() {
			return request.clientVersion();
		}

		@Override
		public @NotNull String libraryId() {
			return "test";
		}

		@Override
		public @NotNull ProtocolRelease release() {
			return release;
		}

		@Override
		public @NotNull PlayerProfile requestedProfile() {
			return requested;
		}

		@Override
		public @Nullable PlayerProfile grantedProfile() {
			return null;
		}

		@Override
		public @NotNull <T> Optional<T> findService(@NotNull Class<T> type) {
			return Optional.empty();
		}

		@Override
		public boolean destroyed() {
			return destroyed;
		}

		@Override
		public void destroy() {
			destroyed = true;
			if (destructionFailure != null) throw destructionFailure;
		}
	}
}
