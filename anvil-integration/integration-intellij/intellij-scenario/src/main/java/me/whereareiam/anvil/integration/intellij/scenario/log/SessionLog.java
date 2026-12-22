package me.whereareiam.anvil.integration.intellij.scenario.log;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.util.Disposer;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * Retains neutral output events independently of any IntelliJ console presentation.
 * <p>
 * History is bounded by a character budget, so a long-running server cannot exhaust IDE memory. The
 * oldest entries are discarded first, and a replay starts with a notice that names how many were lost.
 * Live listeners still receive every entry.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class SessionLog {
	/**
	 * Default history budget, in characters of retained output.
	 */
	public static final int DEFAULT_RETAINED_CHARACTERS = 4_000_000;

	private final int retainedCharacters;
	private final Deque<SessionLogEntry> entries = new ArrayDeque<>();
	private final List<SessionLogListener> listeners = new ArrayList<>();

	private @Nullable Integer exitCode;
	private boolean retaining = true;
	private long characters;
	private long discarded;

	public SessionLog() {
		this(DEFAULT_RETAINED_CHARACTERS);
	}

	/**
	 * Replays retained entries and completion state to the listener.
	 */
	public synchronized void replay(@NotNull SessionLogListener listener) {
		replayState(listener);
	}

	/**
	 * Atomically replays retained state and then delivers new events until the owner is disposed.
	 */
	public synchronized void subscribe(
			@NotNull SessionLogListener listener,
			@NotNull Disposable owner
	) {
		listeners.add(listener);
		Disposer.register(owner, () -> remove(listener));
		replayState(listener);
	}

	/**
	 * Reports whether the producer has published final completion.
	 */
	public synchronized boolean isFinished() {
		return exitCode != null;
	}

	/**
	 * Returns the final exit code, or null while output is active.
	 */
	public synchronized @Nullable Integer getExitCode() {
		return exitCode;
	}

	public synchronized void append(
			@Nullable String process,
			@Nullable UUID executionId,
			long sequence,
			@NotNull String text,
			boolean error
	) {
		if (exitCode != null) return;

		SessionLogEntry entry = new SessionLogEntry(process, executionId, sequence, text, error);
		if (retaining) retain(entry);

		List.copyOf(listeners).forEach(listener -> listener.appended(entry));
	}

	/**
	 * Appends a line of Anvil's own, which belongs to no process.
	 */
	public void diagnostic(@NotNull String line, boolean error) {
		append(null, null, 0, line + "\n", error);
	}

	public synchronized void clear() {
		if (exitCode != null) return;

		forgetHistory();
		List.copyOf(listeners).forEach(SessionLogListener::cleared);
	}

	public synchronized void finish(int code) {
		if (exitCode != null) return;

		exitCode = code;
		List.copyOf(listeners).forEach(listener -> listener.finished(code));
	}

	/**
	 * Stops retaining history after its owning view closes while preserving completion delivery.
	 */
	public synchronized void releaseHistory() {
		retaining = false;
		forgetHistory();
	}

	private synchronized void remove(SessionLogListener listener) {
		listeners.remove(listener);
	}

	private void retain(SessionLogEntry entry) {
		entries.addLast(entry);
		characters += entry.getText().length();
		// The newest entry stays even when it alone exceeds the budget.
		while (characters > retainedCharacters && entries.size() > 1) {
			characters -= entries.removeFirst().getText().length();
			discarded++;
		}
	}

	private void forgetHistory() {
		entries.clear();
		characters = 0;
		discarded = 0;
	}

	private void replayState(SessionLogListener listener) {
		listener.cleared();
		if (discarded > 0) {
			listener.appended(new SessionLogEntry(null, null, 0,
					"[Anvil] " + discarded + " earlier output entries were discarded to limit memory use.\n", false));
		}
		entries.forEach(listener::appended);
		if (exitCode != null) listener.finished(exitCode);
	}
}
