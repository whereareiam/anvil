package me.whereareiam.anvil.capability.payloads.java;

import me.whereareiam.anvil.api.model.player.PayloadChannel;
import me.whereareiam.anvil.api.model.player.PlayerClient;
import me.whereareiam.anvil.api.type.network.ChannelFlow;
import me.whereareiam.anvil.api.type.network.ChannelPhase;
import me.whereareiam.anvil.capability.payloads.channel.PayloadsChannel;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.model.world.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ClientboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.packet.payload.ServerboundCustomPayload;
import me.whereareiam.anvil.edition.java.protocol.worker.TestJavaPlayer;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import me.whereareiam.anvil.player.worker.TestOperations;
import me.whereareiam.anvil.player.worker.TestWorkerPlayer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaPayloadsExtensionTest {
	private static final Key ACTION = Key.of("example", "action");
	private static final Key SYNC = Key.of("example", "sync");
	private static final Key SETUP = Key.of("example", "setup");
	private static final Key SHARED = Key.of("example", "shared");
	private static final byte[] PAYLOAD = {1, 42};
	private static final PlayerClient NEOFORGE = PlayerClient.neoforge(List.of(
			channel(ACTION, ChannelPhase.PLAY, ChannelFlow.SERVERBOUND),
			channel(SYNC, ChannelPhase.PLAY, ChannelFlow.CLIENTBOUND),
			channel(SETUP, ChannelPhase.CONFIGURATION, null),
			channel(SHARED, ChannelPhase.PLAY, null)
	));

	private final JavaPayloadsExtension extension = new JavaPayloadsExtension();
	private final TestJavaPlayer player = new TestJavaPlayer("Alice", NEOFORGE);
	private final TestOperations operations = new TestOperations();

	@Test
	void isDiscoveredAsTheEditionWidePayloadsExtension() {
		WorkerExtension discovered = ServiceLoader.load(WorkerExtension.class).stream()
				.map(ServiceLoader.Provider::get)
				.filter(JavaPayloadsExtension.class::isInstance)
				.findFirst()
				.orElseThrow();

		assertEquals("me.whereareiam.anvil.payloads", discovered.id());
		assertEquals(Optional.empty(), discovered.libraryId());
	}

	@Test
	void sendsAPayloadOnAClaimedChannelInTheGame() {
		extension.bind(player, operations);
		join();

		operations.call(PayloadsChannel.SEND, new ChannelPayload(ACTION, PAYLOAD));
		operations.call(PayloadsChannel.SEND, new ChannelPayload(SHARED, new byte[0]));

		List<ServerboundCustomPayload> sent = player.sent(ServerboundCustomPayload.class);
		assertEquals(List.of("payloads.send"), operations.registered());
		assertEquals(List.of(ACTION, SHARED), sent.stream().map(ServerboundCustomPayload::channel).toList());
		assertArrayEquals(PAYLOAD, sent.getFirst().payload());
	}

	@Test
	void refusesAChannelTheClientDidNotClaim() {
		extension.bind(player, operations);
		join();

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> operations.call(PayloadsChannel.SEND, new ChannelPayload(Key.of("other", "action"), PAYLOAD)));

		assertEquals("Player 'Alice' did not claim the payload channel 'other:action'; it claims only the channels its "
				+ "NeoForge client was created with", refused.getMessage());
		assertEquals(List.of(), player.sent(ServerboundCustomPayload.class));
	}

	@Test
	void refusesEveryChannelOfAVanillaClient() {
		TestJavaPlayer vanilla = new TestJavaPlayer("Bob");
		extension.bind(vanilla, operations);
		vanilla.connect();
		vanilla.deliver(login());

		IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
				() -> operations.call(PayloadsChannel.SEND, new ChannelPayload(ACTION, PAYLOAD)));

		assertTrue(refused.getMessage().startsWith("Player 'Bob' is a vanilla client"), refused.getMessage());
		assertEquals(List.of(), vanilla.sent(ServerboundCustomPayload.class));
	}

	@Test
	void refusesAChannelClaimedOnlyForTheConfigurationOrOnlyTowardsTheClient() {
		extension.bind(player, operations);
		join();

		IllegalArgumentException configuration = assertThrows(IllegalArgumentException.class,
				() -> operations.call(PayloadsChannel.SEND, new ChannelPayload(SETUP, PAYLOAD)));
		IllegalArgumentException clientbound = assertThrows(IllegalArgumentException.class,
				() -> operations.call(PayloadsChannel.SEND, new ChannelPayload(SYNC, PAYLOAD)));

		assertTrue(configuration.getMessage().contains("only for the configuration phase"), configuration.getMessage());
		assertTrue(clientbound.getMessage().contains("only from the server to the client"), clientbound.getMessage());
		assertEquals(List.of(), player.sent(ServerboundCustomPayload.class));
	}

	@Test
	void sendsOnlyBetweenJoiningAndLeavingTheGame() {
		extension.bind(player, operations);
		player.connect();

		assertThrows(IllegalStateException.class, this::sendAction);
		player.deliver(login());
		sendAction();
		player.deliver(new ClientboundStartConfiguration());
		IllegalStateException configuring = assertThrows(IllegalStateException.class, this::sendAction);
		player.deliver(login());
		player.rejoin();

		assertThrows(IllegalStateException.class, this::sendAction);
		assertEquals("Player 'Alice' is not in the game, so it does not send on 'example:action'; it sends payloads "
				+ "from joining the game until it leaves it", configuring.getMessage());
		assertEquals(1, player.sent(ServerboundCustomPayload.class).size());
	}

	@Test
	void emitsThePayloadsTheServerSendsOnChannelsClaimedTowardsTheClient() {
		extension.bind(player, operations);
		player.connect();

		player.deliver(new ClientboundCustomPayload(SETUP, new byte[]{1}));
		player.deliver(new ClientboundCustomPayload(Key.minecraft("brand"), new byte[]{2}));
		player.deliver(login());
		player.deliver(new ClientboundCustomPayload(SYNC, PAYLOAD));
		player.deliver(new ClientboundCustomPayload(ACTION, new byte[]{3}));
		player.deliver(new ClientboundCustomPayload(SHARED, new byte[]{4}));

		List<ChannelPayload> received = player.emitted(PayloadsChannel.RECEIVED);
		assertEquals(List.of(SETUP, SYNC, SHARED), received.stream().map(ChannelPayload::channel).toList());
		assertArrayEquals(PAYLOAD, received.get(1).payload());
	}

	@Test
	void stopsListeningAndObservingConnectionsWhenClosed() {
		WorkerBinding binding = extension.bind(player, operations);
		join();

		binding.close();
		player.deliver(new ClientboundCustomPayload(SYNC, PAYLOAD));

		assertFalse(player.protocol().wants(ClientboundCustomPayload.class));
		assertFalse(player.protocol().wants(ClientboundLogin.class));
		assertEquals(List.of(), player.emittedEvents());
	}

	@Test
	void isUnavailableForAReleaseWithoutCustomPayloads() {
		TestJavaPlayer old = new TestJavaPlayer("Alice", type -> type != ServerboundCustomPayload.class);

		assertThrows(ProtocolUnavailableException.class, () -> extension.bind(old, operations));
		old.connect();

		assertEquals(List.of(), operations.registered());
		assertFalse(old.protocol().wants(ClientboundCustomPayload.class));
	}

	@Test
	void bindsWithoutAConfigurationPhaseOnReleasesBeforeIt() {
		TestJavaPlayer old = new TestJavaPlayer("Alice", type -> type != ClientboundStartConfiguration.class);

		extension.bind(old, operations);

		assertEquals(List.of("payloads.send"), operations.registered());
		assertTrue(old.protocol().wants(ClientboundLogin.class));
		assertFalse(old.protocol().wants(ClientboundStartConfiguration.class));
	}

	@Test
	void isUnavailableForAPlayerThatDoesNotSpeakTheJavaProtocol() {
		TestWorkerPlayer silent = new TestWorkerPlayer("Alice");

		assertThrows(ProtocolUnavailableException.class, () -> extension.bind(silent, operations));
		silent.connect();

		assertEquals(List.of(), operations.registered());
		assertEquals(List.of(), silent.emittedEvents());
	}

	private void sendAction() {
		operations.call(PayloadsChannel.SEND, new ChannelPayload(ACTION, PAYLOAD));
	}

	private void join() {
		player.connect();
		player.deliver(login());
	}

	private static ClientboundLogin login() {
		return ClientboundLogin.builder()
				.entityId(new EntityId(1))
				.level(Key.minecraft("overworld"))
				.dimension(Key.minecraft("overworld"))
				.dimensionType(DimensionType.known(Key.minecraft("overworld")))
				.build();
	}

	private static PayloadChannel channel(Key id, ChannelPhase phase, ChannelFlow flow) {
		return PayloadChannel.builder().id(id.toString()).version("1").phase(phase).flow(flow).build();
	}
}
