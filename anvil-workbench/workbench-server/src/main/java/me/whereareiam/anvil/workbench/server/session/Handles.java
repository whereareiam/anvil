package me.whereareiam.anvil.workbench.server.session;

import me.whereareiam.anvil.workbench.server.CleanupFailures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The objects one session holds on the workbench, such as execution sessions, process targets, running processes and
 * prepared workspaces, by the random handle the engine names them with. Each is held as its {@link HandleKind}, and
 * only a request for that kind finds it.
 */
public final class Handles {
	private final Map<String, Entry<?>> entries = new LinkedHashMap<>();
	private boolean released;

	/**
	 * Registers an object. One that arrives after the session ended, because its request was still running, is released
	 * at once.
	 *
	 * @param kind kind of the object
	 * @param value object
	 * @param release how to release it when the session ends before the engine did so itself
	 * @param <T> type of the object
	 * @return the object's handle
	 * @throws IllegalStateException when the session has ended
	 */
	public <T> @NotNull String register(@NotNull HandleKind<T> kind, @NotNull T value, @NotNull AutoCloseable release) {
		String handle = UUID.randomUUID().toString();
		if (hold(handle, new Entry<>(kind, value, release))) return handle;

		IllegalStateException ended = new IllegalStateException("The engine's session ended before it received its " + kind);
		CleanupFailures.attempt(release::close, ended);
		throw ended;
	}

	private synchronized boolean hold(String handle, Entry<?> entry) {
		if (released) return false;

		entries.put(handle, entry);
		return true;
	}

	/**
	 * Returns whether the session holds an object of a kind under a handle.
	 *
	 * @param handle handle the engine named
	 * @param kind kind of the object
	 * @return true when the session holds one
	 */
	public synchronized boolean holds(@NotNull String handle, @NotNull HandleKind<?> kind) {
		return matches(entries.get(handle), kind);
	}

	/**
	 * Returns an object of a kind.
	 *
	 * @param handle handle the engine named
	 * @param kind kind of the object
	 * @param <T> type of the object
	 * @return the object
	 * @throws IllegalArgumentException when the session holds no such object
	 */
	public synchronized <T> @NotNull T get(@NotNull String handle, @NotNull HandleKind<T> kind) {
		Entry<?> entry = entries.get(handle);
		if (!matches(entry, kind))
			throw new IllegalArgumentException("The workbench holds no " + kind + " " + handle + " for this session");

		return kind.type().cast(entry.value());
	}

	/**
	 * Forgets an object its engine released itself.
	 *
	 * @param handle handle of the object
	 * @param kind kind of the object
	 * @param <T> type of the object
	 * @return the object, or null when the session held none of that kind
	 */
	public synchronized <T> @Nullable T remove(@NotNull String handle, @NotNull HandleKind<T> kind) {
		Entry<?> entry = entries.get(handle);
		if (!matches(entry, kind)) return null;

		entries.remove(handle);

		return kind.type().cast(entry.value());
	}

	/**
	 * Releases everything still held, newest first, so a process ends before the target and the execution session it
	 * runs in. Nothing can be registered afterwards.
	 *
	 * @return failures of the releases, each attempted
	 */
	@NotNull List<Throwable> releaseAll() {
		List<Throwable> failures = new ArrayList<>();
		for (Entry<?> entry : drain()) {
			Throwable failure = CleanupFailures.attempt(entry.release()::close, null);
			if (failure != null) failures.add(failure);
		}

		return failures;
	}

	private synchronized List<Entry<?>> drain() {
		released = true;
		List<Entry<?>> held = List.copyOf(entries.values()).reversed();
		entries.clear();

		return held;
	}

	private static boolean matches(@Nullable Entry<?> entry, HandleKind<?> kind) {
		return entry != null && entry.kind() == kind;
	}

	private record Entry<T>(HandleKind<T> kind, T value, AutoCloseable release) {
	}
}
