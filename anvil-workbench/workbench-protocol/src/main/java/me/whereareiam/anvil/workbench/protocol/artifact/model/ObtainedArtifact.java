package me.whereareiam.anvil.workbench.protocol.artifact.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * Where the workbench keeps an artifact it obtained.
 */
@Value
public class ObtainedArtifact implements WorkbenchAnswer {
	/**
	 * Path on the workbench.
	 */
	@NotNull Path path;
}
