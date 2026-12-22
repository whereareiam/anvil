package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.player.api.channel.model.OperationDescriptor;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.type.WorkerControlOperation;
import me.whereareiam.anvil.player.library.mcprotocol.worker.channel.WorkerControlChannel;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.RecordingClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerResponse;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerConnection;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.worker.player.model.WorkerProfile;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageWriter;
import me.whereareiam.anvil.player.worker.WorkerExtensions;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McProtocolWorkerTest {
	private static final OperationDescriptor<Void, String> IDENTITY =
			new OperationDescriptor<>("example.identity", Void.class, String.class);
	private static final OperationDescriptor<String, String> GREET = new OperationDescriptor<>("example.greet", String.class, String.class);

	private final WorkerMessageCodec codec = new WorkerMessageCodec();

	@Test
	void dispatchesPlayerLifecycleAndTypedExtensionOperationsUntilShutdown() throws Exception {
		UUID identity = UUID.randomUUID();
		var options = WorkerPlayerOptions.builder()
				.profile(WorkerProfile.builder().name("Alice").uniqueId(identity).build())
				.minecraftVersion("1.21.11")
				.language("en_us")
				.client(WorkerClient.of(PlayerClient.vanilla()))
				.connection(WorkerConnection.builder().host("localhost").port(25565).build())
				.build();
		var empty = JsonNodeFactory.instance.objectNode();
		String input = String.join("\n",
				request(1, "create", codec.controlRequest(WorkerControlChannel.CREATE_PLAYER, options)),
				request(2, IDENTITY.id(), codec.envelope(null)),
				request(3, GREET.id(), codec.envelope("Bob")),
				request(4, GREET.id(), codec.envelope(null)),
				request(5, "create", codec.controlRequest(WorkerControlChannel.CREATE_PLAYER, options)),
				request(6, "destroy", empty),
				request(7, IDENTITY.id(), codec.envelope(null)),
				request(8, "shutdown", empty),
				request(9, "create", codec.controlRequest(WorkerControlChannel.CREATE_PLAYER, options))
		);
		var output = new ByteArrayOutputStream();
		var writer = new WorkerMessageWriter(new PrintStream(output, true, StandardCharsets.UTF_8));
		var registry = new WorkerExtensions(
				McProtocolClient.LIBRARY_ID,
				WorkerControlOperation.wireNames(),
				List.of(new IdentityExtension())
		);
		try (var worker = new McProtocolWorker<>(new RecordingClient(), SegmentRoots.none(), registry, writer)) {
			worker.run(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
		}

		var responses = output.toString(StandardCharsets.UTF_8).lines()
				.map(line -> assertInstanceOf(WorkerResponse.class, codec.decodeMessage(line).orElseThrow())).toList();
		assertEquals(8, responses.size());
		assertTrue(responses.getFirst().success());
		assertEquals(
				Set.of("example.identity"),
				codec.openControlResponse(WorkerControlChannel.CREATE_PLAYER, responses.getFirst().result()).capabilities()
		);
		assertEquals(identity.toString(), codec.open(responses.get(1).result(), String.class));
		assertEquals("Alice greets Bob", codec.open(responses.get(2).result(), String.class));
		assertEquals("IllegalArgumentException: Invalid player message for java.lang.String", responses.get(3).error());
		assertTrue(responses.get(4).error().contains("already exists"));
		assertTrue(responses.get(5).success());
		assertTrue(responses.get(6).error().contains("Unknown worker player"));
		assertTrue(responses.get(7).success());
	}

	private String request(long id, String operation, JsonNode arguments) {
		return codec.encodeRequest(WorkerRequest.builder()
				.id(id)
				.operation(operation)
				.player("player")
				.arguments(arguments)
				.build());
	}

	private static final class IdentityExtension implements WorkerExtension {
		public @NotNull String id() { return "example.identity"; }
		public @NotNull Optional<String> libraryId() { return Optional.of("mcprotocol"); }

		public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext player, @NotNull OperationRegistry operations) {
			operations.register(IDENTITY, ignored -> player.uniqueId().toString());
			operations.register(GREET, name -> player.name() + " greets " + name);
			return () -> { };
		}
	}
}
