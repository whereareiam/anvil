package me.whereareiam.anvil.workbench.protocol.model.message;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.type.WireFailure;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A failure on the workbench, as the engine recreates it.
 */
@Value
public class Failure {
	/**
	 * Kind of failure.
	 */
	@NotNull WireFailure kind;

	/**
	 * Its message.
	 */
	@NotNull String message;

	/**
	 * Missing file, for that kind.
	 */
	@Nullable String file;

	/**
	 * Failed process, for that kind.
	 */
	@Nullable String processName;

	/**
	 * Refused scenario, for that kind.
	 */
	@Nullable String scenarioName;

	/**
	 * Refusing workbench, for that kind.
	 */
	@Nullable String workbenchName;

	/**
	 * Unmet requirements, for that kind.
	 */
	@NotNull List<String> unmet;

	/**
	 * Creates a failure.
	 *
	 * @param kind          kind of failure
	 * @param message       its message
	 * @param file          missing file, for that kind
	 * @param processName   failed process, for that kind
	 * @param scenarioName  refused scenario, for that kind
	 * @param workbenchName refusing workbench, for that kind
	 * @param unmet         unmet requirements, for that kind, else empty; the failure keeps a copy
	 */
	@Builder
	private Failure(
			@NotNull WireFailure kind,
			@NotNull String message,
			@Nullable String file,
			@Nullable String processName,
			@Nullable String scenarioName,
			@Nullable String workbenchName,
			List<String> unmet
	) {
		this.kind = kind;
		this.message = message;

		this.file = file;
		this.processName = processName;
		this.scenarioName = scenarioName;
		this.workbenchName = workbenchName;
		this.unmet = List.copyOf(unmet);
	}

	/**
	 * Builds a failure; its unmet requirements stay empty unless it is given them.
	 */
	public static final class FailureBuilder {
		private @NotNull List<String> unmet = List.of();
	}
}
