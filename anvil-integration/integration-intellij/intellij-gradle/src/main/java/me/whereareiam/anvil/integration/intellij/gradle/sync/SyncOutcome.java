package me.whereareiam.anvil.integration.intellij.gradle.sync;

import com.intellij.build.events.MessageEvent;
import com.intellij.openapi.externalSystem.model.DataNode;
import com.intellij.openapi.externalSystem.model.project.ProjectData;
import com.intellij.openapi.externalSystem.service.project.ExternalProjectRefreshCallback;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

/**
 * What the IDE has reported about one project sync, and how the sync ended.
 * <p>
 * A sync requested here ends with its refresh callback. A sync that was already running has none, so once it is
 * {@linkplain #follow() followed}, its import or its failure ends it, including one reported before that.
 */
@RequiredArgsConstructor
final class SyncOutcome implements ExternalProjectRefreshCallback {
	private final @NotNull String linkedPath;
	private final @NotNull SyncFailureBuilder failures = new SyncFailureBuilder();
	@Getter
	private final @NotNull CompletableFuture<Void> result = new CompletableFuture<>();

	private volatile boolean followed;
	private volatile boolean imported;
	private volatile @Nullable Throwable taskFailure;

	/**
	 * Tells whether the IDE has already reported an import or a failed task.
	 */
	boolean isReported() {
		return imported || taskFailure != null;
	}

	void follow() {
		followed = true;

		Throwable failure = taskFailure;
		if (failure != null) {
			fail(failure);
			return;
		}

		if (imported) result.complete(null);
	}

	void importFinished() {
		imported = true;
		if (followed) result.complete(null);
	}

	void importFailed(@NotNull Throwable failure) {
		fail(failure);
	}

	void taskFailed(@NotNull Throwable failure) {
		taskFailure = failure;
		if (followed) fail(failure);
	}

	/**
	 * Keeps a message of the build, which may explain a later failure.
	 */
	void buildMessage(@NotNull MessageEvent message) {
		failures.add(message);
	}

	void cancel(@NotNull String reason) {
		result.completeExceptionally(new CancellationException(reason));
	}

	private void fail(@NotNull Throwable failure) {
		result.completeExceptionally(failures.build(linkedPath, failure.getMessage(), null, failure));
	}

	@Override
	public void onSuccess(@Nullable DataNode<ProjectData> data) {
		result.complete(null);
	}

	@Override
	public void onFailure(@NotNull String message, @Nullable String details) {
		result.completeExceptionally(failures.build(linkedPath, message, details, taskFailure));
	}
}
