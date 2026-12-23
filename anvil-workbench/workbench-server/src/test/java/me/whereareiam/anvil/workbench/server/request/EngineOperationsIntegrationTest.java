package me.whereareiam.anvil.workbench.server.request;

import com.sun.net.httpserver.HttpServer;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.java.model.JavaArchive;
import me.whereareiam.anvil.api.java.model.JavaRequirement;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessRequest;
import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.protocol.WireProtocol;
import me.whereareiam.anvil.workbench.protocol.workbench.model.Hello;
import me.whereareiam.anvil.workbench.protocol.workbench.model.ReadFacts;
import me.whereareiam.anvil.workbench.remote.RemoteWorkbench;
import me.whereareiam.anvil.workbench.remote.connection.WorkbenchConnection;
import me.whereareiam.anvil.workbench.remote.pairing.model.Pairing;
import me.whereareiam.anvil.workbench.server.WorkbenchServer;
import me.whereareiam.anvil.workbench.server.config.ServerSettings;
import me.whereareiam.anvil.workbench.server.type.DownloadLimit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Engines with different download settings on one workbench, which download into the cache they share from a vendor
 * whose answers change between their runs.
 */
@Tag("integration")
class EngineOperationsIntegrationTest {
	private static final DownloadPolicy MISSING = DownloadPolicy.builder().build();
	private static final DownloadPolicy REFRESHING = DownloadPolicy.builder().refresh(true).build();
	private static final DownloadPolicy OFFLINE = DownloadPolicy.builder().offline(true).build();

	@TempDir
	Path temporary;

	private final AtomicReference<String> published = new AtomicReference<>("build 1");
	private final AtomicInteger downloads = new AtomicInteger();
	private HttpServer vendor;
	private WorkbenchServer server;
	private Pairing pairing;

