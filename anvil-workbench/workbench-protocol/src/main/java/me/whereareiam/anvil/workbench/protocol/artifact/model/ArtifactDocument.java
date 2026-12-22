package me.whereareiam.anvil.workbench.protocol.artifact.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

/**
 * A document the workbench read.
 */
@Value
public class ArtifactDocument implements WorkbenchAnswer {
	/**
	 * The document's content.
	 */
	@NotNull String content;
}
