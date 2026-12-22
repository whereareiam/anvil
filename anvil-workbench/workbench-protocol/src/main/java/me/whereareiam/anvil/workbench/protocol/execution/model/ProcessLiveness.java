package me.whereareiam.anvil.workbench.protocol.execution.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;

/**
 * Whether a process runs.
 */
@Value
public class ProcessLiveness implements WorkbenchAnswer {
	/**
	 * True while it runs.
	 */
	boolean alive;
}
