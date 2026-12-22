package me.whereareiam.anvil.player.worker;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.channel.OperationDescriptor;
import me.whereareiam.anvil.player.api.model.player.ViewRotation;
import me.whereareiam.anvil.player.api.worker.NativeSessions;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.SessionPort;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceConfigurationError;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * One player's operations and extension bindings, which {@link WorkerExtensions#bind} creates. Operations are
 * registered only through each extension's scope while the player binds.
 *
 * <pre>{@code
 * PlayerBindings bindings = extensions.bind(player, protocols);
 * WorkerOperation<?, ?> operation = bindings.operation("example.wave");
 * }</pre>
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class PlayerBindings implements AutoCloseable {
	private final @NotNull Set<String> reservedOperations;
	private final Map<String, WorkerOperation<?, ?>> operations = new LinkedHashMap<>();
	private final List<WorkerBinding> bindings = new ArrayList<>();
	private boolean installing = true;

	/**
	 * Binds one extension through its own scope, keeping its operations only when the binding returns.
	 *
	 * @return the linkage, service configuration or protocol failure reason, or null when the extension was bound
	 */
	@Nullable String bind(@NotNull WorkerExtension extension, @NotNull PlayerBindingContext player, @NotNull WorkerProtocols protocols) {
		var scope = new ExtensionScope(player, protocols);
		WorkerBinding binding;
		try {
			binding = CleanupFailures.undoing(scope::discard, () -> extension.bind(scope, scope));
		} catch (LinkageError | ServiceConfigurationError | ProtocolUnavailableException failure) {
			return WorkerExtensions.reason(failure);
		}

		scope.open = false;
		bindings.add(binding);
		operations.putAll(scope.pending);

		return null;
	}

	/**
	 * Ends the registration phase once every extension is bound.
	 */
	void installed() {
		installing = false;
	}

	/**
	 * Returns an operation an extension registered for the player.
	 *
	 * @param id operation ID
	 * @return the operation with its descriptor
	 * @throws IllegalArgumentException when no extension registered the operation
	 */
	public @NotNull WorkerOperation<?, ?> operation(@NotNull String id) {
		WorkerOperation<?, ?> operation = operations.get(id);
		if (operation == null) throw new IllegalArgumentException("Unknown protocol operation: " + id);

		return operation;
	}

	/**
	 * Closes every binding in reverse order, preserving the first failure and suppressing later ones.
	 */
	@Override
	public void close() {
		Throwable failure = null;
		for (WorkerBinding binding : bindings.reversed()) failure = CleanupFailures.attempt(binding::close, failure);

		bindings.clear();
		operations.clear();
		installing = false;
		CleanupFailures.rethrow(failure);
	}

	private void validate(String id) {
		if (reservedOperations.contains(id)) throw new IllegalArgumentException("Reserved lifecycle operation: " + id);
		if (id.isBlank() || (!id.contains(".") && !id.contains(":")))
			throw new IllegalArgumentException("Worker operation must be namespaced: " + id);
	}

	/**
	 * One extension's view of the player while it binds: operations are buffered and listener registrations
	 * tracked, so a binding that fails can be released completely, the bindings of its native sessions included.
	 */
	@RequiredArgsConstructor
	private final class ExtensionScope implements PlayerBindingContext, OperationRegistry {
		private final @NotNull PlayerBindingContext player;
		private final @NotNull WorkerProtocols protocols;
		private final Map<String, WorkerOperation<?, ?>> pending = new LinkedHashMap<>();
		private final List<Subscription> subscriptions = new ArrayList<>();
		private boolean open = true;

		@Override
		public <Q, R> void register(@NotNull OperationDescriptor<Q, R> operation, @NotNull Function<Q, R> handler) {
			if (!installing || !open) throw new IllegalStateException("Worker operations may only be registered while binding a player");

			String id = operation.id();
			validate(id);
			boolean duplicate = operations.containsKey(id)
					|| pending.putIfAbsent(id, new WorkerOperation<>(operation, handler)) != null;
			if (duplicate) throw new IllegalStateException("Duplicate worker operation: " + id);
		}

		private void discard() {
			open = false;
			pending.clear();
			Throwable failure = null;
			for (Subscription subscription : subscriptions.reversed())
				failure = CleanupFailures.attempt(subscription::close, failure);
			subscriptions.clear();
			CleanupFailures.rethrow(failure);
		}

		private void track(Subscription subscription) {
			if (open) subscriptions.add(subscription);
		}

		@Override
		public @NotNull String name() {
			return player.name();
		}

		@Override
		public @NotNull UUID uniqueId() {
			return player.uniqueId();
		}

		@Override
		public @NotNull MinecraftVersion clientVersion() {
			return player.clientVersion();
		}

		@Override
		public @NotNull PlayerClient client() {
			return player.client();
		}

		@Override
		public void connect() {
			player.connect();
		}

		@Override
		public void disconnect() {
			player.disconnect();
		}

		@Override
		public void rejoin() {
			player.rejoin();
		}

		@Override
		public @NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener) {
			Subscription subscription = player.bindConnection(listener);
			track(subscription);

			return subscription;
		}

		@Override
		public @NotNull ViewRotation viewRotation() {
			return player.viewRotation();
		}

		@Override
		public void viewRotation(@NotNull ViewRotation rotation) {
			player.viewRotation(rotation);
		}

		@Override
		public <E> void emit(@NotNull EventDescriptor<E> event, @Nullable E payload) {
			player.emit(event, payload);
		}

		@Override
		public <P> @NotNull P protocol(@NotNull Class<P> type) {
			return protocols.protocol(type, this::track);
		}

		@Override
		public <P> @NotNull P adapter(@NotNull Class<P> port) {
			return player.adapter(port);
		}

		@Override
		public <T> @NotNull NativeSessions<T> sessions(@NotNull SessionPort<T> port) {
			return new ScopedSessions<>(player.sessions(port), this);
		}
	}

	/**
	 * One extension's view of the player's native sessions, which tracks the bindings it makes while the
	 * extension binds.
	 */
	@RequiredArgsConstructor
	private final class ScopedSessions<T> implements NativeSessions<T> {
		private final @NotNull NativeSessions<T> sessions;
		private final @NotNull ExtensionScope scope;

		@Override
		public @NotNull T current() {
			return sessions.current();
		}

		@Override
		public boolean isCurrent(@NotNull T session) {
			return sessions.isCurrent(session);
		}

		@Override
		public @NotNull Subscription bind(@NotNull Function<T, Subscription> listener) {
			Subscription subscription = sessions.bind(listener);
			scope.track(subscription);

			return subscription;
		}
	}
}
