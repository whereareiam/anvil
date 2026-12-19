package me.whereareiam.anvil.agent.server.transport;

import me.whereareiam.anvil.agent.api.exception.AgentException;
import me.whereareiam.anvil.agent.api.model.AgentOperations;
import me.whereareiam.anvil.agent.api.model.AgentPlayerEvent;
import me.whereareiam.anvil.agent.api.model.AgentProfile;
import me.whereareiam.anvil.agent.api.model.transport.AgentPingResponse;
import me.whereareiam.anvil.agent.api.model.transport.command.AgentCommandRequest;
import me.whereareiam.anvil.agent.api.model.transport.event.AgentPlayerEventsRequest;
import me.whereareiam.anvil.agent.api.model.transport.event.AgentPlayerEventsResponse;
import me.whereareiam.anvil.agent.api.type.AgentPlayerEventType;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.agent.client.api.AgentClient;
import me.whereareiam.anvil.agent.client.api.exception.AgentUnavailableException;
import me.whereareiam.anvil.agent.client.transport.connection.JsonLineAgentConnectionProvider;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformAgentServerTest {
	@Test
	void roundTripsRequestsUntilTheClientCloses() throws Exception {
		int port = freePort();
		try (PlatformAgentServer server = new PlatformAgentServer(port, "token", new TestPlatformAgent(), ignored -> {});
		     AgentClient client = new JsonLineAgentConnectionProvider().connect(port, "token", Duration.ofSeconds(2))) {
			assertTrue(client.available());
			AgentPingResponse ping = client.request(AgentOperations.PING, null);
			assertEquals("test", ping.platform());
			assertEquals(AgentRole.PROXY, ping.role());
			assertTrue(client.request(AgentOperations.COMMAND, AgentCommandRequest.builder().command("accepted").build()).accepted());
			assertFalse(client.request(AgentOperations.COMMAND, AgentCommandRequest.builder().command("rejected").build()).accepted());

			AgentProfile alice = AgentProfile.builder().username("Alice").uniqueId(UUID.randomUUID()).build();
			server.playerEvents().joined(alice, "lobby");
			server.playerEvents().left(alice, "lobby");
			AgentPlayerEventsResponse events = client.request(AgentOperations.PLAYER_EVENTS,
					AgentPlayerEventsRequest.builder().after(0).build());
			assertEquals(List.of(AgentPlayerEventType.JOINED, AgentPlayerEventType.LEFT),
					events.events().stream().map(AgentPlayerEvent::type).toList());
			assertEquals(alice, events.events().getFirst().profile());
			assertEquals("lobby", events.events().getFirst().server());
			AgentPlayerEventsResponse later = client.request(AgentOperations.PLAYER_EVENTS,
					AgentPlayerEventsRequest.builder().after(1).build());
			assertEquals(events.generation(), later.generation());
			assertEquals(1, later.events().size());
			client.close();
			assertFalse(client.available());
			assertThrows(AgentUnavailableException.class, () -> client.request(AgentOperations.PING, null));
		}
	}

	@Test
	void closesAcceptedSocketsWhenThePlatformStops() throws Exception {
		int port = freePort();
		try (PlatformAgentServer server = new PlatformAgentServer(port, "token", new TestPlatformAgent(), ignored -> {});
		     Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
			socket.setSoTimeout(2000);
			socket.getOutputStream().write(
					"{\"id\":1,\"token\":\"token\",\"operation\":\"ping\",\"arguments\":{}}\n"
							.getBytes(StandardCharsets.UTF_8));
			BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
			assertNotNull(reader.readLine());
			server.close();
			assertNull(reader.readLine());
		}
	}

	@Test
	void authenticatesJsonLinesRequestsOnLoopback() throws Exception {
		int port = freePort();
		JsonLineAgentConnectionProvider provider = new JsonLineAgentConnectionProvider();
		try (PlatformAgentServer running = new PlatformAgentServer(port, "correct", new TestPlatformAgent(), ignored -> {});
		     AgentClient client = provider.connect(port, "correct", Duration.ofSeconds(2))) {
			assertEquals("test", client.request(AgentOperations.PING, null).platform());
		}

		int deniedPort = freePort();
		try (PlatformAgentServer server = new PlatformAgentServer(deniedPort, "correct", new TestPlatformAgent(), ignored -> {})) {
			assertThrows(AgentException.class,
					() -> provider.connect(deniedPort, "wrong", Duration.ofMillis(250)));
		}
	}

	private int freePort() throws Exception {
		try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			return socket.getLocalPort();
		}
	}
}
