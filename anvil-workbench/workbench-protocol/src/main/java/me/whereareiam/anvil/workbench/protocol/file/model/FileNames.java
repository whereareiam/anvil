package me.whereareiam.anvil.workbench.protocol.file.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The entries of a directory.
 */
@Value
public class FileNames implements WorkbenchAnswer {
	/**
	 * Entry names in name order.
	 */
	@NotNull List<String> names;

	/**
	 * Creates the entries of a directory.
	 *
	 * @param names entry names in name order; the value keeps a copy
	 */
	public FileNames(@NotNull List<String> names) {
		this.names = List.copyOf(names);
	}
}
