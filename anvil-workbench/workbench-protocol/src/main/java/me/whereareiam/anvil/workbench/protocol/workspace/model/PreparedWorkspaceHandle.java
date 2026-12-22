package me.whereareiam.anvil.workbench.protocol.workspace.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * A workspace the workbench prepared.
 */
@Value
public class PreparedWorkspaceHandle implements WorkbenchAnswer {
	/**
	 * Handle the engine finishes it by.
	 */
	@NotNull String handle;

	/**
	 * The workspace on the workbench.
	 */
	@NotNull Path workspace;
}
