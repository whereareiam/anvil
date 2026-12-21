package me.whereareiam.anvil.runner.protocol;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.tooling.api.ToolingSession;
import me.whereareiam.anvil.tooling.api.model.LogEvent;
import me.whereareiam.anvil.tooling.api.model.SessionSnapshot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Publishes what a session shows to a connection: each snapshot that differs from the last one published, and the
 * session's output, polled while the connection is served.
 */
@RequiredArgsConstructor
final class ToolingSessionEvents {
	private final @NotNull ToolingSession session;
	private final @NotNull ToolingProtocolWriter writer;
	private final ScheduledExecutorService events = Executors.newSingleThreadScheduledExecutor();
	private @Nullable SessionSnapshot lastSnapshot;

	/**
	 * Starts polling the session.
	 */
	void start() {
		events.scheduleWithFixedDelay(this::publish, 0, 250, TimeUnit.MILLISECONDS);
	}

	/**
	 * Stops polling the session; a poll in progress is interrupted.
	 */
	void stop() {
		events.shutdownNow();
	}

	/**
	 * Publishes the session's snapshot when it changed, and the output it drained.
	 */
	synchronized void publish() {
		try {
			SessionSnapshot snapshot = session.snapshot();
			if (!snapshot.equals(lastSnapshot)) {
				writer.snapshot(snapshot);
				lastSnapshot = snapshot;
			}
			for (LogEvent event : session.drainLogs()) writer.log(event);
		} catch (RuntimeException failure) {
			// One failed poll is recoverable: the next poll publishes a fresh snapshot. An error frame would
			// make the client close the whole connection, so report it as a diagnostic instead.
			System.err.println("Could not publish an Anvil session snapshot: " + failure);
		} catch (Error failure) {
			writer.error(failure);
		}
	}
}
