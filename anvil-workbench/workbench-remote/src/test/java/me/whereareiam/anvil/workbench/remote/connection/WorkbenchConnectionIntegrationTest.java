package me.whereareiam.anvil.workbench.remote.connection;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.protocol.CertificateFingerprint;
import me.whereareiam.anvil.workbench.protocol.WireLines;
import me.whereareiam.anvil.workbench.protocol.WireMapper;
import me.whereareiam.anvil.workbench.protocol.connection.model.Accepted;
import me.whereareiam.anvil.workbench.protocol.connection.model.ConnectionHeader;
import me.whereareiam.anvil.workbench.protocol.message.model.Request;
import me.whereareiam.anvil.workbench.protocol.model.Done;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;
import me.whereareiam.anvil.workbench.protocol.workbench.model.ReadFacts;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Connections to a workbench that never answers: it ends each when the first request arrives on it, or falls silent.
 */
@Tag("integration")
class WorkbenchConnectionIntegrationTest {
	private static final int CONNECTIONS = 100;
	private static final int CONNECTIONS_AT_ONCE = 4;
	private static final int REQUESTERS = 16;
	private static final String PASSWORD = "certificate";
	private static final ObjectMapper MAPPER = WireMapper.create();

	@TempDir
	Path temporary;

	private final ExecutorService engines = Executors.newFixedThreadPool(CONNECTIONS_AT_ONCE);
	private final ExecutorService threads = Executors.newCachedThreadPool();
	private final AtomicBoolean silent = new AtomicBoolean();
	private SSLServerSocket workbench;
	private Pairing pairing;

	@BeforeEach
	void startWorkbench() throws Exception {
		KeyStore identity = createIdentity();
		KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
		keys.init(identity, PASSWORD.toCharArray());
		SSLContext tls = SSLContext.getInstance("TLS");
		tls.init(keys.getKeyManagers(), null, null);

		workbench = (SSLServerSocket) tls.getServerSocketFactory()
				.createServerSocket(0, CONNECTIONS_AT_ONCE, InetAddress.getLoopbackAddress());
		threads.submit(() -> {
			while (true) {
				SSLSocket engine = (SSLSocket) workbench.accept();
				threads.submit(() -> endOnRequest(engine));
			}
		});
		pairing = Pairing.builder().name("bench").address("127.0.0.1:" + workbench.getLocalPort()).token("token")
				.fingerprint(CertificateFingerprint.of((X509Certificate) identity.getCertificate("workbench"))).build();
	}

	@AfterEach
	void stopWorkbench() throws IOException {
		engines.shutdownNow();
		threads.shutdownNow();
		workbench.close();
	}

	/**
	 * A connection can end between any two steps of a request, and only the scheduler decides between which. The test
	 * therefore ends many connections while more threads make requests than there are processors, so that some of them
	 * always stand in the middle of a request.
	 */
	@Test
	void failsEveryRequestMadeWhileTheConnectionEnds() throws Exception {
		var connections = IntStream.range(0, CONNECTIONS)
				.mapToObj(connection -> engines.submit(this::endWhileRequesting)).toList();

		for (var connection : connections) connection.get();
	}

	/**
	 * This workbench answers no request and keeps the connection open, as one whose machine left the network does.
	 */
	@Test
	void failsARequestToAWorkbenchThatFellSilent() throws Exception {
		silent.set(true);
		try (WorkbenchConnection connection = WorkbenchConnection.open(pairing, reverse -> { }, Duration.ofSeconds(1))) {
			var request = threads.submit(() -> connection.request(new ReadFacts()));

			ExecutionException lost = assertThrows(ExecutionException.class, () -> request.get(20, TimeUnit.SECONDS));
			assertEquals("Lost workbench 'bench': the workbench fell silent", lost.getCause().getMessage());
		}
	}

	private Void endWhileRequesting() throws Exception {
		try (WorkbenchConnection connection = WorkbenchConnection.open(pairing, reverse -> { })) {
			CountDownLatch requesting = new CountDownLatch(REQUESTERS);
			AtomicBoolean ended = new AtomicBoolean();
			var requesters = IntStream.range(0, REQUESTERS)
					.mapToObj(requester -> threads.submit(() -> requestUntilEnded(connection, requesting, ended))).toList();
			assertTrue(requesting.await(20, TimeUnit.SECONDS));

			assertThrows(WorkbenchException.class, () -> connection.request(new ReadFacts()));
			for (var requester : requesters)
				assertDoesNotThrow(() -> requester.get(20, TimeUnit.SECONDS), "A request still waits although its connection ended");

			return null;
		}
	}

	private static void requestUntilEnded(WorkbenchConnection connection, CountDownLatch requesting, AtomicBoolean ended) {
		while (true) {
			try {
				connection.request(new HeldBack(ended));
			} catch (WorkbenchException over) {
				ended.set(true);
				return;
			} catch (IOException heldBack) {
				requesting.countDown();
			}
		}
	}

	/**
	 * Ends only the workbench's side of a connection. The engine can still send on it, so no request fails merely because
	 * it cannot be sent.
	 */
	private Void endOnRequest(SSLSocket engine) throws IOException {
		try (engine) {
			InputStream input = engine.getInputStream();
			WireLines.read(MAPPER, input, ConnectionHeader.class);
			WireLines.write(MAPPER, engine.getOutputStream(), new Accepted());
			WireLines.read(MAPPER, input, Request.class);
			if (!silent.get()) engine.shutdownOutput();
			input.transferTo(OutputStream.nullOutputStream());

			return null;
		}
	}

	/**
	 * Creates the workbench's certificate with the JDK's {@code keytool}, as a workbench does.
	 */
	private KeyStore createIdentity() throws Exception {
		Path keystore = temporary.resolve("identity.p12");
		String executable = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
		Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", executable).toString(),
				"-genkeypair", "-alias", "workbench", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=bench",
				"-storetype", "PKCS12", "-keystore", keystore.toString(), "-storepass", PASSWORD)
				.redirectErrorStream(true).start();
		String output = new String(keytool.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		assertEquals(0, keytool.waitFor(), output);

		return KeyStore.getInstance(keystore.toFile(), PASSWORD.toCharArray());
	}

	/**
	 * A request that cannot be written before its connection has ended. So a thread makes one after the other on an open
	 * connection, and only the one that meets the end is sent and waits for its answer.
	 */
	private record HeldBack(@JsonIgnore AtomicBoolean ended) implements WorkbenchRequest<Done> {
		@JsonProperty
		boolean sent() throws IOException {
			if (!ended.get()) throw new IOException("The connection is still open");
			return true;
		}

		@Override
		public @NotNull Class<Done> responseType() {
			return Done.class;
		}
	}
}
