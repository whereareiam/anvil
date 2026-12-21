package me.whereareiam.anvil.engine.scenario;

import me.whereareiam.anvil.api.model.scenario.AnvilScenario;
import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioSessionTest {
	private final List<String> events = new CopyOnWriteArrayList<>();

	@Test
	@Timeout(10)
	void finishingDuringABlockedStartupClosesTheScenarioAndTheStartupDoesNotReopenIt() throws Exception {
		BlockingContext context = new BlockingContext();
		context.blocking = true;
		ScenarioSession session = ScenarioSession.prepare(context, List.of(), closed -> events.add("closed"),
				Runnable::run, new ObserverGuard());

		try (var tasks = Executors.newVirtualThreadPerTaskExecutor()) {
			var startup = tasks.submit(session::start);
			assertTrue(context.starting.await(5, TimeUnit.SECONDS));

			session.finish(false);
			assertTrue(session.finished());
			context.released.countDown();
			var failure = assertThrows(ExecutionException.class, () -> startup.get(5, TimeUnit.SECONDS));
			assertEquals("Cannot execute setup for a closed scenario", failure.getCause().getMessage());
		}

		assertTrue(session.finished());
		var refused = assertThrows(IllegalStateException.class, session::start);
		assertEquals("Cannot start a closed scenario", refused.getMessage());
		assertEquals(List.of("start", "finish:false", "closed"), events);
	}

	@Test
	@Timeout(10)
	void finishingDuringABlockedRestartClosesTheScenarioAndTheRestartDoesNotReopenIt() throws Exception {
		BlockingContext context = new BlockingContext();
		ScenarioSession session = ScenarioSession.prepare(context, List.of(), closed -> events.add("closed"),
				Runnable::run, new ObserverGuard());
		session.start();
		context.blocking = true;

		try (var tasks = Executors.newVirtualThreadPerTaskExecutor()) {
			var restart = tasks.submit(session::start);
			assertTrue(context.starting.await(5, TimeUnit.SECONDS));

			session.finish(true);
			assertTrue(session.finished());
			context.released.countDown();
			restart.get(5, TimeUnit.SECONDS);
		}

		assertTrue(session.finished());
		var failure = assertThrows(IllegalStateException.class, session::start);
		assertEquals("Cannot start a closed scenario", failure.getMessage());
		assertEquals(List.of("start", "start", "finish:true", "closed"), events);
	}

	@Test
	void aFailedFirstStartFinishesTheScenario() {
		BlockingContext context = new BlockingContext();
		context.failure = new IllegalStateException("Start failed");
		ScenarioSession session = ScenarioSession.prepare(context, List.of(), closed -> events.add("closed"),
				Runnable::run, new ObserverGuard());

		assertFalse(session.finished());
		assertThrows(IllegalStateException.class, session::start);
		assertTrue(session.finished());
		assertEquals(List.of("start", "finish:false", "closed"), events);
	}

	private final class BlockingContext implements ScenarioContext {
		private final AnvilScenario scenario = AnvilScenario.builder().name("test").entrypoint("server").build();
		private final CountDownLatch starting = new CountDownLatch(1);
		private final CountDownLatch released = new CountDownLatch(1);
		private volatile boolean blocking;
		private volatile RuntimeException failure;

		@Override
		public void start() {
			events.add("start");
			if (failure != null) throw failure;
			if (!blocking) return;

			starting.countDown();
			try {
				if (!released.await(5, TimeUnit.SECONDS)) throw new AssertionError("Startup was not released");
			} catch (InterruptedException interrupted) {
				Thread.currentThread().interrupt();
				throw new AssertionError(interrupted);
			}
		}

		@Override
		public @NotNull AnvilScenario definition() {
			return scenario;
		}

		@Override
		public @NotNull ScenarioProcesses processes() {
			throw new UnsupportedOperationException("Session lifecycle fixture");
		}

		@Override
		public @NotNull PlayerManager players() {
			throw new UnsupportedOperationException("Session lifecycle fixture");
		}

		@Override
		public void finish(boolean successful) {
			events.add("finish:" + successful);
		}
	}
}
