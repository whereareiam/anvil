package me.whereareiam.anvil.integration.intellij.scenario.catalog.source;

import com.intellij.util.ExceptionUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.integration.intellij.exception.ProjectSyncException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;

/**
 * Reads how a project sync failed as something the catalog can show: one readable line and the details behind it.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class SyncFailureReader {
	private static final String UNKNOWN =
			"The IDE could not finish syncing this project. View sync details for the reported problems.";
	private static final Pattern CLASS_NAME = Pattern.compile("(?:[A-Za-z_$][\\w$]*\\.)+[A-Za-z_$][\\w$]*");

	/**
	 * Keeps the description a build integration gave, and describes any other failure by its message and stack trace.
	 */
	static @NotNull ProjectSyncException read(@NotNull Throwable failure) {
		Throwable reported = reported(failure);
		String summary = summary(reported.getMessage());
		if (!(reported instanceof ProjectSyncException described))
			return new ProjectSyncException(summary, ExceptionUtil.getThrowableText(reported), reported);
		if (summary.equals(described.getMessage())) return described;

		return new ProjectSyncException(summary, described.getDetails(), described.getCause());
	}

	private static @NotNull Throwable reported(@NotNull Throwable failure) {
		Throwable current = failure;
		while ((current instanceof CompletionException || current instanceof ExecutionException) && current.getCause() != null)
			current = current.getCause();

		return current;
	}

	/**
	 * The first line of the message without the exception's class name, which tells a reader nothing.
	 */
	private static @NotNull String summary(@Nullable String message) {
		if (message == null) return UNKNOWN;

		String text = message.strip().lines().findFirst().orElse("");
		int separator = text.indexOf(':');
		String prefix = separator < 0 ? text : text.substring(0, separator);
		if (CLASS_NAME.matcher(prefix).matches()) text = separator < 0 ? "" : text.substring(separator + 1).strip();

		return text.isEmpty() ? UNKNOWN : text;
	}
}
