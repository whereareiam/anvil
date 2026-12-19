package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerPlayerCapabilities;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerPlayerOptions;
import me.whereareiam.anvil.player.library.mcprotocol.model.worker.WorkerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.type.WorkerControlOperation;
import me.whereareiam.anvil.player.library.mcprotocol.worker.channel.WorkerControlChannel;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageWriter;
import me.whereareiam.anvil.player.worker.WorkerExtensions;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Owns worker players and sequential lifecycle dispatch; capability operations stay in their registry and
 * adapters in the worker's segments.
 *
 * @param <S> the native session type of the release's client
 */
@RequiredArgsConstructor
final class McProtocolWorker<S> implements AutoCloseable {
	private final @NotNull McProtocolClient<S> client;
	private final @NotNull WorkerSegments segments;
	private final @NotNull WorkerExtensions capabilities;
	private final @NotNull WorkerMessageWriter responses;

	private final WorkerMessageCodec codec = new WorkerMessageCodec();
	private final Map<String, McProtocolPlayer<S>> players = new LinkedHashMap<>();
	private boolean running = true;

	void run(@NotNull InputStream input) throws IOException {
		try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
			String line;
			while (running && (line = reader.readLine()) != null)
				handle(codec.decodeRequest(line));
		}
	}

	private void handle(WorkerRequest request) {
		try {
			var control = WorkerControlOperation.find(request.operation());
			JsonNode result = control.isPresent()
					? execute(control.get(), request)
					: require(request.player()).execute(request.operation(), request.arguments());
			responses.success(request.id(), result);
		} catch (Exception | LinkageError | AssertionError failure) {
			responses.failure(request.id(), failure);
		}
	}

	private JsonNode execute(WorkerControlOperation operation, WorkerRequest request) {
		return switch (operation) {
			case CREATE_PLAYER -> codec.controlResponse(WorkerControlChannel.CREATE_PLAYER, create(request));
			case DESTROY_PLAYER -> {
				destroy(request.player());
				yield codec.controlResponse(WorkerControlChannel.DESTROY_PLAYER, null);
			}
			case SHUTDOWN -> {
				running = false;
				yield codec.controlResponse(WorkerControlChannel.SHUTDOWN, null);
			}
		};
	}

	private WorkerPlayerCapabilities create(WorkerRequest request) {
		String id = requirePlayerId(request.player());
		if (players.containsKey(id)) throw new IllegalArgumentException("Player already exists: " + id);

		WorkerPlayerOptions options = codec.openControlRequest(WorkerControlChannel.CREATE_PLAYER, request.arguments());
		int port = options.connection().port();
		if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid worker player options");
		McProtocolPlayer<S> player = new McProtocolPlayer<>(
				id,
				options,
				client,
				segments,
				responses,
				capabilities
		);
		WorkerPlayerCapabilities installed = player.initialize();
		players.put(id, player);

		return installed;
	}

	private void destroy(@Nullable String id) {
		McProtocolPlayer<S> removed = players.remove(requirePlayerId(id));
		if (removed != null)
			removed.close();
	}

	private McProtocolPlayer<S> require(@Nullable String id) {
		McProtocolPlayer<S> player = players.get(requirePlayerId(id));
		if (player == null) throw new IllegalArgumentException("Unknown worker player: " + id);
		return player;
	}

	private String requirePlayerId(@Nullable String id) {
		if (id == null || id.isBlank()) throw new IllegalArgumentException("Worker operation requires a player ID");
		return id;
	}

	@Override
	public void close() {
		running = false;
		Throwable failure = null;
		for (McProtocolPlayer<S> player : players.values()) {
			try {
				player.close();
			} catch (RuntimeException | Error exception) {
				if (failure == null) {
					failure = exception;
					continue;
				}

				if (failure != exception) failure.addSuppressed(exception);
			}
		}
		players.clear();
		if (failure instanceof RuntimeException exception) throw exception;
		if (failure instanceof Error error) throw error;
	}
}
