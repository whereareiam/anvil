package me.whereareiam.anvil.integration.intellij.scenario.catalog.source;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.project.Project;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.ScenarioCatalog;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.source.BuildIntegrations;
import me.whereareiam.anvil.integration.intellij.source.model.ScenarioSource;
import me.whereareiam.anvil.integration.intellij.source.model.SourceListing;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/**
 * Inspects the project for scenario sources in the background and selects one of them.
 * <p>
 * Only the latest inspection counts; the result of an outdated one is dropped.
 */
@RequiredArgsConstructor
final class SourceDetection {
	private final @NotNull Project project;
	private final @NotNull Disposable owner;
	private final @NotNull DiscoveryProgress progress;
	private final @NotNull Runnable detected;
	private final @NotNull Runnable failed;
	private long latest;

	/**
	 * Inspects the project unless it is being synced, which ends with an inspection of its own.
	 *
	 * @return whether an inspection started
	 */
	boolean start() {
		if (progress.isClosed() || progress.getSnapshot().getState() == DiscoveryState.SYNCING) return false;

		long request = ++latest;
		progress.update(snapshot -> snapshot.toBuilder().state(DiscoveryState.DETECTING).build());
		progress.changed();

		CompletableFuture.supplyAsync(this::inspect, task -> ApplicationManager.getApplication().executeOnPooledThread(task))
				.whenComplete((result, failure) -> progress.onEventThread(() -> completed(request, result, failure)));

		return true;
	}

	/**
	 * Drops the result of a running inspection.
	 */
	void outdate() {
		latest++;
	}

	private @NotNull Result inspect() {
		BuildIntegrations sources = project.getService(BuildIntegrations.class);
		SourceListing listing = ReadAction.nonBlocking(sources::discover)
				.expireWith(owner)
				.executeSynchronously();

		return new Result(listing, sources.canSync());
	}

	private void completed(long request, @Nullable Result result, @Nullable Throwable failure) {
		if (request != latest) return;

		progress.update(snapshot -> snapshot.toBuilder().state(DiscoveryState.IDLE).build());
		if (failure != null) {
			progress.update(snapshot -> snapshot.toBuilder().failure(failure.getMessage()).build());
			failed.run();
			progress.changed();
			return;
		}

		progress.update(snapshot -> snapshot.toBuilder()
				.listing(result.listing())
				.selectedSource(select(result.listing()))
				.canSync(result.canSync())
				.build());
		progress.changed();
		detected.run();
	}

	/**
	 * Keeps the selected source, or else the one the catalog shows, while the project still has it.
	 */
	private @Nullable ScenarioSource select(@NotNull SourceListing listing) {
		ScenarioSource previous = progress.getSnapshot().getSelectedSource();
		if (previous == null) previous = ScenarioCatalog.getInstance(project).snapshot().getSource();

		String preferred = previous == null ? null : previous.getId();

		return listing.getSources().stream()
				.filter(source -> source.getId().equals(preferred)).findFirst()
				.orElse(listing.getSources().isEmpty() ? null : listing.getSources().getFirst());
	}

	private record Result(@NotNull SourceListing listing, boolean canSync) {}
}
