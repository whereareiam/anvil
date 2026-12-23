package me.whereareiam.anvil.agent.server.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import me.whereareiam.anvil.agent.api.exception.AgentException;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.api.model.AgentProfile;
import me.whereareiam.anvil.agent.client.transport.connection.JsonLineAgentConnectionProvider;
import me.whereareiam.anvil.agent.server.api.PlatformAgent;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationProvider;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationRegistry;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformAgentRequestDispatcherTest {
	private final ObjectMapper json = new ObjectMapper();

	@Test
	void writesResultsUnderTheNamesOfTheirFields() throws Exception {
		PlatformAgentRequestDispatcher dispatcher = new PlatformAgentRequestDispatcher(new TestPlatformAgent());
		dispatcher.playerEvents().joined(AgentProfile.builder().username("Alice").uniqueId(new UUID(0, 1)).build(), "lobby");
		// The generation and the time of each event differ from run to run.
		JsonNode events = dispatcher.handle("player-events", json.readTree("{\"after\":0}"));
		((ObjectNode) events).put("generation", "generation");
		((ObjectNode) events.path("events").get(0)).put("at", 0);

		assertEquals("{\"platform\":\"test\",\"version\":\"1\",\"role\":\"proxy\"}",
				dispatcher.handle("ping", json.createObjectNode()).toString());
		assertEquals("{\"accepted\":true}",
				dispatcher.handle("command", json.readTree("{\"command\":\"accepted\"}")).toString());
		assertEquals("{\"generation\":\"generation\",\"proxy\":true,\"truncated\":false,\"events\":[{\"position\":1,"
				+ "\"at\":0,\"type\":\"JOINED\",\"profile\":{\"username\":\"Alice\",\"uniqueId\":\"00000000-0000-0000-0000-000000000001\"},"
				+ "\"server\":\"lobby\"}]}",
				events.toString());
	}

	@Nested
	class ExternalOperations {
		private static final AgentOperation<String, String> ECHO = AgentOperation.<String, String>builder()
				.name("external.sample.echo").requestType(String.class).responseType(String.class).build();
		private static final AgentOperation<Void, String> NO_INPUT = AgentOperation.<Void, String>builder()
				.name("external.sample.no-input").requestType(Void.class).responseType(String.class).build();
		private static final AgentOperation<Void, Void> NO_RESULT = AgentOperation.<Void, Void>builder()
				.name("external.sample.no-result").requestType(Void.class).responseType(Void.class).build();

		@Test
		void acceptsNullForVoidRequestsAndRejectsNullForRequiredSchemasBeforeCallingTheHandler() throws Exception {
			AtomicInteger requiredCalls = new AtomicInteger();
			var mapper = new ObjectMapper();
			var number = AgentOperation.<Integer, Integer>builder().name("external.sample.number")
					.requestType(int.class).responseType(Integer.class).build();
			var dispatcher = new PlatformAgentRequestDispatcher(new TestPlatformAgent(), List.of(provider(registry -> {
				registry.register(NO_INPUT, (platform, request) -> {
					assertNull(request);
					return "without-input";
				});
				registry.register(ECHO, (platform, request) -> {
					requiredCalls.incrementAndGet();
					return request;
				});
				registry.register(number, (platform, request) -> {
					requiredCalls.incrementAndGet();
					return request;
				});
			})));

			assertEquals("without-input", dispatcher.handle(NO_INPUT.name(), mapper.nullNode()).asText());
			var failure = assertThrows(IllegalArgumentException.class,
					() -> dispatcher.handle(ECHO.name(), mapper.nullNode()));
			assertTrue(failure.getMessage().contains("Missing request"));
			assertThrows(IllegalArgumentException.class, () -> dispatcher.handle(number.name(), mapper.nullNode()));
			assertEquals(0, requiredCalls.get());
			assertEquals("present", dispatcher.handle(ECHO.name(), mapper.valueToTree("present")).asText());
			assertEquals(1, requiredCalls.get());
		}

		@Test
		void roundTripsVoidRequestsAndResponsesAndKeepsTheConnectionAfterRejectingANullRequest() throws Exception {
			AtomicInteger noResultCalls = new AtomicInteger();
			var dispatcher = new PlatformAgentRequestDispatcher(new TestPlatformAgent(), List.of(provider(registry -> {
				registry.register(NO_INPUT, (platform, request) -> {
					assertNull(request);
					return "without-input";
				});
				registry.register(NO_RESULT, (platform, request) -> {
					assertNull(request);
					noResultCalls.incrementAndGet();
					return null;
				});
				registry.register(ECHO, (platform, request) -> request);
			})));
			int port;
			try (var reservation = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
				port = reservation.getLocalPort();
			}
			try (var server = new PlatformAgentServer(port, "void-secret", dispatcher, ignored -> { });
			     var client = new JsonLineAgentConnectionProvider().connect(port, "void-secret", Duration.ofSeconds(2))) {
				assertEquals("without-input", client.request(NO_INPUT, null));
				assertNull(client.request(NO_RESULT, null));
				assertEquals(1, noResultCalls.get());
				var failure = assertThrows(AgentException.class, () -> client.request(ECHO, null));
				assertTrue(failure.getMessage().contains("Missing request"));
				assertEquals("after-rejection", client.request(ECHO, "after-rejection"));
			}
		}

		@Test
		void rejectsDuplicateAndForeignOperationsAndLateRegistration() {
			TestPlatformAgent platform = new TestPlatformAgent();
			assertThrows(IllegalArgumentException.class, () -> new PlatformAgentRequestDispatcher(platform,
					List.of(provider(registry -> {
						registry.register(ECHO, (agent, request) -> request);
						registry.register(ECHO, (agent, request) -> request);
					}))));
			var foreign = AgentOperation.<String, String>builder().name("other.provider.echo")
					.requestType(String.class).responseType(String.class).build();
			assertThrows(IllegalArgumentException.class, () -> new PlatformAgentRequestDispatcher(platform,
					List.of(provider(registry -> registry.register(foreign, (agent, request) -> request)))));
			AtomicReference<AgentOperationRegistry> retained = new AtomicReference<>();
			new PlatformAgentRequestDispatcher(platform, List.of(provider(retained::set)));
			assertThrows(IllegalStateException.class, () -> retained.get().register(ECHO, (agent, request) -> request));
			assertThrows(IllegalArgumentException.class, () -> new PlatformAgentRequestDispatcher(platform,
					List.of(provider(registry -> { }), provider(registry -> { }))));
		}

		@Test
		void namesTheOperationAndItsLimitWhenThePlatformDoesNotFinishInTime() {
			var generate = AgentOperation.<Void, String>builder().name("external.sample.generate")
					.requestType(Void.class).responseType(String.class).timeout(Duration.ofSeconds(42)).build();
			var dispatcher = new PlatformAgentRequestDispatcher(new TestPlatformAgent(), List.of(provider(registry ->
					registry.register(generate, (platform, request) -> {
						throw new TimeoutException();
					}))));

			var failure = assertThrows(AgentException.class, () -> dispatcher.handle(generate.name(), json.nullNode()));

			assertEquals("The platform did not finish 'external.sample.generate' within PT42S", failure.getMessage());
		}

		@Test
		void installsEachProviderWithThePlatformItRunsIn() {
			TestPlatformAgent platform = new TestPlatformAgent();
			AtomicReference<PlatformAgent> installedWith = new AtomicReference<>();
			AgentOperationProvider provider = new AgentOperationProvider() {
				@Override
				public @NotNull String id() {
					return "external.sample";
				}

				@Override
				public void install(@NotNull PlatformAgent agent, @NotNull AgentOperationRegistry registry) {
					installedWith.set(agent);
				}
			};

			new PlatformAgentRequestDispatcher(platform, List.of(provider));

			assertSame(platform, installedWith.get());
		}

		private AgentOperationProvider provider(Consumer<AgentOperationRegistry> install) {
			return new AgentOperationProvider() {
				@Override
				public @NotNull String id() {
					return "external.sample";
				}

				@Override
				public void install(@NotNull PlatformAgent platform, @NotNull AgentOperationRegistry registry) {
					install.accept(registry);
				}
			};
		}
	}
}
