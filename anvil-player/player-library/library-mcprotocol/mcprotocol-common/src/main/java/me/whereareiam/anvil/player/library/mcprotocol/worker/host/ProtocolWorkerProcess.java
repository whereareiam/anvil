package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.channel.model.OperationDescriptor;
import me.whereareiam.anvil.player.api.library.ProtocolWorkerLauncher;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.api.library.model.WorkerLaunch;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.CleanupFailures;
import me.whereareiam.anvil.player.library.mcprotocol.model.AuthenticationSession;
import me.whereareiam.anvil.player.library.mcprotocol.worker.channel.WorkerControlChannel;
import me.whereareiam.anvil.player.library.mcprotocol.worker.child.McProtocolWorkerMain;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerEvent;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerReady;
import me.whereareiam.anvil.player.library.mcprotocol.worker.message.model.WorkerResponse;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * Owns one isolated worker process shared by players using the same library release.
 */
public final class ProtocolWorkerProcess implements AutoCloseable {
	private static final Duration STARTUP_TIMEOUT = Duration.ofSeconds(30);
	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(45);
	private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(5);
	private static final int EVENT_LOOP_THREADS = 4;
	/**
	 * Java release the worker's own classes are compiled for, which a release that needs less does not lower.
	 */
	private static final int WORKER_JAVA = 21;

	/**
	 * The release this worker loaded, which every player it owns speaks.
	 */
	@Getter(AccessLevel.PACKAGE)
	private final @NotNull ProtocolRelease release;
	private final WorkerMessageCodec codec = new WorkerMessageCodec();
	private final Map<String, RemoteProtocolPlayer> players = new ConcurrentHashMap<>();
	private final CompletableFuture<Void> ready = new CompletableFuture<>();
	private final WorkerDiagnostics diagnostics = new WorkerDiagnostics();

	private final Process process;
	private final WorkerRpcClient requests;
	/**
	 * The capabilities the ready worker cannot install, with the reason for each, as immutable reasons keyed by
	 * capability ID.
	 */
	@Getter(AccessLevel.PACKAGE)
	private volatile @NotNull Map<String, String> unavailableCapabilities = Map.of();

	/**
	 * Launches and validates the worker of one release before exposing its request channel.
	 *
	 * @param release release the worker loads
	 * @param closure the release's verified runtime closure in classpath order
	 * @param launcher starts the worker JVM where the scenario's processes run
	 * @throws IllegalStateException when the worker would run on a Java version below the release's minimum, its
	 * class path is invalid, or it does not become ready
	 */
	public ProtocolWorkerProcess(@NotNull ProtocolRelease release, @NotNull List<Path> closure, @NotNull ProtocolWorkerLauncher launcher) {
		this.release = release;
		process = launch(closure, launcher);
		requests = new WorkerRpcClient(process.getOutputStream());

		CleanupFailures.undoing(process::destroyForcibly, this::awaitReady);
	}

	/**
	 * Creates an initially disconnected player owned by this worker.
	 *
	 * @param request        resolved player options
	 * @param authentication optional online session delivered only over private stdin
	 * @return host-side handle for the child worker's native player
	 */
	public @NotNull ProtocolPlayer create(@NotNull PlayerRequest request, @Nullable AuthenticationSession authentication) {
		return new RemoteProtocolPlayer(this, request, authentication);
	}

	void register(@NotNull String id, @NotNull RemoteProtocolPlayer player) {
		players.put(id, player);
	}

	void unregister(@NotNull String id) {
		players.remove(id);
	}

	@NotNull JsonNode request(@NotNull String operation, @Nullable String playerId, @NotNull Consumer<ObjectNode> arguments) {
		ObjectNode payload = JsonNodeFactory.instance.objectNode();
		arguments.accept(payload);
		return request(operation, playerId, payload, REQUEST_TIMEOUT);
	}

	<Q, R> @Nullable R control(@NotNull OperationDescriptor<Q, R> operation, @Nullable String playerId, @Nullable Q arguments) {
		JsonNode result = request(operation.id(), playerId, codec.controlRequest(operation, arguments), REQUEST_TIMEOUT);

		return codec.openControlResponse(operation, result);
	}

	private JsonNode request(String operation, @Nullable String playerId, JsonNode arguments, Duration timeout) {
		try {
			return requests.request(operation, playerId, arguments, timeout);
		} catch (IllegalStateException exception) {
			throw new IllegalStateException(exception.getMessage() + diagnostics.tail(), exception);
		}
	}

	void recordDiagnostic(@NotNull String message) {
		diagnostics.remember(message);
	}

	@NotNull String diagnosticTail() {
		return diagnostics.tail();
	}

