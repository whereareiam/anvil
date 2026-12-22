package me.whereareiam.anvil.workbench.protocol.launch.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.Nullable;

/**
 * Whether a started JVM exited, and how.
 */
@Value
public class LaunchedExit implements WorkbenchAnswer {
	/**
	 * Its exit code, or null while it runs.
	 */
	@Nullable Integer exitCode;
}
