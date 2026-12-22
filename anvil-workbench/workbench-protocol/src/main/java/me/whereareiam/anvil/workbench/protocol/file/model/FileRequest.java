package me.whereareiam.anvil.workbench.protocol.file.model;

import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchRequest;

/**
 * Requests about the files of one process workspace.
 *
 * @param <R> type of the workbench's answer
 */
public sealed interface FileRequest<R extends WorkbenchAnswer> extends WorkbenchRequest<R>
		permits CheckFile, ReadFile, ReadFileBytes, WriteFile, ListFiles, DeleteFile {
}