	private Process launch(List<Path> closure, ProtocolWorkerLauncher launcher) {
		List<Path> hostEntries = WorkerClasspath.hostEntries(Thread.currentThread().getContextClassLoader());
		List<Path> classpath = new WorkerClasspath().resolve(release, closure, hostEntries);
		List<Path> resolvedClosure = closure.stream().map(Path::toAbsolutePath).toList();
		WorkerLaunch launch = WorkerLaunch.builder()
				.closure(resolvedClosure)
				.engineEntries(classpath.stream().filter(entry -> !resolvedClosure.contains(entry)).toList())
				.mainClass(McProtocolWorkerMain.class.getName())
				.jvmArgument("-Dorg.slf4j.simpleLogger.logFile=System.err")
				.jvmArgument("-Dorg.slf4j.simpleLogger.defaultLogLevel=warn")
				// Netty defaults to two event loops per processor. Older MCProtocolLib releases open one io_uring
				// ring per loop, which exhausts the locked-memory limit on machines with many processors.
				.jvmArgument("-Dio.netty.eventLoopThreads=" + EVENT_LOOP_THREADS)
				.argument(release.version().toString())
				.argument(Integer.toString(release.protocolNumber()))
				.javaVersion(Math.max(release.javaVersion(), WORKER_JAVA))
				.build();

		try {
			return launcher.launch(launch);
		} catch (IOException exception) {
			throw startupFailure(exception);
		}
	}

	/**
	 * Reads the worker's output and waits until it reports that it is ready.
	 */
	private void awaitReady() {
		startReaders();
		try {
			ready.get(STARTUP_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw startupFailure(exception);
		} catch (ExecutionException | TimeoutException exception) {
			throw startupFailure(exception);
		}
	}

	private IllegalStateException startupFailure(Exception cause) {
		return new IllegalStateException("Could not start protocol worker for MCProtocolLib "
				+ release.libraryVersion() + diagnostics.tail(), cause);
	}

	private void startReaders() {
		String name = "anvil-player-" + release.version();
		Thread.ofPlatform().daemon().name(name + "-stdout").start(() -> read(process.getInputStream(), this::handleLine));
		Thread.ofPlatform().daemon().name(name + "-stderr").start(() -> read(process.getErrorStream(), diagnostics::remember));
		process.onExit().thenRun(() -> fail(new IllegalStateException("Protocol worker exited with "
				+ process.exitValue() + diagnostics.tail())));
	}

	private void read(InputStream input, Consumer<String> lines) {
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
			String line;
			while ((line = reader.readLine()) != null) lines.accept(line);
		} catch (IOException | RuntimeException exception) {
			if (!process.isAlive()) return;
			diagnostics.remember("Worker output failed: " + exception.getClass().getSimpleName());
			fail(exception);
		}
	}

	private void handleLine(String line) {
		var message = codec.decodeMessage(line);
		if (message.isEmpty()) {
			diagnostics.remember(line);
			return;
		}

		switch (message.get()) {
			case WorkerResponse response -> requests.accept(response);
			case WorkerReady announcement -> acceptReady(announcement);
			case WorkerEvent event -> {
				RemoteProtocolPlayer player = players.get(event.player());
				if (player != null) player.event(event.event(), event.payload());
			}
		}
	}

	private void acceptReady(WorkerReady message) {
		int actual = message.protocol();
		if (actual != release.protocolNumber()) {
			ready.completeExceptionally(new IllegalStateException("Resolved worker protocol " + actual
					+ " but expected " + release.protocolNumber()));
			return;
		}

		String key = release.version().toString();
		if (!key.equals(message.release())) {
			ready.completeExceptionally(new IllegalStateException("Resolved worker release " + message.release()
					+ " but expected " + key));
			return;
		}

		// Later failures of this worker report the segments it runs with its output.
		diagnostics.remember("[Anvil] Info: the MCProtocolLib " + release.libraryVersion() + " worker selected the segments "
				+ new TreeMap<>(message.segments()));
		unavailableCapabilities = Map.copyOf(message.unavailable());
		ready.complete(null);
	}

	private void fail(Throwable failure) {
		ready.completeExceptionally(failure);
		requests.fail(failure);
	}

	/**
	 * Requests graceful worker shutdown and escalates to termination if needed.
	 */
	@Override
	public void close() {
		if (!process.isAlive()) return;

		try {
			request(WorkerControlChannel.SHUTDOWN.id(), null, codec.controlRequest(WorkerControlChannel.SHUTDOWN, null),
					SHUTDOWN_TIMEOUT);
		} catch (IllegalStateException refused) {
			process.destroy();
		}

		try {
			if (!process.waitFor(SHUTDOWN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS))
				process.destroyForcibly();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			process.destroyForcibly();
		} finally {
			requests.fail(new IllegalStateException("Protocol worker is closed"));
			players.clear();
		}
	}
}
