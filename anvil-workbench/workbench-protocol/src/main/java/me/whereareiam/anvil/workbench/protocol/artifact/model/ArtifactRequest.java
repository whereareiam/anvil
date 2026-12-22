package me.whereareiam.anvil.workbench.protocol.artifact.model;

import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;

/**
 * Requests about artifacts the workbench downloads into its own cache.
 *
 * @param <R> type of the workbench's answer
 */
public sealed interface ArtifactRequest<R extends WorkbenchAnswer> extends WorkbenchRequest<R>
		permits ObtainArtifact, ReadArtifact {
}
