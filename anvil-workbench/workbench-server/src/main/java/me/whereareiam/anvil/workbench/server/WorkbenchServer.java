package me.whereareiam.anvil.workbench.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.engine.config.EngineDefaults;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.execution.docker.execution.DockerExecutionProvider;
import me.whereareiam.anvil.environment.execution.docker.execution.config.DockerExecutionSettings;
import me.whereareiam.anvil.workbench.api.Workbench;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.WireMapper;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.connection.model.ConnectionHeader;
import me.whereareiam.anvil.workbench.protocol.connection.model.Control;
import me.whereareiam.anvil.workbench.protocol.connection.model.EngineConnection;
import me.whereareiam.anvil.workbench.protocol.connection.model.Pair;
import me.whereareiam.anvil.workbench.protocol.connection.model.Paired;
import me.whereareiam.anvil.workbench.protocol.connection.model.Refused;
import me.whereareiam.anvil.workbench.protocol.connection.model.Reverse;
import me.whereareiam.anvil.workbench.protocol.connection.model.SessionConnection;
import me.whereareiam.anvil.workbench.protocol.connection.model.Stderr;
import me.whereareiam.anvil.workbench.protocol.connection.model.Stdio;
import me.whereareiam.anvil.workbench.protocol.connection.model.Tunnel;
import me.whereareiam.anvil.workbench.protocol.connection.model.Upload;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import me.whereareiam.anvil.workbench.server.connection.ControlConnection;
import me.whereareiam.anvil.workbench.server.connection.StreamConnections;
import me.whereareiam.anvil.workbench.server.session.EngineSession;
import me.whereareiam.anvil.workbench.server.session.EngineSessions;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ServiceLoader;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

/**
 * A workbench on its own machine, serving the engines paired with it over TLS. Every connection begins with a
 * header line naming its kind and, except while pairing, the engine's token; the server then serves a control
 * connection, relays the standard streams of a process, receives an upload, or carries a tunnel.
 */
public final class WorkbenchServer implements AutoCloseable {
	private static final int CLOSE_SECONDS = 5;

	private final @NotNull ServerIdentity identity;
	private final @NotNull WorkbenchHost host;
	private final @NotNull StreamConnections streams;
	private final @NotNull SSLServerSocket listener;

	/**
	 * Opens the workbench's identity and machine side and starts listening; connections are served once
	 * {@link #serve()} runs.
	 *
	 * @param settings operator's settings
	 * @throws IOException when the identity cannot be opened or the port cannot be bound
	 */
	public WorkbenchServer(@NotNull ServerSettings settings) throws IOException {
		Path data = settings.dataDirectory();
		ObjectMapper mapper = WireMapper.create();
		identity = ServerIdentity.open(data, mapper, settings.name());

		LocalWorkbench workbench = new LocalWorkbench(EngineDefaults.resolve(EngineOptions.builder()
				.cacheDirectory(settings.cacheDirectory())
				.workDirectory(settings.workDirectory())
				.accountsDirectory(data.resolve("accounts"))
				.build()), executions(settings));
		host = WorkbenchHost.builder()
				.mapper(mapper)
				.workbench(workbench)
				.settings(settings)
				.sessions(new EngineSessions())
				.uploads(new UploadStore(settings.storeDirectory()))
				.build();
		streams = new StreamConnections(host);

		listener = CleanupFailures.undoing(workbench::close, () -> (SSLServerSocket) identity.tls().getServerSocketFactory()
				.createServerSocket(settings.port(), 50, InetAddress.getByName(settings.bindAddress())));
	}

	/**
	 * Returns the port the workbench listens on, which differs from the configured one when that was 0.
	 *
	 * @return listening port
	 */
	public int port() {
		return listener.getLocalPort();
	}

	/**
	 * Returns the fingerprint engines pin when pairing.
	 *
	 * @return certificate fingerprint
	 */
	public @NotNull String fingerprint() {
		return identity.fingerprint();
	}

	/**
	 * Creates a one-time pairing code.
	 *
	 * @return the code
	 * @throws IOException when it cannot be written
	 */
	public @NotNull String newPairingCode() throws IOException {
		return identity.newPairingCode();
	}

	/**
	 * Returns whether any engine is paired yet.
	 *
	 * @return true when an engine holds a token
	 * @throws IOException when the identity cannot be read
	 */
	public boolean paired() throws IOException {
		return identity.paired();
	}

