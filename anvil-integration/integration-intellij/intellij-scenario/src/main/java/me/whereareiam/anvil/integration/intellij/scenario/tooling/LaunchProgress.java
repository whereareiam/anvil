package me.whereareiam.anvil.integration.intellij.scenario.tooling;

import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.model.ToolingOutcome;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.ToolingClient;
import me.whereareiam.anvil.integration.intellij.scenario.tooling.type.LaunchState;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * How far one launch has come: its state, which only advances, its first failure, and the results others wait for.
 */
final class LaunchProgress {
	private final @NotNull CompletableFuture<ToolingClient> ready = new CompletableFuture<>();
	private final @NotNull CompletableFuture<List<ScenarioDescriptor>> scenarios = new CompletableFuture<>();
	private final @NotNull CompletableFuture<ToolingOutcome> outcome = new CompletableFuture<>();

	@Getter(AccessLevel.PACKAGE)
	private volatile @NotNull LaunchState state = LaunchState.NEW;

	/**
	 * Returns the first failure, or null while none was recorded.
	 */
	@Getter(AccessLevel.PACKAGE)
	private volatile @Nullable Throwable failure;
	private boolean discoveryAsked;
	private boolean discoveryClaimed;
	private boolean completing;

	@NotNull CompletableFuture<ToolingClient> ready() {
		return ready.copy();
	}

	@NotNull CompletableFuture<List<ScenarioDescriptor>> scenarios() {
		return scenarios.copy();
	}

	@NotNull CompletableFuture<ToolingOutcome> outcome() {
		return outcome.copy();
	}

	/**
	 * Moves a new launch to waiting.
	 *
	 * @throws IllegalStateException if the launch was scheduled before
	 */
	synchronized void schedule() {
		if (state != LaunchState.NEW) throw new IllegalStateException("Tooling launch is already scheduled.");
		state = LaunchState.WAITING;
	}

	/**
	 * Moves on to a later state; an earlier one is ignored.
	 */
	synchronized void advance(@NotNull LaunchState next) {
		if (next.ordinal() > state.ordinal()) state = next;
	}

	/**
	 * Records a failure, or suppresses it on the one recorded first.
	 *
	 * @return whether this failure is the first
	 */
	synchronized boolean record(@NotNull Throwable cause) {
		if (failure != null) {
			if (failure != cause) failure.addSuppressed(cause);
			return false;
		}

		failure = cause;

		return true;
	}

	/**
	 * Marks the scenarios as wanted.
	 *
	 * @return whether the runner is connected, so that they can be requested now
	 */
	synchronized boolean askDiscovery() {
		discoveryAsked = true;

		return ready.isDone() && !ready.isCompletedExceptionally();
	}

	/**
	 * Claims the one discovery request of the launch.
	 *
	 * @return true once, after the scenarios were asked for
	 */
	synchronized boolean claimDiscovery() {
		if (!discoveryAsked || discoveryClaimed) return false;
		discoveryClaimed = true;

		return true;
	}

	void connected(@NotNull ToolingClient client) {
		ready.complete(client);
	}

	void discovered(@NotNull List<ScenarioDescriptor> definitions) {
		scenarios.complete(definitions);
	}

	void discoveryFailed(@NotNull Throwable cause) {
		scenarios.completeExceptionally(cause);
	}

	/**
	 * Fails the results the runner has not delivered.
	 * <p>
	 * The scenarios fail first: whoever waits for the runner may answer its failure by stopping the launch, which
	 * would cancel the scenarios before they receive this cause.
	 */
	void abandon(@NotNull Throwable cause) {
		scenarios.completeExceptionally(cause);
		ready.completeExceptionally(cause);
	}

	/**
	 * Claims the launch's one completion.
	 *
	 * @return true for the first caller
	 */
	synchronized boolean claimCompletion() {
		if (completing) return false;
		completing = true;

		return true;
	}

	void finish(@NotNull ToolingOutcome result) {
		outcome.complete(result);
	}
}
