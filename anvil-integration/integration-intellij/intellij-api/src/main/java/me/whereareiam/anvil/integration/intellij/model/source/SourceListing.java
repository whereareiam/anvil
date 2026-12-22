package me.whereareiam.anvil.integration.intellij.model.source;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.integration.intellij.type.source.SourceListingStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Available scenario sources and the current native import state.
 */
@Value
@Builder(toBuilder = true)
public class SourceListing {
	@Singular
	@NotNull List<ScenarioSource> sources;
	@NotNull SourceListingStatus status;
	@NotNull String message;
	@Nullable CompletableFuture<Void> activeSync;
}