	/**
	 * Accepts and serves connections until the workbench closes.
	 */
	public void serve() {
		while (!listener.isClosed()) {
			try {
				SSLSocket socket = (SSLSocket) listener.accept();
				Thread.ofVirtual().name("anvil-connection").start(() -> route(socket));
			} catch (IOException closed) {
				return;
			}
		}
	}

	/**
	 * Serves connections on a background thread.
	 */
	public void start() {
		Thread.ofPlatform().name("anvil-workbench").start(this::serve);
	}

	private void route(SSLSocket socket) {
		try {
			socket.setTcpNoDelay(true);
			socket.setSoTimeout((int) WireProtocol.SILENCE.toMillis());
			// Closing waits this long for a write to an engine that is gone, instead of until the system gives up on it.
			socket.setSoLinger(true, CLOSE_SECONDS);
			ConnectionHeader header = WireLines.read(host.mapper(), socket.getInputStream(), ConnectionHeader.class);
			switch (header) {
				case null -> socket.close();
				case Pair pair -> pair(socket, pair);
				case EngineConnection connection -> serve(socket, connection);
			}
		} catch (IOException | RuntimeException failure) {
			try {
				socket.close();
			} catch (IOException ignored) {
				// The connection is gone either way.
			}
		}
	}

	private void serve(SSLSocket socket, EngineConnection connection) throws IOException {
		String token = connection.token();
		String engine = identity.engine(token);
		if (engine == null) {
			streams.refuse(socket, "This workbench is not paired with the engine; pair it again");
			return;
		}

		switch (connection) {
			case Control ignored -> {
				streams.accept(socket);
				new ControlConnection(socket, token, engine, host).serve();
			}
			case SessionConnection stream -> serve(socket, stream);
		}
	}

	private void serve(SSLSocket socket, SessionConnection connection) throws IOException {
		EngineSession session = host.sessions().find(connection.session(), connection.token());
		if (session == null) {
			streams.refuse(socket, "The engine has no open session " + connection.session() + " on this workbench");
			return;
		}

		switch (connection) {
			case Stdio stdio -> streams.stdio(socket, session, stdio.handle());
			case Stderr stderr -> streams.stderr(socket, session, stderr.handle());
			case Upload upload -> streams.upload(socket, session, upload);
			case Tunnel tunnel -> streams.tunnel(socket, session, tunnel.port());
			case Reverse reverse -> streams.reverse(socket, session, reverse.id());
		}
	}

	private void pair(Socket socket, Pair pair) throws IOException {
		try (socket) {
			String token = identity.pair(pair.code(), pair.engine());
			if (token == null) {
				WireLines.write(host.mapper(), socket.getOutputStream(),
						new Refused("The pairing code is wrong or expired; create a new one with 'pair' on the workbench"));
				return;
			}

			System.out.println("Paired with engine '" + pair.engine() + "'");
			WireLines.write(host.mapper(), socket.getOutputStream(), new Paired(token, host.settings().name()));
		}
	}

	/**
	 * Installs the execution providers the policy allows. When it allows Docker but not processes on the machine
	 * itself, Docker also runs what a scenario would run locally, so every scenario runs isolated.
	 */
	private static Map<String, ExecutionProvider> executions(ServerSettings settings) {
		Map<String, ExecutionProvider> installed = new LinkedHashMap<>();
		ServiceLoader.load(ExecutionProvider.class, WorkbenchServer.class.getClassLoader())
				.forEach(provider -> installed.put(provider.id(), provider));
		// The discovered Docker provider maps no images, and only the operator knows which ones this machine uses.
		installed.put(ServerSettings.DOCKER, new DockerExecutionProvider(
				DockerExecutionSettings.builder().images(settings.images()).build()));

		Map<String, ExecutionProvider> allowed = new LinkedHashMap<>();
		for (String id : settings.executions()) {
			ExecutionProvider provider = installed.get(id);
			if (provider == null) throw new IllegalArgumentException("The policy allows execution '" + id + "', which is not installed");
			allowed.put(id, provider);
		}
		if (!allowed.containsKey(ServerSettings.LOCAL) && allowed.containsKey(ServerSettings.DOCKER))
			allowed.put(ServerSettings.LOCAL, allowed.get(ServerSettings.DOCKER));

		return allowed;
	}

	/**
	 * Stops accepting engines, ends every engine's session with the processes it runs, and closes the machine side.
	 */
	@Override
	public void close() throws IOException {
		try (Workbench workbench = host.workbench(); EngineSessions sessions = host.sessions()) {
			listener.close();
		}
	}
}
