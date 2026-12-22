package me.whereareiam.anvil.agent.server.transport;

import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.api.model.AgentOperations;
import me.whereareiam.anvil.agent.client.transport.connection.JsonLineAgentConnectionProvider;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class AgentExtensionLoaderTest {
	private static final AgentOperation<String, String> ECHO = AgentOperation.<String, String>builder()
			.name("external.sample.echo").requestType(String.class).responseType(String.class).build();

	@TempDir
	Path temporary;

	@Test
	void loadsAnExternalJarAndCallsItsTypedOperationThroughTheAuthenticatedClient() throws Exception {
		String provider = "me.whereareiam.anvil.agent.server.transport.EchoOperationProvider";
		String classResource = provider.replace('.', '/') + ".class";
		try (var jar = new JarOutputStream(Files.newOutputStream(temporary.resolve("extension.jar")))) {
			jar.putNextEntry(new JarEntry(classResource));
			try (var input = getClass().getClassLoader().getResourceAsStream(classResource)) {
				assertNotNull(input);
				input.transferTo(jar);
			}
			jar.closeEntry();
			jar.putNextEntry(new JarEntry("META-INF/services/" + AgentOperationProvider.class.getName()));
			jar.write(provider.getBytes(StandardCharsets.UTF_8));
			jar.closeEntry();
		}
		ClassLoader apiLoader = new ClassLoader(getClass().getClassLoader()) {
			@Override
			protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (name.equals(provider)) throw new ClassNotFoundException(name);
				return super.loadClass(name, resolve);
			}
		};
		try (var extensions = new AgentExtensionLoader(temporary, apiLoader)) {
			var providers = extensions.providers();
			assertEquals(1, providers.size());
			assertNotSame(getClass().getClassLoader(), providers.getFirst().getClass().getClassLoader());
			int port;
			try (var reservation = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
				port = reservation.getLocalPort();
			}
			try (var server = new PlatformAgentServer(port, "secret",
					new PlatformAgentRequestDispatcher(new TestPlatformAgent(), providers), ignored -> { });
				 var client = new JsonLineAgentConnectionProvider().connect(port, "secret", Duration.ofSeconds(2))) {
				assertEquals("echo:hello", client.request(ECHO, "hello"));
				assertEquals("test", client.request(AgentOperations.PING, null).platform());
			}
		}
	}
}
