package me.whereareiam.anvil.workbench.protocol.model.file;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;

/**
 * Whether something exists at a path.
 */
@Value
public class FilePresence implements WorkbenchAnswer {
	/**
	 * True when it exists.
	 */
	boolean exists;
}
