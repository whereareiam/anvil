package me.whereareiam.anvil.environment.provisioning.artifact;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * A server's request to come back later: {@code 429 Too Many Requests}, or {@code 503 Service Unavailable} that names a
 * time.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class WaitRequest {
	private static final int TOO_MANY_REQUESTS = 429;
	private static final int SERVICE_UNAVAILABLE = 503;
	/** The attempts one download gets; with the pauses below, about a minute without a time from the server. */
	private static final int ATTEMPTS = 5;
	private static final Duration FIRST_PAUSE = Duration.ofSeconds(4);
	/** The longest time a server may ask for; a run that waited longer would look like it hangs. */
	private static final Duration LONGEST_PAUSE = Duration.ofMinutes(2);

	private final @Nullable Duration named;

	/**
	 * Reads the request out of a response.
	 *
	 * @param response the response
	 * @return the request, or empty when the response is another failure
	 */
	static @NotNull Optional<WaitRequest> of(@NotNull HttpResponse<?> response) {
		Duration named = response.headers().firstValue("Retry-After")
				.filter(value -> value.matches("\\d{1,9}"))
				.map(value -> Duration.ofSeconds(Long.parseLong(value)))
				.orElse(null);
		boolean waits = response.statusCode() == TOO_MANY_REQUESTS
				|| response.statusCode() == SERVICE_UNAVAILABLE && named != null;

		return waits ? Optional.of(new WaitRequest(named)) : Optional.empty();
	}

	/**
	 * Returns how long to wait after a refused attempt: the time the server named, else one that doubles each time.
	 *
	 * @param attempt the refused attempt, counted from 1
	 * @return the pause, or empty when the download gives up
	 */
	@NotNull Optional<Duration> pause(int attempt) {
		if (attempt >= ATTEMPTS) return Optional.empty();

		Duration pause = named == null ? FIRST_PAUSE.multipliedBy(1L << (attempt - 1)) : named;

		return pause.compareTo(LONGEST_PAUSE) > 0 ? Optional.empty() : Optional.of(pause);
	}
}
