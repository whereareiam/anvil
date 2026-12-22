package me.whereareiam.anvil.tooling.api.action.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Explicit action invocation against one environment and target.
 */
@Value
@Builder(toBuilder = true)
@Jacksonized
public class ActionRequest {
	/**
	 * Environment identity; stale requests are rejected.
	 */
	@NotNull
	String sessionId;

	/**
	 * Registered action identifier.
	 */
	@NotNull
	String actionId;

	/**
	 * Target selected by the caller.
	 */
	@NotNull
	ActionTarget target;

	/**
	 * Scalar argument values keyed by declared input name.
	 */
	@NotNull
	@Singular("argument")
	Map<String, String> arguments;
}
