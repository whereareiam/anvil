package me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol;

import com.fasterxml.jackson.core.type.TypeReference;
import me.whereareiam.anvil.integration.intellij.ControlledToolingProcess;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.process.ToolingConnection;
import me.whereareiam.anvil.tooling.api.ProcessOperations;
import me.whereareiam.anvil.tooling.api.model.ToolingOperation;
import me.whereareiam.anvil.tooling.api.model.process.console.ConsoleCommandRequest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolingClientTest {
	@Test
	void concurrentRequestsAreCorrelatedIndependentlyOfReplyOrder() throws Exception {
		try (var fixture = new Fixture()) {
			var first = fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("one").text("first").build());
			var second = fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("two").text("second").build());
			assertTrue(first.getSubmitted().join());
			assertTrue(second.getSubmitted().join());
			assertFalse(first.getResult().isDone());
			assertNotEquals(fixture.process.getRequests().get(0).path("id"), fixture.process.getRequests().get(1).path("id"));

			fixture.reply(1, "{\"accepted\":false}");
			assertFalse(second.getResult().join().accepted());
			assertFalse(first.getResult().isDone());
			fixture.reply(0, "{\"accepted\":true}");
			assertTrue(first.getResult().join().accepted());
		}
	}

	@Test
	void malformedPayloadCompletesItsRequestAndAllOtherPendingRequests() throws Exception {
		try (var fixture = new Fixture()) {
			var first = fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("one").text("first").build());
			var second = fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("two").text("second").build());
			fixture.reply(0, "{\"accepted\":\"yes\"}");

			assertThrows(CompletionException.class, first.getResult()::join);
			assertThrows(CompletionException.class, second.getResult()::join);
			assertEquals(1, fixture.failures.size());
		}
	}

	@Test
	void shutdownCompletesRequestsWaitingForTheWriterAndRejectsLaterRequests() throws Exception {
		List<Runnable> writes = new ArrayList<>();
		try (var fixture = new Fixture(writes::add)) {
			var pending = fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("one").text("first").build());
			fixture.client.close(new CancellationException("closed"));

			assertFalse(pending.getSubmitted().join());
			assertThrows(CancellationException.class, pending.getResult()::join);
			writes.forEach(Runnable::run);
			assertTrue(fixture.process.getRequests().isEmpty());
			assertFalse(fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("one").text("late").build()).getSubmitted().join());
		}
	}

	@Test
	void shutdownDoesNotWaitForABlockedWriter() throws Exception {
		try (var fixture = new Fixture(task -> CompletableFuture.runAsync(task))) {
			fixture.process.holdCommandFlush();
			var pending = fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("one").text("first").build());
			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
			while (!fixture.process.isCommandFlushWaiting() && System.nanoTime() < deadline) Thread.sleep(5);
			assertTrue(fixture.process.isCommandFlushWaiting());

			CompletableFuture.runAsync(() -> fixture.client.close(new CancellationException("closed")))
					.get(5, TimeUnit.SECONDS);
			assertFalse(pending.getSubmitted().join());
			assertThrows(CancellationException.class, pending.getResult()::join);
			fixture.process.releaseCommandFlush();
		}
	}

	@Test
	void failedWriteCompletesBothResultsAndLateResponseCannotReviveThem() throws Exception {
		try (var fixture = new Fixture()) {
			fixture.process.setFailCommandFlush(true);
			var pending = fixture.client.request(ProcessOperations.CONSOLE, ConsoleCommandRequest.builder().target("one").text("first").build());
			assertFalse(pending.getSubmitted().join());
			assertThrows(CompletionException.class, pending.getResult()::join);
			fixture.reply(0, "{\"accepted\":true}");
			assertTrue(pending.getResult().isCompletedExceptionally());
		}
	}

	@Test
	void aDeclaredCollectionResultNeedsNoOperationSpecificClientCode() throws Exception {
		var operation = ToolingOperation.<ConsoleCommandRequest, List<String>>builder()
				.name("fixture.lines")
				.requestType(ConsoleCommandRequest.class)
				.responseType(new TypeReference<List<String>>() {})
				.build();
		try (var fixture = new Fixture()) {
			var exchange = fixture.client.request(operation, ConsoleCommandRequest.builder().target("one").text("list").build());
			assertTrue(exchange.getSubmitted().join());
			assertEquals("fixture.lines", fixture.process.getRequests().getFirst().path("operation").asText());
			fixture.reply(0, "[\"first\",\"second\"]");
			assertEquals(List.of("first", "second"), exchange.getResult().join());
		}
	}

	private static final class Fixture implements AutoCloseable {
		private final ControlledToolingProcess process = new ControlledToolingProcess(true);
		private final List<Throwable> failures = new ArrayList<>();
		private final ToolingConnection connection = new ToolingConnection(builder -> process, Runnable::run);
		private final ToolingClient client;

		private Fixture() throws IOException {
			this(Runnable::run);
		}

		private Fixture(Executor executor) throws IOException {
			connection.startRunner(new ProcessBuilder("unused"));
			client = new ToolingClient(connection, executor, snapshot -> {}, output -> {}, failures::add);
			client.receive("{\"type\":\"ready\",\"protocolVersion\":7}");
		}

		private void reply(int index, String payload) {
			String id = process.getRequests().get(index).path("id").asText();
			client.receive("{\"type\":\"response\",\"id\":\"" + id + "\",\"success\":true,\"result\":" + payload + "}");
		}

		@Override
		public void close() {
			process.releaseCommandFlush();
			client.close(new CancellationException("closed"));
			connection.stop();
		}
	}
}
