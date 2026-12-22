package me.whereareiam.anvil.integration.intellij.account.view;

import com.intellij.testFramework.PlatformTestUtil;
import me.whereareiam.anvil.integration.intellij.AccountPlatformTestCase;
import me.whereareiam.anvil.integration.intellij.SwingTestSupport;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

public class BackgroundWorkTest extends AccountPlatformTestCase {
	private final List<Boolean> busy = new ArrayList<>();
	private final List<String> feedback = new ArrayList<>();
	private boolean closed;

	public void testAFailedStepIsReportedAndFreesTheWindow() throws Exception {
		work().run("Working…", () -> {
			throw new IOException("disk full");
		}, ignored -> fail("A failed step has no result."));

		SwingTestSupport.await(() -> feedback.size() == 2);

		assertEquals(List.of("Working…", "Could not complete the operation: disk full"), feedback);
		assertEquals(List.of(true, false), busy);
	}

	public void testAnOlderReloadNeverReplacesTheLatest() throws Exception {
		var work = work();
		var release = new CountDownLatch(1);
		List<String> loaded = new ArrayList<>();
		work.reload(() -> {
			release.await();
			return "old";
		}, loaded::add);
		work.reload(() -> "new", loaded::add);
		SwingTestSupport.await(() -> !loaded.isEmpty());

		release.countDown();
		List<String> marker = new ArrayList<>();
		work.reload(() -> "newest", marker::add);
		SwingTestSupport.await(() -> !marker.isEmpty());

		assertEquals(List.of("new"), loaded);
		assertFalse(busy.getLast());
	}

	public void testNothingIsReportedOnceTheWindowHasClosed() throws Exception {
		var work = work();
		var finished = new CountDownLatch(1);
		List<String> reported = new ArrayList<>();
		closed = true;
		work.run("Working…", () -> {
			finished.countDown();
			return "late";
		}, reported::add);
		finished.await();

		work.reload(() -> "later", reported::add);
		PlatformTestUtil.dispatchAllEventsInIdeEventQueue();

		assertEquals(List.of(), reported);
		assertEquals(List.of("Working…"), feedback);
	}

	private BackgroundWork work() {
		return new BackgroundWork(getProject(), () -> closed, busy::add, feedback::add);
	}
}
