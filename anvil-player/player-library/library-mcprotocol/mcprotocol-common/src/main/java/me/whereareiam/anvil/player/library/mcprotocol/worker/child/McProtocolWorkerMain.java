package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.type.WorkerControlOperation;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageWriter;
import me.whereareiam.anvil.player.worker.WorkerExtensions;
import me.whereareiam.toolkit.linkage.ClassPath;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;

/**
 * Executable composition root for one release-specific MCProtocolLib worker. The release itself, its client
 * segment and the selected capability segments are on the class path chosen by the host.
 */
public final class McProtocolWorkerMain {
	/**
	 * Verifies the segments and the loaded release's protocol before constructing or announcing the worker.
	 *
	 * @param arguments release key version and expected native protocol number
	 * @throws Exception when the loaded runtime does not match or the worker fails
	 */
	public static void main(@NotNull String[] arguments) throws Exception {
		if (arguments.length != 2) throw new IllegalArgumentException("Expected the release key version and the native protocol number");

		MinecraftVersion version = MinecraftVersion.parse(arguments[0]);
		int expected = Integer.parseInt(arguments[1]);
		WorkerSegments segments;
		try (ClassPath classPath = ClassPath.running()) {
			segments = WorkerSegments.verify(McProtocolWorkerMain.class.getClassLoader(), classPath, version, System.err::println);
		}

		run(version, expected, segments.client(), segments);
	}

	/**
	 * Runs the worker for the release's client, capturing the session type its segment names, which the worker's
	 * players are typed by.
	 */
	private static <S> void run(
			MinecraftVersion version,
			int expected,
			McProtocolClient<S> client,
			WorkerSegments segments
	) throws IOException {
		int actual = client.protocolNumber();
		if (expected != actual) throw new IllegalStateException("Expected protocol " + expected + " but loaded " + actual);

		WorkerExtensions capabilities = WorkerExtensions.discover(McProtocolClient.LIBRARY_ID,
				WorkerControlOperation.wireNames());
		WorkerMessageWriter responses = new WorkerMessageWriter(System.out);
		try (McProtocolWorker<S> worker = new McProtocolWorker<>(client, segments, capabilities, responses)) {
			responses.ready(version.toString(), actual, segments.selected(), capabilities.capabilities(), capabilities.unavailable());
			worker.run(System.in);
		}
	}
}
