package me.whereareiam.anvil.workbench.protocol.model.file;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * Reads a file as it is, whatever it holds.
 */
@Value
public class ReadFileBytes implements FileRequest<FileBytes> {
	/**
	 * Workspace on the workbench.
	 */
	@NotNull Path workspace;

	/**
	 * Workspace-relative path.
	 */
	@NotNull String path;

	@Override
	public @NotNull Class<FileBytes> responseType() {
		return FileBytes.class;
	}
}
