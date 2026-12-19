package me.whereareiam.anvil.player.worker;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.channel.OperationDescriptor;
import me.whereareiam.anvil.player.api.model.player.ViewRotation;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerExtensionsTest {
	private static final String LIBRARY = "test";
	private static final Set<String> RESERVED = Set.of("create", "destroy", "shutdown");
	private static final OperationDescriptor<Void, Integer> COUNT =
			new OperationDescriptor<>("example.count", Void.class, Integer.class);
	private static final OperationDescriptor<String, String> ECHO =
			new OperationDescriptor<>("example.echo", String.class, String.class);
	private static final EventDescriptor<String> CHANGED = new EventDescriptor<>("example.changed", String.class);

	@Test
	void selectsExtensionsByLibraryAndAssignableNativeSessionType() {
		var extensions = new WorkerExtensions<>(LIBRARY, Session.class, RESERVED, List.of(
				new Extension<>("exact", Optional.of(LIBRARY), Session.class),
				new Extension<>("sessionless", Optional.empty(), NoNativeSession.class),
				new Extension<>("supertype", Optional.of(LIBRARY), Record.class),
				new Extension<>("other-library", Optional.of("other"), Session.class),
				new Extension<>("other-session", Optional.of(LIBRARY), Integer.class)
		));

		assertEquals(Set.of("exact", "sessionless", "supertype"), extensions.capabilities());
		String reason = "requires native session java.lang.Integer, but the test worker provides "
				+ Session.class.getName();
		assertEquals(Map.of("other-session", reason), extensions.unavailable());
	}

	@Test
	void aWorkerWithoutNativeSessionsInstallsOnlyExtensionsThatNeedNone() {
		var extensions = extensions(List.of(
				counter(),
				new Extension<>("needs-session", Optional.of(LIBRARY), Object.class)
		));

		assertEquals(Set.of("counter"), extensions.capabilities());
		String reason = "requires native session java.lang.Object, but the test worker's players have no native "
				+ "sessions";
		assertEquals(Map.of("needs-session", reason), extensions.unavailable());
	}

	@Test
	void anExtensionThatNeedsNoNativeSessionGetsNoneFromAPlayerThatHasThem() {
		List<String> seen = new ArrayList<>();
		var extensions = new WorkerExtensions<>(LIBRARY, Session.class, RESERVED, List.of(
				new Extension<>("sessionless", Optional.empty(), NoNativeSession.class, (player, operations) -> {
					assertThrows(UnsupportedOperationException.class, player::nativeSession);
					return player.bindConnection(() -> {
						seen.add("sessionless connected");
						return () -> seen.add("sessionless ended");
					})::close;
				}),
				new Extension<>("native", Optional.of(LIBRARY), Session.class, (player, operations) ->
						player.bindNativeSession(session -> {
							assertTrue(player.isCurrentNativeSession(session));
							seen.add("native " + session.name());
							return () -> seen.add("native ended");
						})::close)
		));
		var player = new SessionPlayer();

		try (var ignored = extensions.bind(player, WorkerProtocols.builder(LIBRARY).build())) {
			player.open(new Session("first"));
			assertEquals(List.of("sessionless connected", "native first"), seen);
		}
		assertEquals(List.of("sessionless connected", "native first", "native ended", "sessionless ended"), seen);
		assertFalse(player.bound());
	}

	@Test
	void rejectsTwoExtensionsOfThisWorkerWithTheSameId() {
		assertThrows(IllegalStateException.class, () -> extensions(List.of(counter(), counter())));
		assertThrows(IllegalStateException.class, () -> extensions(List.of(
				new Extension<>("same", Optional.empty(), NoNativeSession.class),
				new Extension<>("same", Optional.of(LIBRARY), NoNativeSession.class)
		)));
	}

	@Test
	void reportsAnExtensionWhoseSessionTypeIsMissingFromTheLoadedRelease() {
		var missing = new Extension<>("missing-session", Optional.of(LIBRARY), NoNativeSession.class) {
			@Override
			public @NotNull Class<NoNativeSession> nativeSessionType() {
				throw new NoClassDefFoundError("org/example/ClientSession");
			}
		};
		var extensions = extensions(List.of(missing, counter()));

		assertEquals(Set.of("counter"), extensions.capabilities());
		assertEquals(Map.of("missing-session", "NoClassDefFoundError: org/example/ClientSession"),
				extensions.unavailable());
	}

	@Test
	void discoversTheExtensionsDeclaredOnTheClassPath() {
		var extensions = WorkerExtensions.discover(LIBRARY, NoNativeSession.class, RESERVED);

		assertTrue(extensions.capabilities().contains(DiscoveredExtension.ID), extensions.capabilities().toString());
	}

	@Test
	void bindsIndependentStateForEachPlayer() {
		var extensions = extensions(List.of(counter()));
		try (var first = bind(extensions, new Player("Alice")); var second = bind(extensions, new Player("Bob"))) {
			assertEquals(1, count(first));
			assertEquals(2, count(first));
			assertEquals(1, count(second));
		}
	}

	@Test
	void bindingsSeeTheirOwnPlayerAndReleaseItsConnectionListenersWhenClosed() {
		List<String> listeners = new ArrayList<>();
		var extensions = extensions(List.of(extension("context", (player, operations) -> {
			assertEquals(new ViewRotation(0, 0), player.viewRotation());
			player.viewRotation(new ViewRotation(56, 78));
			operations.register(ECHO, request -> {
				String result = player.name() + ":" + request;
				player.emit(CHANGED, result);
				return result;
			});
			var subscription = player.bindConnection(() -> {
				listeners.add(player.name() + " attached");
				return () -> listeners.add(player.name() + " detached");
			});
			return subscription::close;
		})));
		var alice = new Player("Alice");
		var bob = new Player("Bob");

		try (var aliceBindings = bind(extensions, alice); var bobBindings = bind(extensions, bob)) {
			alice.connect();
			assertEquals("Alice:hello", execute(aliceBindings, ECHO, "hello"));
			assertEquals("Bob:hello", execute(bobBindings, ECHO, "hello"));
			assertEquals(List.of("Alice:hello"), alice.emitted(CHANGED));
			assertEquals(List.of("Bob:hello"), bob.emitted(CHANGED));
			assertEquals(new ViewRotation(56, 78), alice.viewRotation());
			assertEquals(List.of("Alice attached"), listeners);
		}
		assertEquals(List.of("Alice attached", "Alice detached"), listeners);
	}

	@Test
	void acceptsOperationsOnlyWhileBindingThePlayer() {
		AtomicReference<OperationRegistry> captured = new AtomicReference<>();
		AtomicInteger closed = new AtomicInteger();
		var extensions = extensions(List.of(extension("counter", (player, operations) -> {
			captured.set(operations);
			operations.register(COUNT, ignored -> 1);
			return closed::incrementAndGet;
		})));
		var late = new OperationDescriptor<>("example.late", Void.class, Integer.class);

		var bindings = bind(extensions, new Player("Alice"));
		assertThrows(IllegalStateException.class, () -> captured.get().register(late, ignored -> 2));
		bindings.close();
		bindings.close();
		assertEquals(1, closed.get());
		assertThrows(IllegalStateException.class, () -> captured.get().register(late, ignored -> 2));
	}

	@ParameterizedTest
	@ValueSource(strings = {"create", "destroy", "shutdown", "unqualified", "", " "})
	void rejectsReservedAndUnqualifiedOperationsAndReleasesEarlierBindings(String operation) {
		AtomicInteger closed = new AtomicInteger();
		var extensions = extensions(List.of(
				extension("first", (player, operations) -> closed::incrementAndGet),
				extension("reserved", (player, operations) -> {
					operations.register(new OperationDescriptor<>(operation, Void.class, Integer.class), ignored -> 1);
					return () -> { };
				})
		));

		assertThrows(IllegalArgumentException.class, () -> bind(extensions, new Player("Alice")));
		assertEquals(1, closed.get());
	}

	@Test
	void rejectsDuplicateOperationIdsEvenWhenTheirSchemasDiffer() {
		AtomicInteger closed = new AtomicInteger();
		var extensions = extensions(List.of(
				extension("counter", (player, operations) -> {
					operations.register(COUNT, ignored -> 1);
					return closed::incrementAndGet;
				}),
				extension("duplicate", (player, operations) -> {
					var conflicting = new OperationDescriptor<>(COUNT.id(), String.class, String.class);
					operations.register(conflicting, Function.identity());
					return () -> { };
				})
		));

		var failure = assertThrows(IllegalStateException.class, () -> bind(extensions, new Player("Alice")));
		assertTrue(failure.getMessage().contains(COUNT.id()), failure.getMessage());
		assertEquals(1, closed.get());
	}

	@Test
	void unavailableAdaptersMakeTheExtensionUnavailableWithThePlayersReason() {
		var extensions = extensions(List.of(
				counter(),
				extension("adapted", (player, operations) -> {
					operations.register(ECHO, Function.identity());
					player.adapter(Runnable.class);
					return () -> { };
				})
		));

		try (var bindings = bind(extensions, new Player("Alice"))) {
			assertEquals(1, count(bindings));
			assertThrows(IllegalArgumentException.class, () -> bindings.operation(ECHO.id()));
			assertEquals(Set.of("counter"), extensions.capabilities());
			assertEquals(Map.of("adapted", "no adapter for java.lang.Runnable"), extensions.unavailable());
		}
	}

	@Test
	void linkageFailuresMakeTheExtensionUnavailableWithoutFailingThePlayer() {
		AtomicInteger attempts = new AtomicInteger();
		var extensions = extensions(List.of(
				counter(),
				extension("linked", (player, operations) -> {
					attempts.incrementAndGet();
					throw new NoSuchMethodError("'void example.Packet.<init>(int)'");
				})
		));
		assertEquals(Set.of("counter", "linked"), extensions.capabilities());

		try (var first = bind(extensions, new Player("Alice")); var second = bind(extensions, new Player("Bob"))) {
			assertEquals(1, count(first));
			assertEquals(1, count(second));
			assertEquals(1, attempts.get(), "An unavailable capability is not bound for later players");
			assertEquals(Set.of("counter"), extensions.capabilities());
			assertEquals(Map.of("linked", "NoSuchMethodError: 'void example.Packet.<init>(int)'"),
					extensions.unavailable());
		}
	}

	@Test
	void linkageFailuresDropTheExtensionsOperationsAndReleaseItsConnectionListeners() {
		List<String> listeners = new ArrayList<>();
		var extensions = extensions(List.of(
				extension("partial", (player, operations) -> {
					operations.register(ECHO, Function.identity());
					player.bindConnection(() -> {
						listeners.add("attached");
						return () -> listeners.add("detached");
					});
					throw new NoClassDefFoundError("org/example/MissingPacket");
				}),
				counter()
		));
		var player = new Player("Alice");
		player.connect();

		try (var bindings = bind(extensions, player)) {
			assertEquals(List.of("attached", "detached"), listeners);
			player.rejoin();
			assertEquals(List.of("attached", "detached"), listeners);
			assertEquals(1, count(bindings));
			var rejected = assertThrows(IllegalArgumentException.class, () -> bindings.operation(ECHO.id()));
			assertTrue(rejected.getMessage().contains(ECHO.id()));
			assertEquals(Map.of("partial", "NoClassDefFoundError: org/example/MissingPacket"),
					extensions.unavailable());
			assertEquals(Set.of("counter"), extensions.capabilities());
		}
	}

	@Test
	void serviceLookupFailuresMakeOnlyTheirExtensionUnavailable() {
		AtomicInteger attempts = new AtomicInteger();
		var extensions = extensions(List.of(
				extension("looked-up", (player, operations) -> {
					attempts.incrementAndGet();
					operations.register(ECHO, Function.identity());
					throw new ServiceConfigurationError("org.example.Port: Provider org.example.MissingPort not found");
				}),
				counter()
		));

		try (var first = bind(extensions, new Player("Alice")); var second = bind(extensions, new Player("Bob"))) {
			assertEquals(1, count(first));
			assertEquals(1, count(second));
			assertThrows(IllegalArgumentException.class, () -> first.operation(ECHO.id()));
			assertEquals(1, attempts.get(), "An unavailable capability is not bound for later players");
			assertEquals(Set.of("counter"), extensions.capabilities());
			String reason = "ServiceConfigurationError: org.example.Port: Provider org.example.MissingPort not found";
			assertEquals(Map.of("looked-up", reason), extensions.unavailable());
		}
	}

	@Test
	void errorsDuringBindingReleaseEveryAcquiredBindingAndPreserveTheFirstFailure() {
		List<String> closed = new ArrayList<>();
		AssertionError original = new AssertionError("binding failed");
		LinkageError cleanup = new LinkageError("cleanup failed");
		var extensions = extensions(List.of(
				extension("first", (player, operations) -> () -> closed.add("first")),
				extension("second", (player, operations) -> () -> {
					closed.add("second");
					throw cleanup;
				}),
				extension("broken", (player, operations) -> {
					player.bindConnection(() -> () -> closed.add("broken listener"));
					throw original;
				})
		));
		var player = new Player("Alice");
		player.connect();

		assertSame(original, assertThrows(AssertionError.class, () -> bind(extensions, player)));
		assertEquals(List.of("broken listener", "second", "first"), closed);
		assertArrayEquals(new Throwable[]{cleanup}, original.getSuppressed());
		assertEquals(Set.of("first", "second", "broken"), extensions.capabilities());
	}

	@Test
	void linkageFailuresReleaseTheProtocolListenersTheExtensionAdded() {
		List<String> received = new ArrayList<>();
		var extensions = extensions(List.of(
				extension("partial", (player, operations) -> {
					player.protocol(Greetings.class).listen(greeting -> received.add("partial " + greeting));
					throw new NoClassDefFoundError("org/example/MissingPacket");
				}),
				extension("listening", (player, operations) -> player.protocol(Greetings.class)
						.listen(greeting -> received.add("listening " + greeting))::close)
		));
		var player = new Player("Alice");

		try (var ignored = bind(extensions, player)) {
			player.greetings.greet("welcome");

			assertEquals(List.of("listening welcome"), received);
			assertEquals(Set.of("listening"), extensions.capabilities());
			assertEquals(Map.of("partial", "NoClassDefFoundError: org/example/MissingPacket"),
					extensions.unavailable());
		}
	}

	@Test
	void anExtensionAskingForAProtocolThePlayerDoesNotSpeakIsUnavailable() {
		var extensions = extensions(List.of(
				counter(),
				extension("other-protocol", (player, operations) -> {
					player.protocol(Runnable.class);
					return () -> { };
				})
		));

		try (var ignored = bind(extensions, new Player("Alice"))) {
			assertEquals(Set.of("counter"), extensions.capabilities());
			String reason = "the test worker speaks " + Greetings.class.getName() + ", not java.lang.Runnable";
			assertEquals(Map.of("other-protocol", reason), extensions.unavailable());
		}
	}

	private static WorkerExtensions<NoNativeSession> extensions(List<? extends WorkerExtension<?>> candidates) {
		return new WorkerExtensions<>(LIBRARY, NoNativeSession.class, RESERVED, candidates);
	}

	private static WorkerExtensions<NoNativeSession>.PlayerBindings bind(
			WorkerExtensions<NoNativeSession> extensions,
			Player player
	) {
		return extensions.bind(player, player.protocols);
	}

	private static int count(WorkerExtensions<?>.PlayerBindings bindings) {
		return execute(bindings, COUNT, null);
	}

	@SuppressWarnings("unchecked")
	private static <Q, R> R execute(
			WorkerExtensions<?>.PlayerBindings bindings,
			OperationDescriptor<Q, R> descriptor,
			@Nullable Q request
	) {
		var operation = (WorkerOperation<Q, R>) bindings.operation(descriptor.id());
		assertEquals(descriptor, operation.descriptor());

		return operation.apply(request);
	}

	private static Extension<NoNativeSession> extension(
			String id,
			BiFunction<PlayerBindingContext<NoNativeSession>, OperationRegistry, WorkerBinding> binding
	) {
		return new Extension<>(id, Optional.of(LIBRARY), NoNativeSession.class, binding);
	}

	private static Extension<NoNativeSession> counter() {
		return extension("counter", (player, operations) -> {
			AtomicInteger count = new AtomicInteger();
			operations.register(COUNT, ignored -> count.incrementAndGet());
			return () -> { };
		});
	}

	/**
	 * A protocol a test player speaks: greetings it hands to its listeners.
	 */
	private interface Greetings {
		Subscription listen(Consumer<String> listener);
	}

	private static final class GreetingChannel implements Greetings {
		private final List<Consumer<String>> listeners = new CopyOnWriteArrayList<>();

		@Override
		public Subscription listen(Consumer<String> listener) {
			listeners.add(listener);
			return () -> listeners.remove(listener);
		}

		private Greetings scoped(Consumer<Subscription> track) {
			return listener -> {
				Subscription subscription = listen(listener);
				track.accept(subscription);
				return subscription;
			};
		}

		private void greet(String greeting) {
			listeners.forEach(listener -> listener.accept(greeting));
		}
	}

	/**
	 * A test player that speaks the test's greetings protocol.
	 */
	private static final class Player extends TestWorkerPlayer {
		private final GreetingChannel greetings = new GreetingChannel();
		private final WorkerProtocols protocols = WorkerProtocols.builder(LIBRARY)
				.speak(Greetings.class, greetings, greetings::scoped)
				.build();

		private Player(String name) {
			super(name);
		}

		@Override
		protected @NotNull WorkerProtocols protocols() {
			return protocols;
		}

		@Override
		public <P> @NotNull P adapter(@NotNull Class<P> port) {
			throw new ProtocolUnavailableException("no adapter for " + port.getName());
		}
	}

	/**
	 * A native session of {@link SessionPlayer}, known by identity as a library's sessions are.
	 */
	private record Session(String name) {
	}

	/**
	 * A player of a library with native sessions, which the test opens one by one.
	 */
	private static final class SessionPlayer implements PlayerBindingContext<Session> {
		private final NativeSessionBindings<Session> sessions = new NativeSessionBindings<>();
		private final List<Subscription> registrations = new ArrayList<>();
		private Session current;

		private void open(Session session) {
			current = session;
			sessions.attach(session);
		}

		private boolean bound() {
			return !registrations.isEmpty();
		}

		private Subscription track(Subscription registration) {
			registrations.add(registration);
			return () -> {
				registrations.remove(registration);
				registration.close();
			};
		}

		@Override
		public @NotNull Session nativeSession() {
			return current;
		}

		@Override
		public boolean isCurrentNativeSession(@NotNull Session nativeSession) {
			return current == nativeSession;
		}

		@Override
		public @NotNull Subscription bindNativeSession(@NotNull Function<Session, Subscription> listener) {
			return track(sessions.register(listener));
		}

		@Override
		public @NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener) {
			return track(sessions.registerConnection(listener));
		}

		@Override
		public @NotNull String name() {
			return "Alice";
		}

		@Override
		public @NotNull UUID uniqueId() {
			return new UUID(0, 1);
		}

		@Override
		public @NotNull MinecraftVersion clientVersion() {
			return TestWorkerPlayer.CLIENT_VERSION;
		}

		@Override
		public void connect() {
		}

		@Override
		public void disconnect() {
		}

		@Override
		public void rejoin() {
		}

		@Override
		public @NotNull ViewRotation viewRotation() {
			return new ViewRotation(0, 0);
		}

		@Override
		public void viewRotation(@NotNull ViewRotation rotation) {
		}

		@Override
		public <E> void emit(@NotNull EventDescriptor<E> event, @Nullable E payload) {
		}
	}

	@RequiredArgsConstructor
	private static class Extension<T> implements WorkerExtension<T> {
		private final String id;
		private final Optional<String> libraryId;
		private final Class<T> sessionType;
		private final BiFunction<PlayerBindingContext<T>, OperationRegistry, WorkerBinding> binding;

		private Extension(String id, Optional<String> libraryId, Class<T> sessionType) {
			this(id, libraryId, sessionType, (player, operations) -> () -> { });
		}

		@Override
		public @NotNull String id() {
			return id;
		}

		@Override
		public @NotNull Optional<String> libraryId() {
			return libraryId;
		}

		@Override
		public @NotNull Class<T> nativeSessionType() {
			return sessionType;
		}

		@Override
		public @NotNull WorkerBinding bind(
				@NotNull PlayerBindingContext<T> player,
				@NotNull OperationRegistry operations
		) {
			return binding.apply(player, operations);
		}
	}
}
