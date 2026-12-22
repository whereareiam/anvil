package me.whereareiam.anvil.integration.intellij.gradle.sync;

import com.intellij.build.events.MessageEvent;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.externalSystem.importing.ImportSpec;
import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTask;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskId;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationEvent;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskNotificationListener;
import com.intellij.openapi.externalSystem.model.task.ExternalSystemTaskType;
import com.intellij.openapi.externalSystem.model.task.event.ExternalSystemBuildEvent;
import com.intellij.openapi.externalSystem.service.internal.ExternalSystemProcessingManager;
import com.intellij.openapi.externalSystem.service.notification.ExternalSystemProgressNotificationManager;
import com.intellij.openapi.externalSystem.service.project.manage.ProjectDataImportListener;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.plugins.gradle.util.GradleConstants;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * One sync of a linked Gradle project: joins the one the IDE is already running, or requests a new one.
 * <p>
 * It listens to the IDE until the sync has ended and passes what concerns this project to its {@link SyncOutcome}.
 */
final class SyncOperation implements ProjectDataImportListener, ExternalSystemTaskNotificationListener {
	private final @NotNull Project project;
	private final @NotNull String linkedPath;
	private final @Nullable BiConsumer<String, ImportSpec> importer;
	private final @NotNull SyncOutcome outcome;
	private final @NotNull Disposable lifetime = Disposer.newDisposable("Anvil project sync");

	private volatile @Nullable ExternalSystemTaskId task;

	SyncOperation(
			@NotNull Project project,
			@NotNull String linkedPath,
			@Nullable BiConsumer<String, ImportSpec> importer
	) {
		this.project = project;
		this.linkedPath = linkedPath;
		this.importer = importer;

		outcome = new SyncOutcome(linkedPath);
	}

	/**
	 * Starts listening and joins or requests the sync.
	 *
	 * @return the sync's end, or null when none is running and there is no importer to request one
	 */
	@Nullable CompletableFuture<Void> start() {
		CompletableFuture<Void> result = outcome.getResult();
		listen(result);

		try {
			if (result.isDone()) return result;

			ExternalSystemTask active = activeTask();
			if (active != null || outcome.isReported()) {
				if (active != null) task = active.getId();
				outcome.follow();
				return result;
			}

			if (importer == null) {
				Disposer.dispose(lifetime);
				return null;
			}

			requestImport(importer);
		} catch (RuntimeException failure) {
			result.completeExceptionally(failure);
		}

		return result;
	}

	private void listen(@NotNull CompletableFuture<Void> result) {
		Disposer.register(project, lifetime);
		Disposer.register(lifetime, () -> outcome.cancel("Project sync stopped."));
		result.whenComplete((ignored, failure) -> Disposer.dispose(lifetime));

		project.getMessageBus().connect(lifetime).subscribe(ProjectDataImportListener.TOPIC, this);
		ExternalSystemProgressNotificationManager.getInstance().addNotificationListener(this, lifetime);
	}

	private void requestImport(@NotNull BiConsumer<String, ImportSpec> importer) {
		ImportSpec specification = new ImportSpecBuilder(project, GradleConstants.SYSTEM_ID)
				.withCallback(outcome)
				.build();

		if (!outcome.getResult().isDone()) importer.accept(linkedPath, specification);
	}

	@Override
	public void onImportFinished(@Nullable String projectPath) {
		if (matchesPath(projectPath)) outcome.importFinished();
	}

	@Override
	public void onImportFailed(@Nullable String projectPath, @NotNull Throwable failure) {
		if (matchesPath(projectPath)) outcome.importFailed(failure);
	}

	@Override
	public void onStart(@NotNull String projectPath, @NotNull ExternalSystemTaskId id) {
		if (matches(projectPath, id)) task = id;
	}

	@Override
	public void onStatusChange(@NotNull ExternalSystemTaskNotificationEvent event) {
		if (event.getId().equals(task)
				&& event instanceof ExternalSystemBuildEvent build
				&& build.getBuildEvent() instanceof MessageEvent message) outcome.buildMessage(message);
	}

	@Override
	public void onFailure(
			@NotNull String projectPath,
			@NotNull ExternalSystemTaskId id,
			@NotNull Exception failure
	) {
		if (matches(projectPath, id)) outcome.taskFailed(failure);
	}

	@Override
	public void onCancel(@NotNull String projectPath, @NotNull ExternalSystemTaskId id) {
		if (matches(projectPath, id)) outcome.cancel("Project sync was cancelled.");
	}

	private @Nullable ExternalSystemTask activeTask() {
		ExternalSystemTask active = ExternalSystemProcessingManager.getInstance()
				.findTask(ExternalSystemTaskType.RESOLVE_PROJECT, GradleConstants.SYSTEM_ID, linkedPath);
		if (active == null || active.getState().isStopped()) return null;

		return isOfProject(active.getId()) ? active : null;
	}

	private boolean matches(@NotNull String projectPath, @NotNull ExternalSystemTaskId id) {
		return id.getType() == ExternalSystemTaskType.RESOLVE_PROJECT
				&& GradleConstants.SYSTEM_ID.equals(id.getProjectSystemId())
				&& isOfProject(id)
				&& matchesPath(projectPath);
	}

	private boolean isOfProject(@NotNull ExternalSystemTaskId id) {
		return ExternalSystemTaskId.getProjectId(project).equals(id.getIdeProjectId());
	}

	private boolean matchesPath(@Nullable String projectPath) {
		return projectPath != null && Path.of(projectPath).normalize().equals(Path.of(linkedPath).normalize());
	}
}
