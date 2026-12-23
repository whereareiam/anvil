package me.whereareiam.anvil.environment.provisioning.artifact;

import com.sun.net.httpserver.HttpServer;
import me.whereareiam.anvil.environment.cache.filesystem.FileCache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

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

	private HttpArtifactAcquirer acquirer(HttpDownloads downloads, boolean refresh) {
		return new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), downloads, false, refresh);
	}
}
