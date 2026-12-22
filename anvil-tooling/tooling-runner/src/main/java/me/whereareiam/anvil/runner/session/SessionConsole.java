package me.whereareiam.anvil.runner.session;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.presentation.model.PresentationMetadata;
import me.whereareiam.anvil.api.process.ConsoleWatch;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.console.model.ConsoleOutput;
import me.whereareiam.anvil.runner.scenario.DisplayNameResolver;
import me.whereareiam.anvil.tooling.api.model.LogEvent;
import me.whereareiam.anvil.tooling.api.process.model.ProcessSnapshot;
import me.whereareiam.anvil.tooling.api.process.type.ProcessState;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Owns console cursors, process generations, and bounded retained output for one runner session. */
@RequiredArgsConstructor
public final class SessionConsole {
	private static final int PENDING_LOG_LIMIT = 4000;
	private final @NotNull Supplier<String> sessionId;
	private final ReentrantLock monitor = new ReentrantLock();
	private final Set<UUID> observedExecutions = new HashSet<>();
	private final Map<String, ConsoleCursor> consoles = new LinkedHashMap<>();
	private final List<LogEvent> pendingLogs = new ArrayList<>();
	private final List<ConsoleCursor> retiredConsoles = new ArrayList<>();
	private Map<String, PresentationMetadata> metadata = Map.of();

	public void beginRun(@NotNull Map<String, PresentationMetadata> metadata) {
		monitor.lock();
		try {
			pendingLogs.addAll(drainLogs());
			boundPendingLogs();
			consoles.clear();
			observedExecutions.clear();
			retiredConsoles.clear();
			this.metadata = Map.copyOf(metadata);
		} finally {
			monitor.unlock();
		}
	}

	public void processCreated(@NotNull RunningProcess process) {
		monitor.lock();
		try {
			ConsoleCursor cursor = consoles.get(process.name());
			UUID executionId = process.executionId();
			if (!observedExecutions.add(executionId)) return;
			if (cursor != null) retiredConsoles.add(cursor);
			consoles.put(process.name(), new ConsoleCursor(sessionId.get(), process, executionId));
		} finally {
			monitor.unlock();
		}
	}

	public @NotNull List<ProcessSnapshot> descriptors() {
		monitor.lock();
		try {
			return consoles.values().stream().map(cursor -> {
				RunningProcess process = cursor.process;
				return ProcessSnapshot.builder().name(process.name()).executionId(process.executionId())
						.displayName(DisplayNameResolver.resolve(process.name(), metadata.get(process.name())))
						.state(ProcessState.fromWireValue(process.state().name()))
						.host(process.address().getHostString())
						.port(process.address().getPort())
						.workDirectory(process.files().location()).build();
			}).toList();
		} finally {
			monitor.unlock();
		}
	}

	public @NotNull List<String> tail(@NotNull String process, int maximumLines) {
		monitor.lock();
		try {
			ConsoleCursor cursor = consoles.get(process);
			if (cursor == null) throw new NoSuchElementException("Unknown process: " + process);
			return cursor.process.console().tail(maximumLines);
		} finally {
			monitor.unlock();
		}
	}

	public @NotNull List<LogEvent> drain() {
		monitor.lock();
		try {
			return drainLogs();
		} finally {
			monitor.unlock();
		}
	}

	private @NotNull List<LogEvent> drainLogs() {
		List<LogEvent> events = new ArrayList<>(pendingLogs);
		pendingLogs.clear();
		Stream.concat(retiredConsoles.stream(), consoles.values().stream()).forEach(cursor -> {
			ConsoleOutput output = cursor.output.read(2000);
			if (output.truncated())
				events.add(cursor.event(cursor.sequence, "[Anvil] Earlier console output was evicted from bounded history."));
			output.lines().forEach(line -> events.add(cursor.event(line.sequence(), line.text())));
			if (!output.lines().isEmpty()) cursor.sequence = output.lines().getLast().sequence();
			cursor.drained = output.closed() && output.lines().size() < 2000;
		});
		retiredConsoles.removeIf(cursor -> cursor.drained);

		return List.copyOf(events);
	}

	private void boundPendingLogs() {
		if (pendingLogs.size() <= PENDING_LOG_LIMIT) return;
		LogEvent lastEvicted = pendingLogs.get(pendingLogs.size() - PENDING_LOG_LIMIT);
		pendingLogs.subList(0, pendingLogs.size() - PENDING_LOG_LIMIT + 1).clear();
		pendingLogs.addFirst(LogEvent.builder().sessionId(lastEvicted.sessionId()).process(lastEvicted.process())
				.executionId(lastEvicted.executionId()).sequence(lastEvicted.sequence())
				.text("[Anvil] Earlier undelivered session output was evicted from bounded history.").build());
	}

	private static final class ConsoleCursor {
		private final String sessionId;
		private final RunningProcess process;
		private final UUID executionId;
		private boolean drained;
		private final ConsoleWatch output;
		private long sequence;
		private ConsoleCursor(String sessionId, RunningProcess process, UUID executionId) {
			this.sessionId = sessionId; this.process = process; this.executionId = executionId;
			this.output = process.console().watchFromStart();
		}
		private LogEvent event(long sequence, String text) { return LogEvent.builder().sessionId(sessionId).process(process.name())
				.executionId(executionId).sequence(sequence).text(text).build(); }
	}
}
