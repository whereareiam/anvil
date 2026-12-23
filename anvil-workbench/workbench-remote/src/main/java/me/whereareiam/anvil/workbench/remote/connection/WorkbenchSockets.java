package me.whereareiam.anvil.workbench.remote.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.workbench.protocol.PinnedTrustManager;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.connection.model.Accepted;
import me.whereareiam.anvil.workbench.protocol.connection.model.ConnectionAnswer;
import me.whereareiam.anvil.workbench.protocol.connection.model.EngineConnection;
import me.whereareiam.anvil.workbench.protocol.connection.model.Paired;
import me.whereareiam.anvil.workbench.protocol.connection.model.Refused;
import me.whereareiam.anvil.workbench.protocol.connection.model.Uploaded;
import me.whereareiam.anvil.workbench.remote.CleanupFailures;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;

/**
 * Opens the TLS connections to one workbench, each trusting only what its trust manager does, and reads the answer to
 * the header each begins with.
 */
final class WorkbenchSockets {
	private static final int CONNECT_TIMEOUT_MILLIS = 10_000;
	private static final int CLOSE_SECONDS = 5;

	private final @NotNull Pairing pairing;
	private final @NotNull ObjectMapper mapper;
	private final @NotNull SSLContext tls;

	WorkbenchSockets(@NotNull Pairing pairing, @NotNull ObjectMapper mapper, @NotNull PinnedTrustManager trust) throws IOException {
		this.pairing = pairing;
		this.mapper = mapper;
		this.tls = tls(trust);
	}

	/**
	 * Opens a connection the workbench has not been told the purpose of yet.
	 *
	 * @return the connection after its handshake
	 * @throws IOException when the workbench cannot be reached or is not the trusted one
	 */
	@NotNull SSLSocket open() throws IOException {
		Socket plain = new Socket();
		plain.connect(
				new InetSocketAddress(InetAddress.getByName(pairing.host()), pairing.port(WireProtocol.DEFAULT_PORT)),
				CONNECT_TIMEOUT_MILLIS
		);
		plain.setTcpNoDelay(true);
		// Closing waits this long for a write to a workbench that is gone, instead of until the system gives up on it.
		plain.setSoLinger(true, CLOSE_SECONDS);
		SSLSocket socket = (SSLSocket) tls.getSocketFactory().createSocket(plain, pairing.host(), plain.getPort(), true);
		socket.startHandshake();

		return socket;
	}

	/**
	 * Opens a connection of a paired engine.
	 *
	 * @param header what the connection is for
	 * @return the accepted connection, positioned after the workbench's answer
	 * @throws IOException when the workbench cannot be reached or refuses the connection
	 */
	@NotNull SSLSocket connect(@NotNull EngineConnection header) throws IOException {
		SSLSocket socket = open();
		return CleanupFailures.undoing(socket::close, () -> {
			WireLines.write(mapper, socket.getOutputStream(), header);
			switch (answer(mapper, socket, "a connection")) {
				case Accepted ignored -> {
				}
				case Refused refused -> throw new IOException(refused.reason());
				case Paired ignored -> throw new IOException("Workbench '" + pairing.name() + "' answered a connection with a pairing");
				case Uploaded ignored ->
						throw new IOException("Workbench '" + pairing.name() + "' answered a connection with an upload");
			}

			return socket;
		});
	}

	/**
	 * Reads the answer a connection's header received.
	 *
	 * @param mapper mapper of the connection
	 * @param socket the connection
	 * @param purpose what the connection is for, for the failure
	 * @return the workbench's answer
	 * @throws IOException when the workbench closed the connection instead
	 */
	static @NotNull ConnectionAnswer answer(
			@NotNull ObjectMapper mapper,
			@NotNull Socket socket,
			@NotNull String purpose
	) throws IOException {
		ConnectionAnswer answer = WireLines.read(mapper, socket.getInputStream(), ConnectionAnswer.class);
		if (answer == null) throw new IOException("The workbench closed " + purpose);
		return answer;
	}

	private static SSLContext tls(PinnedTrustManager trust) throws IOException {
		try {
			SSLContext context = SSLContext.getInstance("TLS");
			context.init(null, new TrustManager[]{trust}, null);
			return context;
		} catch (GeneralSecurityException failure) {
			throw new IOException("TLS is not available", failure);
		}
	}
}
