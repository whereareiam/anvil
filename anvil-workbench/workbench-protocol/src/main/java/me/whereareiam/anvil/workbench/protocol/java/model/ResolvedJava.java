package me.whereareiam.anvil.workbench.protocol.java.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * The executable of a resolved Java installation.
 */
@Value
public class ResolvedJava implements WorkbenchAnswer {
	/**
	 * Executable on the workbench.
	 */
	@NotNull Path executable;
}
