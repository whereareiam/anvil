package me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol;

import me.whereareiam.anvil.integration.intellij.scenario.log.SessionLogEntry;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.process.ToolingConnection;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.model.ToolingExchange;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.model.ToolingMessage;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import me.whereareiam.anvil.tooling.api.model.ToolingOperation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * One connection to the runner: reads what it reports, and is the door to asking it something.
 */
public final class ToolingClient {
	private final @NotNull ToolingMessageCodec codec = new ToolingMessageCodec();
	private final @NotNull ToolingRequests requests;
	private final @NotNull Consumer<SessionSnapshot> snapshots;
	private final @NotNull Consumer<SessionLogEntry> output;
	private final @NotNull Consumer<Throwable> failures;

	public ToolingClient(
			@NotNull ToolingConnection connection,
			@NotNull Executor executor,
			@NotNull Consumer<SessionSnapshot> snapshots,
			@NotNull Consumer<SessionLogEntry> output,
			@NotNull Consumer<Throwable> failures
	) {
		this.snapshots = snapshots;
		this.output = output;
		this.failures = failures;

		requests = new ToolingRequests(connection, executor, codec);
	}

	/**
	 * Completes when the runner is ready for requests, or fails with the reason the connection closed before that.
	 */
	public @NotNull CompletableFuture<Void> ready() {
		return requests.ready();
	}

	/**
	 * Handles one line from the runner; a line that breaks the protocol closes the connection.
	 */
	public void receive(@NotNull String line) {
		try {
			switch (codec.read(line)) {
				case ToolingMessage.Ready ignored -> requests.open();
				case ToolingMessage.Snapshot event -> snapshots.accept(event.value());
				case ToolingMessage.Output event -> {
					var entry = event.value();
					output.accept(new SessionLogEntry(entry.process(), entry.executionId(),
							entry.sequence(), entry.text() + "\n", false));
				}
				case ToolingMessage.Failure event -> throw new IOException(event.message());
				case ToolingMessage.Response event -> requests.complete(event);
				case ToolingMessage.Queued ignored -> {}
			}
		} catch (Exception failure) {
			close(failure);
			failures.accept(failure);
		}
	}

	/**
	 * Fails every open request, and each later one, with the given reason.
	 */
	public void close(@NotNull Throwable failure) {
		requests.close(failure);
	}

	/**
	 * Submits a declared operation. Submission completes when its frame has been written; the
	 * result completes after the correlated payload has been decoded with the declared schema.
	 */
	public <Q, R> @NotNull ToolingExchange<R> request(@NotNull ToolingOperation<Q, R> operation, @Nullable Q payload) {
		return requests.request(operation, payload);
	}
}
