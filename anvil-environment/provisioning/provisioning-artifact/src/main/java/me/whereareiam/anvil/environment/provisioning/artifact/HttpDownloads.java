package me.whereareiam.anvil.environment.provisioning.artifact;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Semaphore;

/**
 * The HTTP transport of a machine's downloads and its one limit on simultaneous transfers. Every
 * {@link HttpArtifactAcquirer} of the machine borrows it, so the limit holds for all of them together, whatever
 * policy each follows.
 */
public final class HttpDownloads implements AutoCloseable {
	private final @NotNull HttpClient client;
	private final @NotNull Semaphore transfers;

	/**
	 * Opens the transport.
	 *
	 * @param parallelism maximum simultaneous HTTP transfers
	 * @throws IllegalArgumentException if parallelism is not positive
	 */
	public HttpDownloads(int parallelism) {
		if (parallelism < 1) throw new IllegalArgumentException("Download parallelism must be positive");

		transfers = new Semaphore(parallelism);
		client = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NORMAL)
				.connectTimeout(Duration.ofSeconds(30))
				.build();
	}

	/**
	 * Downloads a resource into a file, waiting for a free transfer first. A server that asks to wait, such as with
	 * {@code 429 Too Many Requests}, is asked again after that time, within the limits of {@link WaitRequest}; the
	 * transfer stays taken meanwhile, so fewer requests reach the server.
	 *
	 * @param uri resource to download
	 * @param target file its content replaces
	 * @throws IOException when the transfer or writing the file fails
	 * @throws ProvisioningException when the server answers with a failure, still asks to wait after the last attempt,
	 * or the thread is interrupted
	 */
	void download(@NotNull URI uri, @NotNull Path target) throws IOException {
		try {
			transfers.acquire();
			try {
				Optional<Duration> pause = transfer(uri, target, 1);
				for (int attempt = 2; pause.isPresent(); attempt++) {
					Thread.sleep(pause.get());
					pause = transfer(uri, target, attempt);
				}
			} finally {
				transfers.release();
			}
		} catch (InterruptedException failure) {
			Thread.currentThread().interrupt();
			throw new ProvisioningException("Interrupted downloading " + uri, failure);
		}
	}

	/**
	 * Asks for the resource once.
	 *
	 * @return how long to wait before the next attempt, or empty once the file holds the resource
	 */
	private Optional<Duration> transfer(URI uri, Path target, int attempt) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(5)).GET().build();
		HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
		try (InputStream body = response.body()) {
			if (response.statusCode() >= 200 && response.statusCode() < 300) {
				Files.copy(body, target, StandardCopyOption.REPLACE_EXISTING);
				return Optional.empty();
			}
		}

		Optional<Duration> pause = WaitRequest.of(response).flatMap(asked -> asked.pause(attempt));
		if (pause.isEmpty()) throw new ProvisioningException("Download failed with HTTP " + response.statusCode() + ": " + uri);

		return pause;
	}

	/**
	 * Releases the transport after every transfer has finished.
	 */
	@Override
	public void close() {
		client.close();
	}
}
