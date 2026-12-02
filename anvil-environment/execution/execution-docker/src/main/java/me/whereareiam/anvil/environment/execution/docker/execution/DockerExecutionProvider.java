package me.whereareiam.anvil.environment.execution.docker.execution;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.docker.DockerEngine;
import me.whereareiam.anvil.environment.execution.docker.execution.config.DockerExecutionSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Executes a scenario in containers on the local Docker daemon.
 */
@RequiredArgsConstructor
public final class DockerExecutionProvider implements ExecutionProvider {
	/**
	 * Docker image configuration.
	 */
	private final @NotNull DockerExecutionSettings settings;

	/**
	 * Creates the service-discovered provider with no image overrides.
	 *
	 * <p>Image mappings can be supplied through the explicit constructor when Docker execution is
	 * configured by an embedding application.</p>
	 */
	public DockerExecutionProvider() {
		this(DockerExecutionSettings.builder().build());
	}

	@Override
	public @NotNull String id() {
		return "docker";
	}

	/**
	 * Docker forwards a published port through its proxy or address translation, so a container sees the bridge
	 * gateway instead of the client's address.
	 */
	@Override
	public boolean preservesClientAddress() {
		return false;
	}

	/**
	 * Each environment is a private container network, and its containers address their peers by network alias.
	 */
	@Override
	public boolean connectsEnvironments() {
		return false;
	}

	/**
	 * Docker is unavailable while its daemon does not answer, for example on a machine without Docker, and when
	 * docker-java, which the test runtime supplies, is missing.
	 */
	@Override
	public @Nullable String unavailableReason() {
		try {
			return DockerEngine.unreachable();
		} catch (LinkageError missing) {
			return "docker-java is not on the runtime class path (" + missing.getMessage() + ")";
		}
	}

	@Override
	public @NotNull ExecutionSession open(@NotNull ExecutionContext context, @NotNull ExecutionServices services) {
		DockerEngine docker = new DockerEngine();
		try {
			return new DockerExecutionSession(context, services, docker, settings);
		} catch (RuntimeException failure) {
			try {
				docker.close();
			} catch (RuntimeException cleanup) {
				failure.addSuppressed(cleanup);
			}
			throw failure;
		}
	}
}
