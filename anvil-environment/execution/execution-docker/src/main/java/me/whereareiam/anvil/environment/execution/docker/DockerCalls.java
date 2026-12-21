package me.whereareiam.anvil.environment.execution.docker;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import org.jetbrains.annotations.NotNull;

/**
 * Runs docker-java calls and reports their failures as {@link ProvisioningException}s that name what was attempted.
 *
 * <p>docker-java fails with more than its {@code DockerException}: its transport reports an unreachable or silent
 * daemon as a bare {@code RuntimeException} around the {@code IOException}, its invocations do the same for a response
 * they cannot read, an asynchronous command's wait rethrows its callback's failure, and a malformed Docker host is an
 * {@code IllegalArgumentException}. This is the one place that knows that.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DockerCalls {
	/**
	 * A docker-java call that returns a value and may throw a checked exception of its own, such as the
	 * {@link InterruptedException} of an asynchronous command's wait.
	 *
	 * @param <T> the call's result
	 * @param <X> the checked exception the call throws
	 */
	@FunctionalInterface
	public interface Call<T, X extends Exception> {
		/**
		 * Runs the call.
		 *
		 * @return the call's result
		 * @throws X when the call fails with its own checked exception
		 */
		@NotNull T run() throws X;
	}

	/**
	 * A docker-java call without a result that may throw a checked exception of its own.
	 *
	 * @param <X> the checked exception the call throws
	 */
	@FunctionalInterface
	public interface Command<X extends Exception> {
		/**
		 * Runs the call.
		 *
		 * @throws X when the call fails with its own checked exception
		 */
		void run() throws X;
	}

	/**
	 * Runs a call that returns a value.
	 *
	 * @param attempted what the call does, such as {@code "Could not inspect Docker image x"}
	 * @param call the docker-java call
	 * @param <T> the call's result
	 * @param <X> the checked exception the call throws
	 * @return the call's result
	 * @throws ProvisioningException when the call fails, with docker-java's failure as its cause
	 * @throws X when the call fails with its own checked exception
	 */
	public static <T, X extends Exception> @NotNull T call(@NotNull String attempted, @NotNull Call<T, X> call) throws X {
		try {
			return call.run();
		} catch (RuntimeException failure) {
			throw translated(attempted, failure);
		}
	}

	/**
	 * Runs a call without a result.
	 *
	 * @param attempted what the call does, such as {@code "Could not remove Docker network x"}
	 * @param call the docker-java call
	 * @param <X> the checked exception the call throws
	 * @throws ProvisioningException when the call fails, with docker-java's failure as its cause
	 * @throws X when the call fails with its own checked exception
	 */
	public static <X extends Exception> void run(@NotNull String attempted, @NotNull Command<X> call) throws X {
		try {
			call.run();
		} catch (RuntimeException failure) {
			throw translated(attempted, failure);
		}
	}

	/**
	 * Passes Anvil's own failure through, such as a callback's, and names what was attempted on docker-java's.
	 */
	private static ProvisioningException translated(String attempted, RuntimeException failure) {
		if (failure instanceof ProvisioningException provisioning) return provisioning;

		return new ProvisioningException(attempted, failure);
	}
}
