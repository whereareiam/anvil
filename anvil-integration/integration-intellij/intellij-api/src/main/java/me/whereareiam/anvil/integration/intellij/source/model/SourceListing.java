package me.whereareiam.anvil.integration.intellij.source.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.integration.intellij.source.type.SourceListingStatus;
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