	@BeforeEach
	void startVendorAndWorkbench() throws Exception {
		vendor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		vendor.createContext("/", exchange -> {
			downloads.incrementAndGet();
			byte[] content = published.get().getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, content.length);
			exchange.getResponseBody().write(content);
			exchange.close();
		});
		vendor.start();
		startWorkbench(DownloadLimit.REFRESH);
	}

	@AfterEach
	void stopVendorAndWorkbench() throws IOException {
		vendor.stop(0);
		server.close();
	}

	@Test
	void refusesAnEngineOfAnotherProtocolVersion() throws Exception {
		try (WorkbenchConnection connection = WorkbenchConnection.open(pairing, reverse -> { })) {
			int older = WireProtocol.VERSION - 1;
			WorkbenchException refused = assertThrows(WorkbenchException.class, () -> connection.call(new Hello(older, null)));
			assertEquals("This workbench speaks protocol " + WireProtocol.VERSION + ", but the engine speaks " + older
					+ "; run the same Anvil version on both", refused.getMessage());
		}
	}

	@Test
	void answersNoRequestBeforeTheGreeting() throws Exception {
		try (WorkbenchConnection connection = WorkbenchConnection.open(pairing, reverse -> { })) {
			WorkbenchException refused = assertThrows(WorkbenchException.class, () -> connection.call(new ReadFacts()));

			assertEquals("An engine must greet the workbench before it sends ReadFacts", refused.getMessage());
		}
	}

	@Test
	void downloadsADocumentAgainForAnEngineThatRefreshes() {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, MISSING)) {
			assertEquals("build 1", workbench.artifacts().read(vendor("/builds")));
			published.set("build 2");
			assertEquals("build 1", workbench.artifacts().read(vendor("/builds")), "A kept document answers every later read");
		}

		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, REFRESHING)) {
			assertEquals("build 2", workbench.artifacts().read(vendor("/builds")));
			assertEquals(2, downloads.get());
		}
	}

	@Test
	void downloadsNothingForAnEngineThatIsOffline() {
		Path kept;
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, MISSING)) {
			kept = workbench.artifacts().obtain(vendor("/kept.jar"), workbench.cacheDirectory().resolve("kept.jar"), null);
			assertEquals("build 1", workbench.artifacts().read(vendor("/kept")));
		}

		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, OFFLINE)) {
			assertEquals("build 1", workbench.artifacts().read(vendor("/kept")));
			assertEquals(kept, workbench.artifacts().obtain(vendor("/kept.jar"), kept, null));

			assertUnavailableOffline(workbench);
			assertEquals(2, downloads.get());
		}
	}

	/**
	 * Local execution looks for a process's Java on the workbench itself, while it prepares the process.
	 */
	@Test
	void preparesAProcessWithoutDownloadingItsJavaForAnEngineThatIsOffline() {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, OFFLINE);
		     ExecutionSession session = workbench.executions().get("local").open(ExecutionContext.builder().build())) {
			ProvisioningException failure = assertThrows(ProvisioningException.class, () -> session.prepare(ProcessRequest.builder()
					.name("lobby")
					.workspace(workbench.workDirectory().resolve("run/lobby"))
					.javaSelection(JavaSelection.builder()
							.requirement(JavaRequirement.builder().featureVersion(21).build())
							.source(JavaArchive.builder().uri(vendor("/jdk.tar.gz")).sha256("a".repeat(64)).build())
							.build())
					.build()));

			assertTrue(failure.getMessage().contains("unavailable offline"), failure.getMessage());
			assertEquals(0, downloads.get());
		}
	}

	@Test
	void followsEachEnginesOwnSettingsWhileTheyShareTheWorkbench() {
		try (RemoteWorkbench plain = RemoteWorkbench.connect(pairing, MISSING);
		     RemoteWorkbench refreshing = RemoteWorkbench.connect(pairing, REFRESHING);
		     RemoteWorkbench offline = RemoteWorkbench.connect(pairing, OFFLINE)) {
			assertEquals("build 1", plain.artifacts().read(vendor("/builds")));
			published.set("build 2");
			assertEquals("build 1", offline.artifacts().read(vendor("/builds")));
			assertEquals("build 2", refreshing.artifacts().read(vendor("/builds")));

			assertEquals("build 2", plain.artifacts().read(vendor("/builds")), "The engines share one cache");
			assertUnavailableOffline(offline);
			assertEquals(2, downloads.get());
		}
	}

	@Test
	void refusesAnEngineThatRefreshesWhereTheOperatorForbidsIt() throws Exception {
		startWorkbench(DownloadLimit.MISSING);

		WorkbenchException refused = assertThrows(WorkbenchException.class, () -> RemoteWorkbench.connect(pairing, REFRESHING));
		assertEquals("Workbench 'bench' refreshes no downloads: its operator set downloads = \"missing\". Run without anvil.refresh.",
				refused.getMessage());

		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, MISSING)) {
			assertEquals("build 1", workbench.artifacts().read(vendor("/builds")), "What is missing is still downloaded");
		}
	}

	@Test
	void usesOnlyWhatItKeepsWhereTheOperatorForbidsDownloads() throws Exception {
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, MISSING)) {
			assertEquals("build 1", workbench.artifacts().read(vendor("/builds")));
		}

		startWorkbench(DownloadLimit.NONE);
		try (RemoteWorkbench workbench = RemoteWorkbench.connect(pairing, MISSING)) {
			assertEquals("build 1", workbench.artifacts().read(vendor("/builds")));
			assertUnavailableOffline(workbench);
			assertEquals(1, downloads.get());
		}
	}

	/**
	 * Starts the workbench under the operator's limit, in place of one that runs already, whose cache it keeps.
	 */
	private void startWorkbench(DownloadLimit limit) throws Exception {
		if (server != null) server.close();

		ServerSettings settings = ServerSettings.read(temporary.resolve("workbench")).toBuilder()
				.name("bench").bindAddress("127.0.0.1").port(0).clearExecutions().execution(ServerSettings.LOCAL)
				.downloads(limit).build();
		server = new WorkbenchServer(settings);
		server.start();
		pairing = WorkbenchConnection.pair("bench", "127.0.0.1:" + server.port(), server.newPairingCode(), "test-engine");
	}

	private void assertUnavailableOffline(RemoteWorkbench workbench) {
		ProvisioningException document = assertThrows(ProvisioningException.class,
				() -> workbench.artifacts().read(vendor("/missing")));
		assertTrue(document.getMessage().contains("unavailable offline"), document.getMessage());

		Path missing = workbench.cacheDirectory().resolve("missing.jar");
		ProvisioningException artifact = assertThrows(ProvisioningException.class,
				() -> workbench.artifacts().obtain(vendor("/missing.jar"), missing, null));
		assertTrue(artifact.getMessage().contains("unavailable offline"), artifact.getMessage());
	}

	private URI vendor(String path) {
		return URI.create("http://127.0.0.1:" + vendor.getAddress().getPort() + path);
	}
}
