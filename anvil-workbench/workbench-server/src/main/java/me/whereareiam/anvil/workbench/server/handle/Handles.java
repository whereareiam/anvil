package me.whereareiam.anvil.workbench.server.handle;

import me.whereareiam.anvil.workbench.server.CleanupFailures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The objects one engine holds on the workbench, such as execution sessions, process targets, running processes and
 * prepared workspaces, by the random handle the engine names them with. Each is held as its {@link HandleKind}, and
 * only a request for that kind finds it. A stream connection finds its object here and must present the token of
 * the engine that owns it.
 */
public final class Handles {
	private final Map<String, Entry<?>> entries = new ConcurrentHashMap<>();

	/**
	 * Registers an object for an engine.
	 *
	 * @param owner token of the engine that owns it
	 * @param kind kind of the object
	 * @param value object
	 * @param release how to release it when the engine goes away without doing so itself
	 * @param <T> type of the object
	 * @return the object's handle
	 */
	public <T> @NotNull String register(
			@NotNull String owner,
			@NotNull HandleKind<T> kind,
			@NotNull T value,
			@NotNull AutoCloseable release
	) {
		String handle = UUID.randomUUID().toString();
		entries.put(handle, new Entry<>(owner, kind, value, release));
		return handle;
	}

	/**
	 * Returns whether an engine holds an object of a kind under a handle.
	 *
	 * @param owner token of the asking engine
	 * @param handle handle the engine named
	 * @param kind kind of the object
	 * @return true when the engine holds one
	 */
	public boolean holds(@NotNull String owner, @NotNull String handle, @NotNull HandleKind<?> kind) {
		return matches(entries.get(handle), owner, kind);
	}

	/**
	 * Returns an engine's object of a kind.
	 *
	 * @param owner token of the asking engine
	 * @param handle handle the engine named
	 * @param kind kind of the object
	 * @param <T> type of the object
	 * @return the object
	 * @throws IllegalArgumentException when the engine holds no such object
	 */
	public <T> @NotNull T get(@NotNull String owner, @NotNull String handle, @NotNull HandleKind<T> kind) {
		Entry<?> entry = entries.get(handle);
		if (!matches(entry, owner, kind))
			throw new IllegalArgumentException("The workbench holds no " + kind + " " + handle + " for this engine");

		return kind.type().cast(entry.value());
	}

	/**
	 * Forgets an object its engine released itself.
	 *
	 * @param owner token of the engine
	 * @param handle handle of the object
	 * @param kind kind of the object
	 * @param <T> type of the object
	 * @return the object, or null when the engine held none of that kind
	 */
	public <T> @Nullable T remove(@NotNull String owner, @NotNull String handle, @NotNull HandleKind<T> kind) {
		Entry<?> entry = entries.get(handle);
		if (!matches(entry, owner, kind) || !entries.remove(handle, entry)) return null;

		return kind.type().cast(entry.value());
	}

	/**
	 * Releases everything an engine still holds, newest first, after its control connection ended.
	 *
	 * @param owner token of the engine
	 * @return failures of the releases, each attempted
	 */
	public @NotNull List<Throwable> releaseAll(@NotNull String owner) {
		List<Map.Entry<String, Entry<?>>> owned = new ArrayList<>(entries.entrySet().stream()
				.filter(entry -> entry.getValue().owner().equals(owner)).toList());
		Collections.reverse(owned);

		List<Throwable> failures = new ArrayList<>();
		for (Map.Entry<String, Entry<?>> entry : owned) {
			entries.remove(entry.getKey());
			Throwable failure = CleanupFailures.attempt(entry.getValue().release()::close, null);
			if (failure != null) failures.add(failure);
		}

		return failures;
	}

	private static boolean matches(@Nullable Entry<?> entry, String owner, HandleKind<?> kind) {
		return entry != null && entry.owner().equals(owner) && entry.kind() == kind;
	}

	private record Entry<T>(String owner, HandleKind<T> kind, T value, AutoCloseable release) {
	}
}
