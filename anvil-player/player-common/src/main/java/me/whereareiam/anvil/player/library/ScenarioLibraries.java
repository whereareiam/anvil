package me.whereareiam.anvil.player.library;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.CleanupFailures;
import me.whereareiam.anvil.player.api.library.ProtocolLibrary;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The protocol libraries of one scenario: creates each library the first time a player selects it and closes the
 * libraries it created, with their workers.
 */
@RequiredArgsConstructor
public final class ScenarioLibraries implements AutoCloseable {
	/**
	 * Creates an installed library by its identifier.
	 */
	private final @NotNull Function<String, ProtocolLibrary> creation;
	private final Map<String, ProtocolLibrary> created = new LinkedHashMap<>();
	private boolean closed;

	/**
	 * Returns the library with the given identifier, creating it the first time.
	 *
	 * @param id installed library identifier
	 * @return the library, created once per scenario
	 * @throws IllegalStateException when the scenario's libraries are closed
	 */
	public synchronized @NotNull ProtocolLibrary library(@NotNull String id) {
		if (closed) throw new IllegalStateException("The scenario's protocol libraries are closed");

		return created.computeIfAbsent(id, creation);
	}

	/**
	 * Closes every library created so far, each even when another fails, and refuses later ones.
	 */
	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;

		Throwable failure = null;
		for (ProtocolLibrary library : List.copyOf(created.values()).reversed())
			failure = CleanupFailures.attempt(library::close, failure);
		created.clear();
		CleanupFailures.rethrow(failure);
	}
}
