package me.whereareiam.anvil.integration.junit.scenario;

import me.whereareiam.anvil.integration.junit.ScenarioResources;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The objects one scenario owns, found by parameter type and closed in reverse order of ownership.
 */
public final class OwnedResources implements ScenarioResources, AutoCloseable {
	private final List<Object> resources = new ArrayList<>();

	@Override
	public synchronized <T> @NotNull T own(@NotNull T resource) {
		resources.add(Objects.requireNonNull(resource, "resource"));
		return resource;
	}

	/**
	 * Returns the one owned object of a type.
	 *
	 * @param type the type, which the object is an instance of
	 * @param <T> the type
	 * @return the object, or null when the scenario owns none of the type
	 * @throws ExtensionConfigurationException when several owned objects are of the type
	 */
	synchronized <T> @Nullable T find(@NotNull Class<T> type) {
		List<T> matches = resources.stream().filter(type::isInstance).map(type::cast).toList();
		if (matches.size() > 1)
			throw new ExtensionConfigurationException("The scenario owns several resources of type " + type.getName()
					+ "; request a more specific type");

		return matches.isEmpty() ? null : matches.getFirst();
	}

	/**
	 * Closes every closeable object, keeping the first failure and suppressing later ones.
	 */
	@Override
	public synchronized void close() {
		Throwable failure = null;
		for (Object resource : resources.reversed()) {
			if (!(resource instanceof AutoCloseable closeable)) continue;

			Throwable closing = CleanupFailures.attempt(closeable::close, null);
			if (closing == null) continue;
			if (closing instanceof Exception && !(closing instanceof RuntimeException))
				closing = new IllegalStateException("Could not close scenario resource " + resource, closing);
			failure = CleanupFailures.add(failure, closing);
		}
		resources.clear();
		CleanupFailures.rethrow(failure);
	}
}
