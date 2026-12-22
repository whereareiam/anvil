package me.whereareiam.anvil.player.api.worker;

import me.whereareiam.anvil.api.player.model.PlayerClient;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.player.ViewRotation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PlayerBindingContextTest {
	@Test
	void aContextWithoutNativeSessionsRefusesThemAndStillFollowsConnections() {
		SessionlessContext player = new SessionlessContext();
		List<String> events = new ArrayList<>();

		player.bindConnection(() -> {
			events.add("opened");
			return () -> events.add("ended");
		});
		player.connect();

		SessionPort<Thread> port = () -> Thread.class;
		var refused = assertThrows(ProtocolUnavailableException.class, () -> player.sessions(port));
		assertEquals("This player binding context has no native sessions for java.lang.Thread", refused.getMessage());
		assertEquals(List.of("opened"), events);
	}

	@Test
	void aContextOutsideALibraryWorkerSpeaksNoProtocolAndProvidesNoAdapter() {
		SessionlessContext player = new SessionlessContext();

		assertThrows(ProtocolUnavailableException.class, () -> player.protocol(Runnable.class));
		assertThrows(ProtocolUnavailableException.class, () -> player.adapter(Runnable.class));
	}

	/**
	 * A context without native sessions, which keeps every default and runs its one connection listener on connect.
	 */
	private static final class SessionlessContext implements PlayerBindingContext {
		private Supplier<Subscription> listener = () -> () -> { };

		@Override
		public @NotNull Subscription bindConnection(@NotNull Supplier<Subscription> listener) {
			this.listener = listener;
			return () -> { };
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
			return MinecraftVersion.parse("1.21.11");
		}

		@Override
		public @NotNull PlayerClient client() {
			return PlayerClient.vanilla();
		}

		@Override
		public void connect() {
			listener.get();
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
}
