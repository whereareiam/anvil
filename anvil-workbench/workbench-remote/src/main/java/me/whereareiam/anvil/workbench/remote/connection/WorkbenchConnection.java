package me.whereareiam.anvil.workbench.remote.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.protocol.PinnedTrustManager;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.WireMapper;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.connection.model.Accepted;
import me.whereareiam.anvil.workbench.protocol.connection.model.ConnectionAnswer;
import me.whereareiam.anvil.workbench.protocol.connection.model.Control;
import me.whereareiam.anvil.workbench.protocol.connection.model.Pair;
import me.whereareiam.anvil.workbench.protocol.connection.model.Paired;
import me.whereareiam.anvil.workbench.protocol.connection.model.Refused;
import me.whereareiam.anvil.workbench.protocol.connection.model.SessionConnection;
import me.whereareiam.anvil.workbench.protocol.connection.model.Uploaded;
import me.whereareiam.anvil.workbench.protocol.message.model.ReverseConnection;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Greeting;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Hello;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import javax.net.ssl.SSLSocket;

/**
 * An engine's connection to one paired workbench: a control connection for requests, and further TLS connections
 * opened per stream, such as a process's standard streams or a tunnel to a port. Every connection trusts only the
 * certificate pinned when pairing and presents the engine's token.
 */
public final class WorkbenchConnection implements AutoCloseable {
	/**
	 * The pairing the connection uses.
	 *
	 * @return pairing
	 */
	@Getter
	private final @NotNull Pairing pairing;
	/**
	 * The mapper the connection speaks with.
	 *
	 * @return JSON mapper
	 */
	@Getter
	private final @NotNull ObjectMapper mapper = WireMapper.create();
	private final @NotNull WorkbenchSockets sockets;
	private final @NotNull ControlConnection control;
	private volatile @Nullable String session;

	private WorkbenchConnection(
			@NotNull Pairing pairing,
			@NotNull Consumer<ReverseConnection> reverseConnections,
			@NotNull Duration silence
	) throws IOException {
		this.pairing = pairing;
		this.sockets = new WorkbenchSockets(pairing, mapper, new PinnedTrustManager(pairing.fingerprint()));

		SSLSocket accepted = sockets.connect(new Control(pairing.token()));
		accepted.setSoTimeout((int) silence.toMillis());
		this.control = new ControlConnection(pairing.name(), mapper, accepted, reverseConnections);
	}

	/**
	 * Connects to a paired workbench.
	 *
	 * @param pairing the engine's pairing with it
	 * @param reverseConnections receives the connections workbench processes make to exposed ports
	 * @return the open connection
	 * @throws WorkbenchException when the workbench cannot be reached or refuses the engine
	 */
	public static @NotNull WorkbenchConnection open(@NotNull Pairing pairing, @NotNull Consumer<ReverseConnection> reverseConnections) {
		return open(pairing, reverseConnections, WireProtocol.SILENCE);
	}

	/**
	 * Connects to a paired workbench that may stay silent for a given time before it counts as lost.
	 */
	static @NotNull WorkbenchConnection open(
			@NotNull Pairing pairing,
			@NotNull Consumer<ReverseConnection> reverseConnections,
			@NotNull Duration silence
	) {
		try {
			return new WorkbenchConnection(pairing, reverseConnections, silence);
		} catch (IOException failure) {
			throw new WorkbenchException("Could not reach workbench '" + pairing.name() + "' at " + pairing.address()
					+ ": " + failure.getMessage(), failure);
		}
	}

	/**
	 * Pairs the engine with a workbench through a one-time code the workbench printed, trusting the certificate the
	 * workbench presents now.
	 *
	 * @param name name the engine will know the workbench by
	 * @param address host and port of the workbench
	 * @param code pairing code
	 * @param engine name the workbench will know the engine by
	 * @return the new pairing
	 * @throws IOException when the workbench cannot be reached or refuses the code
	 */
	public static @NotNull Pairing pair(
			@NotNull String name,
			@NotNull String address,
			@NotNull String code,
			@NotNull String engine
	) throws IOException {
		PinnedTrustManager trust = new PinnedTrustManager(null);
		Pairing unpaired = Pairing.builder().name(name).address(address).fingerprint("").token("").build();
		ObjectMapper mapper = WireMapper.create();
		try (SSLSocket socket = new WorkbenchSockets(unpaired, mapper, trust).open()) {
			WireLines.write(mapper, socket.getOutputStream(), new Pair(code, engine));
			return switch (WorkbenchSockets.answer(mapper, socket, "the pairing")) {
				case Paired paired -> unpaired.toBuilder().fingerprint(trust.seen()).token(paired.token()).build();
				case Refused refused -> throw new IOException(refused.reason());
				case Accepted ignored -> throw new IOException("The workbench accepted a pairing without pairing");
				case Uploaded ignored -> throw new IOException("The workbench answered a pairing with an upload");
			};
		}
	}

	/**
	 * Greets the workbench, which opens the engine's session, and tells it from then on that the engine is still there.
	 *
	 * @param downloads what the workbench may download for the engine while the session is open
	 * @return the workbench's greeting
	 * @throws WorkbenchException when it speaks another protocol or its operator forbids downloads the policy asks for
	 */
	public @NotNull Greeting greet(@NotNull DownloadPolicy downloads) {
		Greeting greeting = call(new Hello(WireProtocol.VERSION, downloads));
		session = greeting.session();
		control.keepAlive();

		return greeting;
	}

	/**
	 * Sends a request and waits for its answer; a failure on the workbench is thrown as the engine would see it
	 * locally, an I/O failure wrapped in {@link UncheckedIOException}.
	 *
	 * @param request the request
	 * @param <R> type of its answer
	 * @return its answer
	 */
	public <R extends WorkbenchAnswer> @NotNull R call(@NotNull WorkbenchRequest<R> request) {
		try {
			return request(request);
		} catch (IOException failure) {
			throw new UncheckedIOException(failure);
		}
	}

	/**
	 * Sends a request whose failures include {@link IOException}, such as a file operation, and waits for its answer.
	 *
	 * @param request the request
	 * @param <R> type of its answer
	 * @return its answer
	 * @throws IOException when the request failed with one, or the connection failed
	 */
	public <R extends WorkbenchAnswer> @NotNull R request(@NotNull WorkbenchRequest<R> request) throws IOException {
		return control.request(request);
	}

	/**
	 * Opens a further connection of the engine's session, such as the standard streams of a process.
	 *
	 * @param header creates the connection's header from the engine's token and its session
	 * @return the accepted connection, positioned after the workbench's answer
	 * @throws IOException when the workbench cannot be reached or refuses the connection
	 * @throws IllegalStateException when the engine has not greeted the workbench
	 */
	public @NotNull SSLSocket stream(@NotNull BiFunction<String, String, SessionConnection> header) throws IOException {
		String opened = session;
		if (opened == null) throw new IllegalStateException("The engine has no session on workbench '" + pairing.name() + "' yet");

		return sockets.connect(header.apply(pairing.token(), opened));
	}

	/**
	 * Reads the workbench's answer to what the engine sent on one of its further connections.
	 *
	 * @param socket the connection
	 * @param purpose what the connection is for, for the failure
	 * @return the workbench's answer
	 * @throws IOException when the workbench closed the connection instead
	 */
	public @NotNull ConnectionAnswer answer(@NotNull SSLSocket socket, @NotNull String purpose) throws IOException {
		return WorkbenchSockets.answer(mapper, socket, purpose);
	}

	@Override
	public void close() throws IOException {
		control.close();
	}
}
