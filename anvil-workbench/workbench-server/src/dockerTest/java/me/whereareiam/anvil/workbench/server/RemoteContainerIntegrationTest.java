package me.whereareiam.anvil.workbench.server;

import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.ImageLaunch;
import me.whereareiam.anvil.environment.execution.api.model.JavaMainLaunch;
import me.whereareiam.anvil.environment.execution.api.process.ProcessExecution;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ContainerImage;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.remote.RemoteWorkbench;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Runs a container through a workbench whose operator allows only Docker, as a scenario's database would run, and
 * reaches it at its address mirrored on the engine's loopback.
 */
class RemoteContainerIntegrationTest {
	@TempDir
	Path temporary;

	@Test
	void runsAContainerOnTheWorkbenchsDockerAndMirrorsItsPort() throws Exception {
		ServerSettings settings = ServerSettings.read(temporary.resolve("workbench")).toBuilder()
				.name("bench").bindAddress("127.0.0.1").port(0)
				.image("temurin:21", System.getProperty("anvil.docker.testImage")).build();
		try (WorkbenchServer server = new WorkbenchServer(settings)) {
			server.start();
			Pairing pairing = WorkbenchConnection.pair("bench", "127.0.0.1:" + server.port(), server.newPairingCode(), "docker-test");
			// The engine shares this machine with the workbench, so the mirror takes the IPv6 loopback.
			InetAddress mirror = InetAddress.getByName("::1");

			try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, DownloadPolicy.builder().build(), mirror);
			     ExecutionSession session = workbench.executions().get("docker").open(ExecutionContext.builder().build())) {
				assertSame(workbench.executions().get("docker").getClass(), workbench.executions().get("local").getClass(),
						"A Docker-only workbench runs locally declared processes in containers too");
				assertEquals(Set.of(), workbench.facts().loopbackExecutions(), "Containers share no loopback with their players");
				Path workspace = workbench.workDirectory().resolve("run/redis");
				Files.createDirectories(workspace);
				ProcessTarget target = session.prepare(ProcessRequest.builder()
						.name("redis")
						.workspace(workspace)
						.image(ContainerImage.builder().image(System.getProperty("anvil.docker.containerTestImage")).port(6379).build())
						.build());
				ProcessExecution redis = target.start(ImageLaunch.builder().build());
				try {
					BufferedReader output = new BufferedReader(new InputStreamReader(redis.output(), StandardCharsets.UTF_8));
					String line;
					while ((line = output.readLine()) != null && !line.contains("Ready to accept connections")) {
						// Redis prints its banner first.
					}

					int port = target.address().getPort();
					try (Socket client = new Socket(mirror, port)) {
						OutputStream input = client.getOutputStream();
						input.write("PING\r\n".getBytes(StandardCharsets.US_ASCII));
						input.flush();
						assertEquals(
								"+PONG",
								new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.US_ASCII)).readLine()
						);
					}

					List<ProcessHandle> before = ProcessHandle.current().children().toList();
					Path classes = Path.of(PeerWorker.class.getProtectionDomain().getCodeSource().getLocation().toURI());
					Process worker = session.launch(JavaMainLaunch.builder()
							.classpathEntry(workbench.store(classes))
							.mainClass(PeerWorker.class.getName())
							.argument(target.peerAddress().getHostString())
							.argument(Integer.toString(target.peerAddress().getPort()))
							.javaVersion(21)
							.build());
					worker.getOutputStream().write("PING\n".getBytes(StandardCharsets.US_ASCII));
					worker.getOutputStream().flush();
					assertEquals("+PONG", worker.inputReader().readLine(), () -> worker.errorReader().lines().toList().toString());
					assertEquals(before, ProcessHandle.current().children().toList(), "The worker is no program of the machine");
					assertEquals(0, worker.waitFor());
				} finally {
					redis.terminate(true);
					redis.await(Duration.ofSeconds(30));
					target.close();
				}
			}
		}
	}

	/**
	 * Hands the line it reads to a peer on its network and prints the peer's answer.
	 */
	public static class PeerWorker {
		public static void main(String[] args) throws Exception {
			String line = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.US_ASCII)).readLine();
			try (Socket peer = new Socket(args[0], Integer.parseInt(args[1]))) {
				peer.getOutputStream().write((line + "\r\n").getBytes(StandardCharsets.US_ASCII));
				System.out.println(new BufferedReader(new InputStreamReader(peer.getInputStream(), StandardCharsets.US_ASCII)).readLine());
			}
		}
	}
}
