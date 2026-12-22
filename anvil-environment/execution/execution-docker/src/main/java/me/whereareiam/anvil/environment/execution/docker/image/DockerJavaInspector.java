package me.whereareiam.anvil.environment.execution.docker.image;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.model.Frame;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.execution.docker.CleanupFailures;
import me.whereareiam.anvil.environment.execution.docker.DockerCalls;
import me.whereareiam.anvil.environment.execution.docker.model.Container;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Reads the JVM properties from an ephemeral container created from an image.
 */
@RequiredArgsConstructor
final class DockerJavaInspector {
	private static final Duration EXIT_TIMEOUT = Duration.ofMinutes(5);

	private final @NotNull DockerClient client;

	String probe(String image) {
		String attempted = "Could not inspect Java in Docker image " + image;
		String containerId = DockerCalls.call(attempted, () -> client.createContainerCmd(image)
				.withEntrypoint("java")
				.withCmd("-XshowSettings:properties", "-version")
				.exec()
				.getId());
		Container container = new Container(client, containerId);

		try {
			String properties = CleanupFailures.undoing(container::remove, () -> read(container, attempted));
			container.remove();

			return properties;
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted inspecting Java in Docker image " + image, interrupted);
		}
	}

	private String read(Container container, String attempted) throws InterruptedException {
		container.start();
		container.awaitExit(EXIT_TIMEOUT);

		ByteArrayOutputStream output = new ByteArrayOutputStream();
		ResultCallback.Adapter<Frame> callback = new ResultCallback.Adapter<>() {
			@Override
			public void onNext(Frame frame) {
				output.writeBytes(frame.getPayload());
			}
		};
		boolean completed = DockerCalls.call(attempted, () -> client.logContainerCmd(container.id())
				.withStdOut(true)
				.withStdErr(true)
				.withFollowStream(true)
				.exec(callback)
				.awaitCompletion(5, TimeUnit.SECONDS));
		if (!completed) throw new ProvisioningException("Timed out reading Docker Java properties");

		return output.toString(StandardCharsets.UTF_8);
	}
}
