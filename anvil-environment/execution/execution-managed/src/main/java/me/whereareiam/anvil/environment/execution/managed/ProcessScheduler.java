package me.whereareiam.anvil.environment.execution.managed;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.Consumer;

/**
 * Bounds independent preparation and startup work, stops queued work after failure, and settles every active owner.
 */
public final class ProcessScheduler {
	private final int parallelism;
	private final int memoryBudget;

	/**
	 * Creates limits for one preparation or bulk-start operation.
	 *
	 * @param parallelism maximum independent operations running concurrently
	 * @param memoryBudget declared heap allowance for concurrent starts, in MiB
	 * @throws IllegalArgumentException when either limit is nonpositive
	 */
	public ProcessScheduler(int parallelism, int memoryBudget) {
		if (parallelism < 1 || memoryBudget < 1) throw new IllegalArgumentException("Process scheduling limits must be positive");
		this.parallelism = parallelism;
		this.memoryBudget = memoryBudget;
	}

	/**
	 * Runs independent operations with bounded concurrency and settles in-flight work on failure.
	 *
	 * @param inputs work items for this operation
	 * @param action operation applied to each item
	 * @param <T> work item type
	 */
	public <T> void run(@NotNull Collection<T> inputs, @NotNull Consumer<T> action) {
		FirstFailure failure = new FirstFailure();
		try (var executor = Executors.newFixedThreadPool(parallelism)) {
			var tasks = inputs.stream().map(input -> executor.submit(() -> {
				if (failure.happened()) return;

				failure.attempt(() -> action.accept(input));
			})).toList();

			await(executor, tasks);
		}

		failure.rethrow();
	}

	/**
	 * Runs an action on every item at once, each on a thread of its own, and waits for all of them, so one slow item
	 * does not delay the others. Unlike {@link #run(Collection, Consumer)}, a failure skips no other item: each one's
	 * failure is kept.
	 *
	 * @param items    the items, all of which the action is attempted on
	 * @param action   the action applied to each item
	 * @param failures keeps every item's failure
	 * @param <T>      item type
	 */
	static <T> void together(@NotNull List<T> items, @NotNull Consumer<T> action, @NotNull FirstFailure failures) {
		if (items.size() < 2) {
			items.forEach(item -> failures.attempt(() -> action.accept(item)));
			return;
		}

		try (ExecutorService executor = Executors.newFixedThreadPool(items.size())) {
			for (T item : items)
				executor.execute(() -> failures.attempt(() -> action.accept(item)));
		}
	}

	private static void await(ExecutorService executor, List<? extends Future<?>> tasks) {
		try {
			for (var task : tasks) task.get();
		} catch (InterruptedException interrupted) {
			executor.shutdownNow();
			Thread.currentThread().interrupt();

			throw new ProvisioningException("Interrupted during scenario preparation", interrupted);
		} catch (ExecutionException unexpected) {
			throw new ProvisioningException("Scenario preparation failed", unexpected.getCause());
		}
	}

	/**
	 * Starts processes within the concurrency and declared heap allowances.
	 * A process larger than the heap allowance starts alone; its permits are released on readiness
	 * or failure, so this does not constrain the total memory of running processes.
	 *
	 * @param inputs processes in one startup dependency layer
	 * @param action starts a process and waits for readiness
	 */
	public void start(@NotNull Collection<ProcessSpec> inputs, @NotNull Consumer<ProcessSpec> action) {
		Semaphore memory = new Semaphore(memoryBudget, true);
		run(inputs, process -> {
			int permits = Math.min(memoryBudget, process.memoryMegabytes());
			try {
				memory.acquire(permits);
				try {
					action.accept(process);
				} finally {
					memory.release(permits);
				}
			} catch (InterruptedException failure) {
				Thread.currentThread().interrupt();
				throw new ProvisioningException("Interrupted waiting for startup capacity", failure);
			}
		});
	}
}
