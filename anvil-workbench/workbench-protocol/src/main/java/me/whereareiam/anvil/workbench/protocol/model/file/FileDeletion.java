package me.whereareiam.anvil.workbench.protocol.model.file;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;

/**
 * Whether a deletion removed anything.
 */
@Value
public class FileDeletion implements WorkbenchAnswer {
	/**
	 * True when something was deleted.
	 */
	boolean deleted;
}
