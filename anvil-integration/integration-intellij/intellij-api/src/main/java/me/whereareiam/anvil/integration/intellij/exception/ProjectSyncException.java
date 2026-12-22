package me.whereareiam.anvil.integration.intellij.exception;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A failed project sync as its build integration describes it: a summary to show and the details behind it.
 */
@Getter
public final class ProjectSyncException extends RuntimeException {
	private final @NotNull String details;

	/**
	 * Describes a failed sync.
	 *
	 * @param summary what went wrong in one sentence, or {@code null} when the build reported nothing readable
	 * @param details everything known about the failure
	 * @param cause   failure the build tool reported, if any
	 */
	public ProjectSyncException(
			@Nullable String summary,
			@NotNull String details,
			@Nullable Throwable cause
	) {
		super(summary, cause);
		this.details = details;
	}
}
