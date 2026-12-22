package me.whereareiam.anvil.integration.intellij.scenario.catalog.source;

import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.project.Project;
import com.intellij.util.concurrency.annotations.RequiresEdt;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.ScenarioCatalog;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.model.SourceSnapshot;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentLifecycle;
import me.whereareiam.anvil.integration.intellij.scenario.settings.ScenarioSettings;
import me.whereareiam.anvil.integration.intellij.source.BuildIntegrations;
import me.whereareiam.anvil.integration.intellij.type.source.ProjectChange;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

/**
 * Which source the catalog shows, and when it loads: the door to detection, source selection, native sync, and loading.
 * <p>
 * Commands and workflow transitions run on the IDE event thread; immutable snapshots support background
 * readers. Once initialized, discovery observes the project independently of open views. {@link SourceDetection}
 * inspects the project, {@link ProjectSync} imports it and {@link CatalogLoading} loads the selected source; this class
 * only decides which of them comes next.
 */
@Service(Service.Level.PROJECT)
public final class SourceDiscovery implements Disposable {
	private final @NotNull Project project;
	private final @NotNull DiscoveryProgress progress;
	private final @NotNull CatalogLoading loading;
	private final @NotNull SourceDetection detection;
	private final @NotNull ProjectSync sync;
	private boolean initialized;

	public SourceDiscovery(@NotNull Project project) {
		this.project = project;
		progress = new DiscoveryProgress(project);
		loading = new CatalogLoading(project, progress);
		detection = new SourceDetection(project, this, progress, this::detected, loading::cancelRequest);
		sync = new ProjectSync(project, progress, loading, detection::start);
	}

	/**
	 * Returns the discovery of the given project.
	 */
	public static @NotNull SourceDiscovery getInstance(@NotNull Project project) {
		return project.getService(SourceDiscovery.class);
	}

	/**
	 * Starts project observation once and discovers the initial source selection.
	 */
	@RequiresEdt
	public void initialize() {
		requireEventThread();
		if (initialized || progress.isClosed()) return;

		initialized = true;
		project.getService(BuildIntegrations.class).subscribe(this::projectChanged, this);
		ScenarioSettings.getInstance().subscribe(loading::preferencesChanged, this);
		ScenarioCatalog.getInstance(project).subscribe(loading::loadWhenReady, this);
		EnvironmentLifecycle.getInstance(project).subscribe(loading::loadWhenReady, this);

		detection.start();
	}

	/**
	 * Rediscovers imported sources and loads the selected source's scenarios.
	 */
	@RequiresEdt
	public void refresh() {
		requireEventThread();
		if (detection.start()) loading.request();
	}

	/**
	 * Requests native project sync; an import already in progress is observed rather than repeated.
	 */
	@RequiresEdt
	public void sync() {
		requireEventThread();
		if (!sync.isPossible()) return;

		loading.request();
		detection.outdate();
		sync.start(null);
	}

	/**
	 * Selects a discovered source and loads its scenarios when no environment is running.
	 */
	@RequiresEdt
	public void select(@NotNull ScenarioSource source) {
		requireEventThread();
		if (progress.isClosed() || EnvironmentLifecycle.getInstance(project).hasActiveSession()) return;

		progress.update(snapshot -> snapshot.toBuilder().selectedSource(source).build());
		progress.changed();
		loading.sourceSelected();
	}

	/**
	 * Returns the latest selection and operation state; safe to read from any thread.
	 */
	public @NotNull SourceSnapshot snapshot() {
		return progress.getSnapshot();
	}

	/**
	 * Calls the listener on the IDE event thread after each change, until the owner is disposed.
	 */
	public void subscribe(@NotNull Runnable listener, @NotNull Disposable owner) {
		progress.subscribe(listener, owner);
	}

	private static void requireEventThread() {
		if (!ApplicationManager.getApplication().isDispatchThread())
			throw new IllegalStateException("Scenario discovery commands must run on the IDE event thread.");
	}

	private void projectChanged(@NotNull ProjectChange change) {
		if (change == ProjectChange.IMPORTED) {
			if (progress.getSnapshot().getState() != DiscoveryState.SYNCING)
				progress.update(snapshot -> snapshot.toBuilder().syncFailure(null).build());

			loading.importSucceeded();
		}

		if (change == ProjectChange.IMPORT_FAILED) loading.importFailed();

		detection.start();
	}

	private void detected() {
		loading.sourcesDetected();
		sync.observeImport();
		if (!TrustedProjects.isProjectTrusted(project)) return;

		if (!sync.isDue()) {
			loading.loadUnseen();
			return;
		}

		CompletableFuture<Void> running = progress.getSnapshot().getListing().getActiveSync();
		if (running == null) loading.request();
		detection.outdate();
		sync.start(running);
	}

	@Override
	public void dispose() {
		progress.close();
	}
}
