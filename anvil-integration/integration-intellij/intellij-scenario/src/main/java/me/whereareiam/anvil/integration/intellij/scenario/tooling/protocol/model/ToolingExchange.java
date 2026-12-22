package me.whereareiam.anvil.integration.intellij.scenario.tooling.protocol.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

/**
 * One request to the runner, which tells whether it was sent apart from what came back.
 */
@Value
public class ToolingExchange<T> {
	/**
	 * Whether the request was written to the runner, without waiting for its answer.
	 */
	@NotNull CompletableFuture<Boolean> submitted;

	/**
	 * What the runner answered, or why there is no answer.
	 */
	@NotNull CompletableFuture<T> result;
}
