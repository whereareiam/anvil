package me.whereareiam.anvil.integration.intellij.scenario.catalog.source;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.project.Project;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.integration.intellij.scenario.ChangeListeners;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.model.SourceSnapshot;
import me.whereareiam.anvil.integration.intellij.scenario.catalog.source.type.DiscoveryState;
import me.whereareiam.anvil.integration.intellij.source.model.SourceListing;
import me.whereareiam.anvil.integration.intellij.source.type.SourceListingStatus;
import org.jetbrains.annotations.NotNull;

import java.util.function.UnaryOperator;

/**
 * What source discovery has found so far, and who is told when it changes.
 */
@RequiredArgsConstructor
final class DiscoveryProgress {
	private final @NotNull Project project;
	private final @NotNull ChangeListeners listeners = new ChangeListeners();

	// Written only on the IDE event thread; background readers observe complete snapshots.
	@Getter(AccessLevel.PACKAGE)
	private volatile @NotNull SourceSnapshot snapshot = SourceSnapshot.builder()
			.listing(SourceListing.builder()
					.status(SourceListingStatus.UNSUPPORTED)
					.message("Open an Anvil-enabled project to discover its scenarios.")
					.build())
			.state(DiscoveryState.IDLE)
			.build();

	@Getter(AccessLevel.PACKAGE)
	private volatile boolean closed;

	/**
	 * Replaces the snapshot; listeners hear of it with the next {@link #changed()}.
	 */
	void update(@NotNull UnaryOperator<SourceSnapshot> change) {
		snapshot = change.apply(snapshot);
	}

	void changed() {
		onEventThread(listeners::notifyNow);
	}

	void subscribe(@NotNull Runnable listener, @NotNull Disposable owner) {
		listeners.add(listener, owner);
	}

	/**
	 * Runs an action later on the IDE event thread, unless discovery or the project has closed by then.
	 */
	void onEventThread(@NotNull Runnable action) {
		ApplicationManager.getApplication().invokeLater(() -> {
			if (!closed && !project.isDisposed()) action.run();
		}, ModalityState.any());
	}

	void close() {
		closed = true;
		listeners.clear();
	}
}
