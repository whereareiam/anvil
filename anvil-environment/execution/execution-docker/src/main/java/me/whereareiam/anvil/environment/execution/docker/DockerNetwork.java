package me.whereareiam.anvil.environment.execution.docker;

import com.github.dockerjava.api.DockerClient;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Owns one Docker network and removes it when the execution session closes.
 */
@RequiredArgsConstructor
public final class DockerNetwork implements AutoCloseable {
	private final @NotNull DockerClient client;
	@Getter
	private final @NotNull String id;
	private boolean closed;

	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;

		DockerCalls.run("Could not remove Docker network " + id, () -> client.removeNetworkCmd(id).exec());
	}
}
