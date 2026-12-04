package me.whereareiam.anvil.environment.provisioning.artifact;

import com.sun.net.httpserver.HttpServer;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.cache.api.Cache;
import me.whereareiam.anvil.environment.cache.api.CacheEntry;
import me.whereareiam.anvil.environment.cache.api.exception.CacheException;
import me.whereareiam.anvil.environment.cache.api.model.CacheKey;
import me.whereareiam.anvil.environment.cache.filesystem.FileCache;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpArtifactAcquirerTest {
	private static final Predicate<String> FOUND = body -> !body.equals("[]");

	@TempDir
	Path temporary;

	@Test
	void downloadsAtomicallyAndChecksSha256() throws Exception {
		byte[] content = "immutable artifact".getBytes(StandardCharsets.UTF_8);
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/artifact", exchange -> {
			exchange.sendResponseHeaders(200, content.length);
			exchange.getResponseBody().write(content);
			exchange.close();
		});
		server.start();
		try (var artifacts = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), false, false, 4)) {
			var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/artifact");
			Path destination = temporary.resolve("cache/artifact.jar");
			String sha = "eca6f2c7063ef1bf0c7a3ee5beab0e50fb58b13e205106677b8a2470ad8e00ab";
			assertArrayEquals(content, Files.readAllBytes(artifacts.obtain(uri, destination, sha)));
			Set<Path> beforeFailedReplacement = paths();
			ProvisioningException failure = assertThrows(ProvisioningException.class,
					() -> artifacts.obtain(uri, destination, "00"));
			assertTrue(failure.getMessage().contains("SHA-256 mismatch"));
			assertArrayEquals(content, Files.readAllBytes(destination));
			assertEquals(beforeFailedReplacement, paths(), "A rejected replacement must not leave staging data");
		} finally {
			server.stop(0);
		}
	}

	@Test
	void refreshFailurePreservesMetadataAndSharedCacheSurvivesTransportClosure() throws Exception {
		AtomicReference<String> body = new AtomicReference<>("first metadata");
		AtomicInteger status = new AtomicInteger(200);
		AtomicInteger requests = new AtomicInteger();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/metadata", exchange -> {
			requests.incrementAndGet();
			byte[] content = body.get().getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status.get(), content.length);
			exchange.getResponseBody().write(content);
			exchange.close();
		});
		server.start();
		URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/metadata");
		FileCache cache = new FileCache(temporary);
		try {
			try (var cached = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(cache), false, false, 1)) {
				assertEquals("first metadata", cached.read(uri));
				body.set("refreshed metadata");
				assertEquals("first metadata", cached.read(uri));
				assertEquals(1, requests.get());
			}

			try (var refreshing = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(cache), false, true, 1)) {
				assertEquals("refreshed metadata", refreshing.read(uri));
				assertEquals(2, requests.get());
				Set<Path> beforeFailedRefresh = paths();
				status.set(503);
				ProvisioningException failure = assertThrows(ProvisioningException.class, () -> refreshing.read(uri));
				assertTrue(failure.getMessage().contains("HTTP 503"));
				assertEquals(beforeFailedRefresh, paths(), "A failed refresh must clean its staged download");
			}

			try (var offline = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(cache), true, false, 1)) {
				assertEquals("refreshed metadata", offline.read(uri));
				assertEquals(3, requests.get());
			}
		} finally {
			server.stop(0);
		}
	}

	@Test
	void verifiesPinnedContentBeforeReusingItOffline() throws Exception {
		Path destination = temporary.resolve("artifact.jar");
		Files.writeString(destination, "immutable artifact");
		URI uri = URI.create("https://example.invalid/artifact.jar");
		String sha = "ECA6F2C7063EF1BF0C7A3EE5BEAB0E50FB58B13E205106677B8A2470AD8E00AB";
		try (var artifacts = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), true, false, 1)) {
			assertEquals(destination, artifacts.obtain(uri, destination, sha));
			Files.writeString(destination, "damaged artifact");
			ProvisioningException failure = assertThrows(ProvisioningException.class,
					() -> artifacts.obtain(uri, destination, sha));
			assertTrue(failure.getMessage().contains("unavailable offline"));
			assertEquals("damaged artifact", Files.readString(destination));
		}
	}

	@Test
	void reusesMetadataFromTheExistingCacheLayout() throws Exception {
		URI uri = URI.create("https://example.invalid/catalog");
		FileCache cache = new FileCache(temporary);
		Path metadata = cache.path(CacheKey.builder().namespace("metadata").value(uri.toString()).suffix(".json").build());
		Files.createDirectories(metadata.getParent());
		Files.writeString(metadata, "existing metadata");

		try (var artifacts = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(cache), true, false, 1)) {
			assertEquals("existing metadata", artifacts.read(uri));
		}
	}

	@Test
	void reportsCacheAccessFailuresAsProvisioningFailuresWithTheOriginalCause() {
		CacheException storageFailure = new CacheException("Shared cache is inaccessible");
		FileCache storage = new FileCache(temporary);
		Cache unavailable = new Cache() {
			@Override
			public @NotNull Path path(@NotNull CacheKey key) {
				return storage.path(key);
			}

			@Override
			public @NotNull CacheEntry open(@NotNull Path entry) {
				throw storageFailure;
			}
		};
		URI uri = URI.create("https://example.invalid/artifact.jar");
		try (var artifacts = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(unavailable), true, false, 1)) {
			ProvisioningException acquisition = assertThrows(ProvisioningException.class,
					() -> artifacts.obtain(uri, temporary.resolve("artifact.jar"), null));
			assertSame(storageFailure, acquisition.getCause().getCause());
			assertTrue(acquisition.getMessage().contains(uri.toString()));

			ProvisioningException metadata = assertThrows(ProvisioningException.class, () -> artifacts.read(uri));
			assertSame(storageFailure, metadata.getCause().getCause());
			assertTrue(metadata.getMessage().contains(uri.toString()));
		}
	}

	@Test
	void keepsNoMetadataTheCallerCannotUse() throws Exception {
		AtomicReference<String> body = new AtomicReference<>("[]");
		AtomicInteger requests = new AtomicInteger();
		HttpServer server = metadataServer(body, requests);
		URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/metadata");
		FileCache cache = new FileCache(temporary);
		Path metadata = cache.path(CacheKey.builder().namespace("metadata").value(uri.toString()).suffix(".json").build());
		try (var artifacts = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(cache), false, false, 1)) {
			ProvisioningException empty = assertThrows(ProvisioningException.class, () -> artifacts.read(uri, FOUND));
			assertTrue(empty.getMessage().contains("no usable answer"));
			assertFalse(Files.exists(metadata), "An unusable answer must not be cached");

			body.set("[package]");
			assertEquals("[package]", artifacts.read(uri, FOUND));
			assertEquals("[package]", artifacts.read(uri, FOUND));
			assertEquals(2, requests.get());
		} finally {
			server.stop(0);
		}
	}

	@Test
	void downloadsAgainWhenTheCachedMetadataIsNotUsable() throws Exception {
		AtomicReference<String> body = new AtomicReference<>("[package]");
		AtomicInteger requests = new AtomicInteger();
		HttpServer server = metadataServer(body, requests);
		URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/metadata");
		FileCache cache = new FileCache(temporary);
		Path metadata = cache.path(CacheKey.builder().namespace("metadata").value(uri.toString()).suffix(".json").build());
		Files.createDirectories(metadata.getParent());
		Files.writeString(metadata, "[]");
		try {
			try (var offline = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(cache), true, false, 1)) {
				ProvisioningException failure = assertThrows(ProvisioningException.class, () -> offline.read(uri, FOUND));
				assertTrue(failure.getMessage().contains("unavailable offline"));
				assertEquals("[]", offline.read(uri), "Callers without a check still read what is cached");
			}

			try (var artifacts = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(cache), false, false, 1)) {
				assertEquals("[package]", artifacts.read(uri, FOUND));
				assertEquals("[package]", Files.readString(metadata));
				assertEquals(1, requests.get());
			}
		} finally {
			server.stop(0);
		}
	}

	private static HttpServer metadataServer(AtomicReference<String> body, AtomicInteger requests) throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/metadata", exchange -> {
			requests.incrementAndGet();
			byte[] content = body.get().getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, content.length);
			exchange.getResponseBody().write(content);
			exchange.close();
		});
		server.start();

		return server;
	}

	private Set<Path> paths() throws Exception {
		try (var paths = Files.walk(temporary)) {
			return paths.map(temporary::relativize).collect(Collectors.toSet());
		}
	}

	@Nested
	class Concurrency {
		@Test
		void sharesOneTransferAcrossIndependentAcquirersAndSupportsOfflineMetadata() throws Exception {
			AtomicInteger requests = new AtomicInteger();
			HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			server.createContext("/", exchange -> {
				requests.incrementAndGet();
				byte[] content = "immutable".getBytes();
				exchange.sendResponseHeaders(200, content.length);
				exchange.getResponseBody().write(content);
				exchange.close();
			});
			server.start();
			URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/artifact");
			Path target = temporary.resolve("artifact.jar");
			try (var first = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), false, false, 2);
			     var second = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), false, false, 2);
			     var tasks = Executors.newVirtualThreadPerTaskExecutor()) {
				var futures = IntStream.range(0, 12).mapToObj(index -> tasks.submit(() ->
						(index % 2 == 0 ? first : second).obtain(uri, target, null))).toList();
				for (var future : futures) assertEquals(target, future.get(5, TimeUnit.SECONDS));
				assertEquals(1, requests.get());
				assertEquals("immutable", first.read(uri));
			} finally {
				server.stop(0);
			}

			try (var offline = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), true, false, 2)) {
				assertEquals("immutable", offline.read(uri));
				assertEquals(target, offline.obtain(uri, target, null));
				assertThrows(ProvisioningException.class, () -> offline.obtain(uri, temporary.resolve("missing"), null));
			}
		}

		@Test
		void downloadsIndependentEntriesTogether() throws Exception {
			CountDownLatch entered = new CountDownLatch(2);
			HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			try (var handlers = Executors.newVirtualThreadPerTaskExecutor();
			     var tasks = Executors.newVirtualThreadPerTaskExecutor();
			     var artifacts = new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), false, false, 2)) {
				server.setExecutor(handlers);
				server.createContext("/", exchange -> {
					entered.countDown();
					try {
						if (!entered.await(5, TimeUnit.SECONDS)) {
							exchange.sendResponseHeaders(503, -1);
							return;
						}
						exchange.sendResponseHeaders(200, 1);
						exchange.getResponseBody().write(1);
					} catch (InterruptedException failure) {
						Thread.currentThread().interrupt();
					} finally {
						exchange.close();
					}
				});
				server.start();
				URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
				var first = tasks.submit(() -> artifacts.obtain(uri.resolve("first"), temporary.resolve("first"), null));
				var second = tasks.submit(() -> artifacts.obtain(uri.resolve("second"), temporary.resolve("second"), null));
				assertTimeoutPreemptively(Duration.ofSeconds(8), () -> {
					assertTrue(Files.exists(first.get()));
					assertTrue(Files.exists(second.get()));
				});
			} finally {
				server.stop(0);
			}
		}
	}

	@Nested
	class Installation {
		@Test
		void installsOnceWhenScenariosPrepareOneInstallationAtOnce() throws Exception {
			Path target = temporary.resolve("distributions/neoforge/21.1.252/server");
			AtomicInteger runs = new AtomicInteger();
			CountDownLatch start = new CountDownLatch(1);
			CountDownLatch preparing = new CountDownLatch(8);

			try (var first = acquirer(false);
			     var second = acquirer(false);
			     var tasks = Executors.newVirtualThreadPerTaskExecutor()) {
				var installs = IntStream.range(0, 8).mapToObj(index -> tasks.submit(() -> {
					start.await();
					preparing.countDown();
					return (index % 2 == 0 ? first : second).install(target, staging -> {
						runs.incrementAndGet();
						awaitEveryScenario(preparing);
						Files.createDirectories(staging.resolve("libraries"));
						Files.writeString(staging.resolve("libraries/neoforge.jar"), "library");
						Files.writeString(staging.resolve("server.jar"), "starter");
					});
				})).toList();
				start.countDown();

				for (var install : installs)
					assertEquals(target, install.get(10, TimeUnit.SECONDS));
			}

			assertEquals(1, runs.get());
			assertEquals("starter", Files.readString(target.resolve("server.jar")));
			assertEquals("library", Files.readString(target.resolve("libraries/neoforge.jar")));
			assertEquals(List.of(target), siblings(target), "Only the published installation remains");
		}

		@Test
		void leavesNothingOfAFailedInstallationAndRunsTheNextOne() throws Exception {
			Path target = temporary.resolve("distributions/neoforge/21.1.252/server");

			try (var artifacts = acquirer(false)) {
				ProvisioningException failure = assertThrows(ProvisioningException.class, () -> artifacts.install(target, staging -> {
					Files.writeString(staging.resolve("partial.jar"), "partial");
					throw new IOException("installer failed");
				}));
				assertEquals("installer failed", failure.getCause().getMessage());
				assertFalse(Files.exists(target));
				assertEquals(List.of(), siblings(target), "A failed installation must not leave staging data");

				artifacts.install(target, staging -> Files.writeString(staging.resolve("server.jar"), "starter"));
			}

			assertEquals("starter", Files.readString(target.resolve("server.jar")));
		}

		@Test
		void usesOnlyFinishedInstallationsOffline() throws Exception {
			Path installed = Files.createDirectories(temporary.resolve("installed"));

			try (var offline = acquirer(true)) {
				assertEquals(installed, offline.install(installed, staging -> {
					throw new AssertionError("An installed temporary is not installed again");
				}));
				ProvisioningException failure = assertThrows(ProvisioningException.class,
						() -> offline.install(temporary.resolve("missing"), staging -> {
							throw new AssertionError("Offline installations must not run");
						}));
				assertTrue(failure.getMessage().startsWith("Installation is unavailable offline"), failure.getMessage());
			}
		}

		private HttpArtifactAcquirer acquirer(boolean offline) {
			return new HttpArtifactAcquirer(temporary, new TestArtifactStorage(new FileCache(temporary)), offline, false, 2);
		}

		private static List<Path> siblings(Path target) throws IOException {
			if (!Files.isDirectory(target.getParent())) return List.of();

			try (Stream<Path> entries = Files.list(target.getParent())) {
				return entries.toList();
			}
		}

		/**
		 * Holds the installation until every scenario asked for it, so they all prepare it while it runs.
		 */
		private static void awaitEveryScenario(CountDownLatch preparing) throws IOException {
			try {
				assertTrue(preparing.await(10, TimeUnit.SECONDS), "Every scenario prepares the installation");
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				throw new IOException(interrupted);
			}
		}
	}
}
