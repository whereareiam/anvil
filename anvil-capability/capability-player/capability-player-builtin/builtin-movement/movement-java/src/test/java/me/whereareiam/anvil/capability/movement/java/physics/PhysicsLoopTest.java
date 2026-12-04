package me.whereareiam.anvil.capability.movement.java.physics;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhysicsLoopTest {
	private final AtomicInteger ticks = new AtomicInteger();
	private final List<Throwable> failures = new CopyOnWriteArrayList<>();
	private final AtomicReference<Runnable> tick = new AtomicReference<>(ticks::incrementAndGet);
	private final PhysicsLoop loop = new PhysicsLoop("Alice", Duration.ofMillis(5), () -> tick.get().run(), failures::add);

	@AfterEach
	void close() {
		loop.close();
	}

	@Test
	void ticksOnAVirtualThreadNamedAfterThePlayerUntilStopped() {
		AtomicReference<Thread> thread = new AtomicReference<>();
		tick.set(() -> {
			thread.set(Thread.currentThread());
			ticks.incrementAndGet();
		});

		loop.start();
		loop.await(() -> ticks.get() >= 3, Duration.ofSeconds(5), "stopped");
		loop.stop();
		int stopped = ticks.get();

		assertTrue(thread.get().isVirtual());
		assertEquals("anvil-physics-Alice", thread.get().getName());
		assertFalse(loop.running());
		await("no tick after the loop stopped").during(Duration.ofMillis(50)).atMost(Duration.ofSeconds(5))
				.until(() -> ticks.get() == stopped);
	}

	@Test
	void stopsAtAFailedTickReportsItOnceAndWakesItsWaiters() throws InterruptedException {
		RuntimeException failure = new IllegalStateException("broken tick");
		AtomicReference<Boolean> broken = new AtomicReference<>(false);
		tick.set(() -> {
			if (broken.get()) throw failure;
		});
		loop.start();
		CountDownLatch woken = new CountDownLatch(1);
		AtomicReference<IllegalStateException> waited = new AtomicReference<>();
		Thread waiter = Thread.ofVirtual().start(() -> {
			try {
				loop.await(() -> false, Duration.ofSeconds(30), "turned off");
			} catch (IllegalStateException exception) {
				waited.set(exception);
			}
			woken.countDown();
		});
		await("the waiter waits").atMost(Duration.ofSeconds(5)).pollInterval(Duration.ofMillis(1))
				.until(() -> waiter.getState() == Thread.State.TIMED_WAITING);

		broken.set(true);

		assertTrue(woken.await(5, TimeUnit.SECONDS));
		assertEquals("turned off", waited.get().getMessage());
		await("the failure reported once").during(Duration.ofMillis(30)).atMost(Duration.ofSeconds(5))
				.until(() -> failures.equals(List.of(failure)));
		assertFalse(loop.running());
	}

	@Test
	void runsNoTickThatWaitedForTheLockAfterItClosed() {
		Thread thread = startedThread();
		loop.run(() -> {
			awaitTickWaitingForTheLock(thread);
			loop.close();
		});
		int closed = ticks.get();

		await("no tick after the loop closed").during(Duration.ofMillis(50)).atMost(Duration.ofSeconds(5))
				.until(() -> ticks.get() == closed);
		assertFalse(loop.running());
		assertThrows(IllegalStateException.class, loop::start);
	}

	@Test
	void runsNoTickAfterItStopped() {
		Thread thread = startedThread();
		loop.run(() -> {
			awaitTickWaitingForTheLock(thread);
			loop.stop();
		});
		int stopped = ticks.get();

		await("no tick after the loop stopped").during(Duration.ofMillis(50)).atMost(Duration.ofSeconds(5))
				.until(() -> ticks.get() == stopped);
	}

	@Test
	void endsAWaitThatDoesNotReachItsTickInTime() {
		IllegalStateException failure = assertThrows(IllegalStateException.class, () -> {
			loop.start();
			loop.await(() -> false, Duration.ofMillis(30), "stopped");
		});

		assertTrue(failure.getMessage().contains("did not reach"), failure.getMessage());
	}

	/**
	 * Starts the loop and returns its thread once its first tick ran.
	 */
	private Thread startedThread() {
		AtomicReference<Thread> thread = new AtomicReference<>();
		tick.set(() -> {
			thread.set(Thread.currentThread());
			ticks.incrementAndGet();
		});
		loop.start();
		loop.await(() -> ticks.get() >= 1, Duration.ofSeconds(5), "stopped");
		return thread.get();
	}

	/**
	 * Waits, holding the loop's lock, until the loop's next tick is due and waits for the lock: its thread parks
	 * without a timeout, where between ticks it sleeps with one.
	 */
	private static void awaitTickWaitingForTheLock(Thread thread) {
		await("a tick waits for the lock").atMost(Duration.ofSeconds(5)).pollInterval(Duration.ofMillis(1))
				.until(() -> thread.getState() == Thread.State.WAITING);
	}
}
