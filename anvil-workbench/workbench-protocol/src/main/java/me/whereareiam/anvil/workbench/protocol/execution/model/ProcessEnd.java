package me.whereareiam.anvil.workbench.protocol.execution.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;

/**
 * Whether a process ended within a wait.
 */
@Value
public class ProcessEnd implements WorkbenchAnswer {
	/**
	 * True when it ended.
	 */
	boolean ended;
}
