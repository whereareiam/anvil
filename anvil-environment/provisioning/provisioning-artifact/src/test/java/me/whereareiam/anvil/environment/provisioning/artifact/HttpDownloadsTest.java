package me.whereareiam.anvil.environment.provisioning.artifact;

import com.sun.net.httpserver.HttpServer;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.cache.filesystem.FileCache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpDownloadsTest {
	private static final int LIMIT = 2;

	@TempDir
	Path temporary;

	@Test
	void refusesALimitThatLetsNothingThrough() {
		assertThrows(IllegalArgumentException.class, () -> new HttpDownloads(0));
	}

	/**
	 * The server holds every transfer until the test ends them, so one beyond the limit would arrive while they run.
	 */
	@Test
	void limitsTheTransfersOfEveryPolicyTogether() throws Exception {
		Semaphore arrived = new Semaphore(0);
		CompletableFuture<Void> ended = new CompletableFuture<>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);

		try (var handlers = Executors.newVirtualThreadPerTaskExecutor();
		     var tasks = Executors.newVirtualThreadPerTaskExecutor();
		     var downloads = new HttpDownloads(LIMIT)) {
			server.setExecutor(handlers);
			server.createContext("/", exchange -> {
				arrived.release();
				ended.join();
				exchange.sendResponseHeaders(200, 1);
				exchange.getResponseBody().write(1);
				exchange.close();
			});
			server.start();

			URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
			List<HttpArtifactAcquirer> engines = List.of(acquirer(downloads, false), acquirer(downloads, true));
			var transfers = IntStream.range(0, 2 * LIMIT).mapToObj(index -> tasks.submit(() -> engines.get(index % engines.size())
					.obtain(uri.resolve("artifact-" + index), temporary.resolve("artifact-" + index), null))).toList();

			try {
				assertTrue(arrived.tryAcquire(LIMIT, 10, TimeUnit.SECONDS), "As many transfers as the limit allows run at once");
				assertFalse(arrived.tryAcquire(250, TimeUnit.MILLISECONDS), "One more waits until a transfer ended");
			} finally {
				ended.complete(null);
			}

			for (var transfer : transfers) transfer.get(20, TimeUnit.SECONDS);
		} finally {
			server.stop(0);
		}
	}

	@Test
	void asksAgainOnceTheTimeAServerNamedHasPassed() throws Exception {
		AtomicInteger requests = new AtomicInteger();
		try (var server = refusing(requests, 2, 429, "0"); var downloads = new HttpDownloads(1)) {
			Path target = temporary.resolve("artifact");
			downloads.download(server.uri(), target);

			assertEquals("content", Files.readString(target));
			assertEquals(3, requests.get());
		}
	}

	@ParameterizedTest(name = "{0} asking for {1} seconds is asked {2} times")
	@CsvSource({"429, 0, 5", "503, 0, 5", "429, 3600, 1", "404, 0, 1", "503, , 1"})
	void givesUpOnAServerThatKeepsRefusing(int status, String seconds, int expected) throws Exception {
		AtomicInteger requests = new AtomicInteger();
		try (var server = refusing(requests, Integer.MAX_VALUE, status, seconds); var downloads = new HttpDownloads(1)) {
			ProvisioningException failure = assertThrows(ProvisioningException.class,
					() -> downloads.download(server.uri(), temporary.resolve("artifact")));

			assertEquals("Download failed with HTTP " + status + ": " + server.uri(), failure.getMessage());
			assertEquals(expected, requests.get());
		}
	}

	/**
	 * Starts a server that refuses the first requests and then serves {@code content}.
	 */
	private static RefusingServer refusing(AtomicInteger requests, int refusals, int status, String seconds) throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			boolean refused = requests.incrementAndGet() <= refusals;
			if (refused && seconds != null) exchange.getResponseHeaders().set("Retry-After", seconds);

			byte[] body = "content".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(refused ? status : 200, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();

		return new RefusingServer(server);
	}

	private record RefusingServer(HttpServer server) implements AutoCloseable {
		URI uri() {
			return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/artifact");
		}

		@Override
		public void close() {
			server.stop(0);
		}
	}

	private HttpArtifactAcquirer acquirer(HttpDownloads downloads, boolean refresh) {
		return new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), downloads, false, refresh);
	}
}
