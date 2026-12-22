package me.whereareiam.anvil.agent.velocity;

import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.velocitypowered.api.util.ProxyVersion;
import me.whereareiam.anvil.agent.api.model.AgentInfo;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.api.process.type.Platforms;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnvilVelocityAgentTest {
	private final ProxyServer proxy = proxy(ProxyServer.class, (ignored, method, arguments) -> switch (method.getName()) {
		case "getVersion" -> new ProxyVersion("Velocity", "Velocity Contributors", "3.5.1");
		default -> throw new AssertionError(method);
	});
	private final AnvilVelocityAgent agent = new AnvilVelocityAgent(proxy, LoggerFactory.getLogger("test"));

	@Test
	void describesItselfAsTheVelocityProxy() {
		AgentInfo info = agent.info();

		assertEquals(Platforms.VELOCITY, info.platform());
		assertEquals("3.5.1", info.version());
		assertEquals(AgentRole.PROXY, info.role());
	}

	@Test
	void exposesTheProxyAndItselfAsServices() {
		assertSame(proxy, agent.requireService(ProxyServer.class));
		assertSame(agent, agent.requireService(AnvilVelocityAgent.class));
		assertTrue(agent.findService(String.class).isEmpty());
	}

	@Test
	void reportsAPlayerJoiningTheProxyAndEachServerItIsConnectedTo() {
		agent.initialize(new ProxyInitializeEvent());

		agent.loggedIn(new PostLoginEvent(player("Alice", null)));
		agent.connected(new ServerPostConnectEvent(player("Alice", "lobby"), null));
		agent.connected(new ServerPostConnectEvent(player("Alice", "survival"), null));

		assertEquals(List.of("joined Alice null", "joined Alice lobby", "left Alice lobby", "joined Alice survival"),
				RecordingAgentServers.reported(agent));
	}

	@Test
	void reportsADisconnectingPlayerLeavingItsServerAndThenTheProxy() {
		agent.initialize(new ProxyInitializeEvent());
		agent.loggedIn(new PostLoginEvent(player("Alice", null)));
		agent.connected(new ServerPostConnectEvent(player("Alice", "lobby"), null));

		agent.disconnected(new DisconnectEvent(player("Alice", null), DisconnectEvent.LoginStatus.SUCCESSFUL_LOGIN));
		agent.disconnected(new DisconnectEvent(player("Alice", null), DisconnectEvent.LoginStatus.SUCCESSFUL_LOGIN));

		assertEquals(List.of("joined Alice null", "joined Alice lobby", "left Alice lobby", "left Alice null"),
				RecordingAgentServers.reported(agent));
	}

	@Test
	void reportsNothingForAConnectionThatReachedNoServer() {
		agent.initialize(new ProxyInitializeEvent());

		agent.connected(new ServerPostConnectEvent(player("Alice", null), null));
		agent.disconnected(new DisconnectEvent(player("Bob", null), DisconnectEvent.LoginStatus.CANCELLED_BY_PROXY));

		assertEquals(List.of(), RecordingAgentServers.reported(agent));
	}

	@Test
	void closesItsAgentServerWhenTheProxyShutsDown() {
		agent.initialize(new ProxyInitializeEvent());

		agent.shutdown(new ProxyShutdownEvent());

		assertTrue(RecordingAgentServers.closed(agent));
	}

	private static Player player(String name, @Nullable String server) {
		UUID uniqueId = UUID.nameUUIDFromBytes(name.getBytes());
		Optional<ServerConnection> connection = Optional.ofNullable(server).map(AnvilVelocityAgentTest::connection);
		return proxy(Player.class, (ignored, method, arguments) -> switch (method.getName()) {
			case "getUniqueId" -> uniqueId;
			case "getUsername" -> name;
			case "getCurrentServer" -> connection;
			default -> throw new AssertionError(method);
		});
	}

	private static ServerConnection connection(String server) {
		ServerInfo info = new ServerInfo(server, InetSocketAddress.createUnresolved("localhost", 25566));
		return proxy(ServerConnection.class, (ignored, method, arguments) -> switch (method.getName()) {
			case "getServerInfo" -> info;
			default -> throw new AssertionError(method);
		});
	}

	private static <T> T proxy(Class<T> type, InvocationHandler handler) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
	}
}
