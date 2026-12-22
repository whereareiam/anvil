package me.whereareiam.anvil.workbench.protocol.file.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

/**
 * The content of a file as it is, carried as Base64 on the wire.
 */
@Value
public class FileBytes implements WorkbenchAnswer {
	/**
	 * The file's bytes.
	 */
	byte @NotNull [] content;
}
