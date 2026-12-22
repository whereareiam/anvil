package me.whereareiam.anvil.workbench.protocol.file.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

/**
 * The content of a text file.
 */
@Value
public class FileContent implements WorkbenchAnswer {
	/**
	 * The file's text.
	 */
	@NotNull String content;
}
