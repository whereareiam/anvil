package me.whereareiam.anvil.workbench.server.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.engine.config.EngineDefaults;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.WireMapper;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.message.model.Request;
import me.whereareiam.anvil.workbench.protocol.message.model.Response;
import me.whereareiam.anvil.workbench.protocol.message.model.ServerMessage;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Greeting;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Hello;
import me.whereareiam.anvil.workbench.server.UploadStore;
import me.whereareiam.anvil.workbench.server.WorkbenchHost;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import me.whereareiam.anvil.workbench.server.session.EngineSessions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
class ControlConnectionIntegrationTest {
	private static final int SILENCE_MILLIS = 1_000;

	@TempDir
	Path temporary;

	/**
	 * An engine whose machine fell asleep or left the network closes nothing, so only its silence tells.
	 */
	@Test
	void endsTheSessionOfAnEngineThatFellSilent() throws Exception {
		ObjectMapper mapper = WireMapper.create();
		try (LocalWorkbench workbench = workbench();
		     EngineSessions sessions = new EngineSessions();
		     ServerSocket listener = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
		     Socket engine = new Socket(listener.getInetAddress(), listener.getLocalPort());
		     Socket accepted = listener.accept()) {
			accepted.setSoTimeout(SILENCE_MILLIS);
			WorkbenchHost host = WorkbenchHost.builder().mapper(mapper).workbench(workbench)
					.settings(ServerSettings.read(temporary)).sessions(sessions).uploads(new UploadStore(temporary.resolve("store")))
					.build();
			ControlConnection connection = new ControlConnection(accepted, "token", "engine", host);
			Thread serving = Thread.ofVirtual().start(connection::serve);

			WireLines.write(mapper, engine.getOutputStream(),
					new Request(1, new Hello(WireProtocol.VERSION, DownloadPolicy.builder().build())));
			Response answer = (Response) WireLines.read(mapper, engine.getInputStream(), ServerMessage.class);
			String session = mapper.treeToValue(answer.result(), Greeting.class).session();
			assertNotNull(sessions.find(session, "token"));

			assertTrue(serving.join(Duration.ofSeconds(20)), "The workbench still serves an engine that is gone");
			assertNull(sessions.find(session, "token"));
		}
	}

	private LocalWorkbench workbench() {
		return new LocalWorkbench(EngineDefaults.resolve(EngineOptions.builder()
				.cacheDirectory(temporary.resolve("cache"))
				.workDirectory(temporary.resolve("work"))
				.accountsDirectory(temporary.resolve("accounts"))
				.build()), Map.of());
	}
}
