package me.whereareiam.anvil.integration.intellij.scenario.catalog.view;

import com.intellij.ide.trustedProjects.TrustedProjects;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import lombok.AccessLevel;
import lombok.Getter;
import me.whereareiam.anvil.integration.intellij.model.source.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.ScenarioCatalog;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.SourceDiscovery;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentLifecycle;
import me.whereareiam.anvil.integration.intellij.scenario.environment.EnvironmentSession;
import me.whereareiam.anvil.integration.intellij.scenario.settings.ScenarioSettings;
import me.whereareiam.anvil.tooling.api.model.scenario.ScenarioDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Fills the catalog screen with the sources and scenarios. {@link CatalogMessage} chooses what replaces them while there
 * are none, and {@link CatalogDetails} shows the selection. Commands are registered actions, not this controller's.
 */
final class CatalogController implements Disposable {
	private final @NotNull Project project;
	private final @NotNull CatalogPanel view;
	private final @NotNull SourceDiscovery discovery;
	private final @NotNull ScenarioCatalog catalog;
	private final @NotNull EnvironmentLifecycle environments;
	private final @NotNull CatalogMessage message;
	@Getter(AccessLevel.PACKAGE)
	private final @NotNull CatalogDetails details;
	private boolean disposed;

	CatalogController(@NotNull Project project, @NotNull CatalogPanel view) {
		this.project = project;
		this.view = view;

		discovery = SourceDiscovery.getInstance(project);
		catalog = ScenarioCatalog.getInstance(project);
		environments = EnvironmentLifecycle.getInstance(project);
		message = new CatalogMessage(project, view, discovery, catalog);
		details = new CatalogDetails(project, view, discovery);
	}

	void initialize() {
		Disposer.register(this, details);
		ScenarioSettings.getInstance().subscribe(this::settingsChanged, this);
		discovery.subscribe(this::update, this);
		catalog.subscribe(this::update, this);
		environments.subscribe(this::update, this);

		settingsChanged();
		discovery.initialize();
		update();
	}

	@Nullable ScenarioSource selectedSource() {
		return discovery.snapshot().getSelectedSource();
	}

	@Nullable EnvironmentSession activeSession() {
		return environments.getActiveSession();
	}

	void select(@NotNull ScenarioSource source) {
		if (!disposed) discovery.select(source);
	}

	private void settingsChanged() {
		if (!disposed) view.setAutoExpand(ScenarioSettings.getInstance().getValues().isExpandScenarios());
	}

	/**
	 * Returns the catalog when its latest load belongs to the selected source.
	 */
	private @Nullable ScenarioCatalog.Snapshot selectedCatalog() {
		ScenarioSource selected = selectedSource();
		ScenarioCatalog.Snapshot current = catalog.snapshot();
		return selected != null && current.isFor(selected) ? current : null;
	}

	private void update() {
		if (disposed) return;

		var state = discovery.snapshot();
		ScenarioCatalog.Snapshot loaded = selectedCatalog();
		List<ScenarioDescriptor> available = loaded == null ? List.of() : loaded.getScenarios();
		boolean loading = loaded != null && loaded.getState() == ScenarioCatalog.State.LOADING;

		view.renderSources(state.getListing().getSources(), state.getSelectedSource(),
				TrustedProjects.isProjectTrusted(project) && state.getState() != DiscoveryState.SYNCING
						&& !loading && !environments.hasActiveSession());
		view.applyCatalog(available);
		details.follow(environments.getActiveSession());
		message.show(available.isEmpty(), loaded);
		view.updateActions();
	}

	@Override
	public void dispose() {
		disposed = true;
	}
}
