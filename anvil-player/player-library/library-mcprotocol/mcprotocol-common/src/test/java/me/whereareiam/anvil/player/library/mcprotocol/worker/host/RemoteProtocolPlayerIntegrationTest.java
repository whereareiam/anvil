package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.capability.inventory.model.SlotSelection;
import me.whereareiam.anvil.capability.messages.model.MessageText;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import me.whereareiam.anvil.player.api.channel.model.EventDescriptor;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.api.model.GameConnection;
import me.whereareiam.anvil.player.api.model.PlayerConnectionEvent;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.catalog.McProtocolReleaseCatalog;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.EventWorkerExtension;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@Tag("integration")
class RemoteProtocolPlayerIntegrationTest {
	@AutoClose
	private final LocalWorkers workers;

	RemoteProtocolPlayerIntegrationTest(@TempDir Path temporary) {
		workers = new LocalWorkers(temporary);
	}

	@ParameterizedTest
	@CsvSource({"1.18.2,false", "1.18.2,true", "26.1.2,false", "26.1.2,true"})
	void listenerFailuresStayWithOnePlayerWhileAnotherIssuesRpcInsideCallback(String version, boolean badSchema) throws Exception {
		try (ProtocolWorkerProcess worker = workers.start(release(version))) {
			ProtocolPlayer alice = worker.create(request(version, "Alice"), null);
			ProtocolPlayer bob = worker.create(request(version, "Bob"), null);
			ProtocolChannel aliceChannel = channel(alice);
			ProtocolChannel bobChannel = channel(bob);
			var entered = new CountDownLatch(1);
			var proceed = new CountDownLatch(1);
			var nested = new CompletableFuture<MessageText>();
			try {
				bobChannel.subscribe(EventWorkerExtension.CHANGED, message -> {
					entered.countDown();
					try {
						if (!proceed.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("callback gate timed out");
						nested.complete(bobChannel.request(EventWorkerExtension.ECHO, message));
					} catch (InterruptedException interrupted) {
						Thread.currentThread().interrupt();
						throw new IllegalStateException(interrupted);
					}
				});
				if (badSchema)
					aliceChannel.subscribe(
							new EventDescriptor<>(EventWorkerExtension.CHANGED.id(), SlotSelection.class),
							ignored -> fail("schema must reject this event")
					);
				else
					aliceChannel.subscribe(EventWorkerExtension.CHANGED, ignored -> {
						throw new IllegalArgumentException("custom listener failed");
					});

				bobChannel.request(EventWorkerExtension.EMIT, new MessageText("nested reply"));
				assertTrue(entered.await(3, TimeUnit.SECONDS));
				aliceChannel.request(EventWorkerExtension.EMIT, new MessageText("wrong shape"));
				IllegalStateException failure = assertThrows(IllegalStateException.class,
						() -> aliceChannel.await(() -> false, "observe a value", Duration.ofSeconds(3)));
				assertTrue(failure.getMessage().contains("Alice"));
				assertTrue(failure.getMessage().contains(EventWorkerExtension.CHANGED.id()));
				assertInstanceOf(IllegalArgumentException.class, failure.getCause());

				proceed.countDown();
				assertEquals(new MessageText("nested reply"), nested.get(3, TimeUnit.SECONDS));
				assertEquals(new MessageText("still open"), bobChannel.request(EventWorkerExtension.ECHO, new MessageText("still open")));
				IllegalStateException destroying = assertThrows(IllegalStateException.class, alice::destroy);
				assertEquals(failure.getMessage(), destroying.getMessage());
				assertSame(failure.getCause(), destroying.getCause());
			} finally {
				proceed.countDown();
				try { alice.destroy(); } finally { bob.destroy(); }
			}
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"1.18.2", "26.1.2"})
	void destructionDrainsAcceptedCallbacksBeforeRemovingTheirChildPlayer(String version) throws Exception {
		try (ProtocolWorkerProcess worker = workers.start(release(version)); var closers = Executors.newVirtualThreadPerTaskExecutor()) {
			ProtocolPlayer player = worker.create(request(version, "Alice"), null);
			ProtocolChannel channel = channel(player);
			var entered = new CountDownLatch(1);
			var proceed = new CountDownLatch(1);
			var closing = new CountDownLatch(1);
			var callback = new CompletableFuture<MessageText>();
			try {
				channel.subscribe(EventWorkerExtension.CHANGED, message -> {
					entered.countDown();
					await(proceed);
					callback.complete(channel.request(EventWorkerExtension.ECHO, message));
				});
				channel.request(EventWorkerExtension.EMIT, new MessageText("drained"));
				assertTrue(entered.await(3, TimeUnit.SECONDS));
				var destruction = closers.submit(() -> { closing.countDown(); player.destroy(); });
				assertTrue(closing.await(3, TimeUnit.SECONDS));
				proceed.countDown();
				assertEquals(new MessageText("drained"), callback.get(3, TimeUnit.SECONDS));
				destruction.get(3, TimeUnit.SECONDS);
				assertTrue(player.destroyed());
			} finally { proceed.countDown(); player.destroy(); }
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"1.18.2", "26.1.2"})
	void destructionInsideCallbackDoesNotJoinItselfOrReplayQueuedNormalEvents(String version) throws Exception {
		try (ProtocolWorkerProcess worker = workers.start(release(version))) {
			ProtocolPlayer player = worker.create(request(version, "Alice"), null);
			ProtocolPlayer other = worker.create(request(version, "Bob"), null);
			ProtocolChannel channel = channel(player);
			var entered = new CountDownLatch(1);
			var proceed = new CountDownLatch(1);
			var notified = new CountDownLatch(1);
			var callbacks = new AtomicInteger();
			try {
				channel.subscribe(EventWorkerExtension.CHANGED, message -> {
					callbacks.incrementAndGet();
					entered.countDown();
					await(proceed);
					player.destroy();
				});
				channel.subscribe(EventWorkerExtension.CHANGED, ignored -> {
					callbacks.incrementAndGet();
					channel.request(EventWorkerExtension.ECHO, new MessageText("must be canceled"));
				});
				channel.subscribe(PlayerConnectionEvent.DESTROYED, ignored -> notified.countDown());
				channel.request(EventWorkerExtension.EMIT, new MessageText("first"));
				assertTrue(entered.await(3, TimeUnit.SECONDS));
				channel.request(EventWorkerExtension.EMIT, new MessageText("queued"));
				proceed.countDown();
				assertTrue(notified.await(3, TimeUnit.SECONDS));
				assertEquals(1, callbacks.get());
				assertTrue(player.destroyed());
				assertEquals(new MessageText("other player"), channel(other)
						.request(EventWorkerExtension.ECHO, new MessageText("other player")));
			} finally {
				proceed.countDown();
				try { player.destroy(); } finally { other.destroy(); }
			}
		}
	}

	private void await(CountDownLatch latch) {
		try {
			if (!latch.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("callback gate timed out");
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(interrupted);
		}
	}

	private ProtocolChannel channel(ProtocolPlayer player) {
		return player.channel().orElseThrow();
	}

	private ProtocolRelease release(String version) {
		MinecraftVersion parsed = MinecraftVersion.parse(version);
		return McProtocolReleaseCatalog.load(null).releases().stream()
				.filter(candidate -> candidate.minecraftVersions().contains(parsed))
				.findFirst()
				.orElseThrow();
	}

	private PlayerRequest request(String version, String name) {
		MinecraftVersion parsed = MinecraftVersion.parse(version);
		return PlayerRequest.builder().name(name)
				.clientVersion(parsed)
				.connection(GameConnection.builder().address(new InetSocketAddress("localhost", 9)).build())
				.build();
	}
}
