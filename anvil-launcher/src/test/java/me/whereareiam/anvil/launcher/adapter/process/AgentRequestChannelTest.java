package me.whereareiam.anvil.launcher.adapter.process;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.api.exception.AgentException;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.client.api.connection.AgentConnection;
import me.whereareiam.anvil.agent.client.api.exception.AgentUnavailableException;
import me.whereareiam.anvil.capability.api.exception.ChannelUnavailableException;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentRequestChannelTest {
	private static final Duration TIMEOUT = Duration.ofSeconds(42);

	@Test
	void dispatchesTheDeclaredOperationAndResponseSchemaThroughTheBorrowedConnection() {
		var connection = new Connection(ignored -> 42);
		var channel = new AgentRequestChannel(connection);
		var operation = new ChannelOperation<>("external.fixture.count", String.class, Integer.class, TIMEOUT);

		assertEquals(42, channel.request(operation, "hello"));
		assertEquals(List.of(new Invocation(operation.id(), "hello", Integer.class)), connection.invocations);
		assertEquals(0, connection.closed);
	}

	@Test
	void givesTheProcessAsLongAsTheOperationDeclares() {
		var connection = new Connection(ignored -> "done");
		var channel = new AgentRequestChannel(connection);

		channel.request(new ChannelOperation<>("external.fixture.generate", String.class, String.class, TIMEOUT), "world");

		assertEquals(List.of(TIMEOUT), connection.timeouts);
	}

	@Test
	void acceptsVoidRequestsWithoutFabricatingAPayload() {
		var connection = new Connection(ignored -> "ready");
		var channel = new AgentRequestChannel(connection);
		var operation = new ChannelOperation<>("external.fixture.state", Void.class, String.class, TIMEOUT);

		assertEquals("ready", channel.request(operation, null));
		assertEquals(List.of(new Invocation(operation.id(), null, String.class)), connection.invocations);
	}

	@Test
	void acceptsCommandsWithoutAResponsePayload() {
		var connection = new Connection(ignored -> null);
		var channel = new AgentRequestChannel(connection);
		var operation = new ChannelOperation<>("external.fixture.set", String.class, Void.class, TIMEOUT);

		assertNull(channel.request(operation, "value"));
		assertEquals(List.of(new Invocation(operation.id(), "value", Void.class)), connection.invocations);
	}

	@Test
	void preservesAnAbsentResultForOperationsWhoseResponseSchemaIsNotVoid() {
		var connection = new Connection(ignored -> null);
		var channel = new AgentRequestChannel(connection);
		var operation = new ChannelOperation<>("external.fixture.identity", String.class, String.class, TIMEOUT);

		assertNull(channel.request(operation, "unknown"));
		assertEquals(List.of(new Invocation(operation.id(), "unknown", String.class)), connection.invocations);
	}

	@Test
	void rejectsMissingRequestsBeforeDispatchUnlessTheSchemaIsVoid() {
		var connection = new Connection(ignored -> "unused");
		var channel = new AgentRequestChannel(connection);
		var operation = new ChannelOperation<>("external.fixture.echo", String.class, String.class, TIMEOUT);

		var failure = assertThrows(IllegalArgumentException.class, () -> channel.request(operation, null));
		assertTrue(failure.getMessage().contains(operation.id()));
		assertTrue(connection.invocations.isEmpty());
	}

	@Test
	@SuppressWarnings({"rawtypes", "unchecked"})
	void rejectsRequestsOutsideTheDeclaredSchemaBeforeDispatch() {
		var connection = new Connection(ignored -> "unused");
		var channel = new AgentRequestChannel(connection);
		ChannelOperation<Object, String> operation = (ChannelOperation) new ChannelOperation<>(
				"external.fixture.echo", String.class, String.class, TIMEOUT
		);

		assertThrows(ClassCastException.class, () -> channel.request(operation, 42));
		assertTrue(connection.invocations.isEmpty());
	}

	@Test
	void propagatesTransportFailuresWithoutReplacingTheirIdentity() {
		var failure = new AgentException("Agent is reconnecting");
		var connection = new Connection(ignored -> { throw failure; });
		var channel = new AgentRequestChannel(connection);
		var operation = new ChannelOperation<>("external.fixture.echo", String.class, String.class, TIMEOUT);

		assertSame(failure, assertThrows(AgentException.class, () -> channel.request(operation, "hello")));
		assertEquals(0, connection.closed);
	}

	@Test
	void reportsAnUnavailableConnectionAsAnUnavailableChannel() {
		var failure = new AgentUnavailableException("Agent connection is closed");
		var connection = new Connection(ignored -> { throw failure; });
		var channel = new AgentRequestChannel(connection);
		var operation = new ChannelOperation<>("external.fixture.echo", String.class, String.class, TIMEOUT);

		var unavailable = assertThrows(ChannelUnavailableException.class, () -> channel.request(operation, "hello"));
		assertSame(failure, unavailable.getCause());
		assertTrue(unavailable.getMessage().contains(operation.id()));
	}

	@RequiredArgsConstructor
	private static final class Connection implements AgentConnection {
		@Override
		public boolean available() {
			return true;
		}

		private final Function<Invocation, Object> response;
		private final List<Invocation> invocations = new ArrayList<>();
		private final List<Duration> timeouts = new ArrayList<>();
		private int closed;

		@Override
		public <Q, R> @Nullable R request(@NotNull AgentOperation<Q, R> operation, @Nullable Q arguments) {
			var invocation = new Invocation(operation.name(), arguments, operation.responseType());
			invocations.add(invocation);
			timeouts.add(operation.timeout());
			return operation.responseType().cast(response.apply(invocation));
		}

		@Override
		public void close() {
			closed++;
		}
	}

	private record Invocation(String operation, @Nullable Object arguments, Class<?> responseType) { }
}
