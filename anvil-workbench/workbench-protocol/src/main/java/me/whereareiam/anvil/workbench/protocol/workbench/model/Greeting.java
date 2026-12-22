package me.whereareiam.anvil.workbench.protocol.workbench.model;

import lombok.Value;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;

/**
 * The workbench's answer to a greeting: its name, its roots, and the execution providers it offers.
 */
@Value
public class Greeting implements WorkbenchAnswer {
	/**
	 * Name of the workbench.
	 */
	@NotNull String name;

	/**
	 * Work root on the workbench.
	 */
	@NotNull Path workDirectory;

	/**
	 * Cache root on the workbench.
	 */
	@NotNull Path cacheDirectory;

	/**
	 * Execution providers the workbench offers.
	 */
	@NotNull List<OfferedExecution> executions;

	/**
	 * Creates the answer to a greeting.
	 *
	 * @param name           name of the workbench
	 * @param workDirectory  work root on the workbench
	 * @param cacheDirectory cache root on the workbench
	 * @param executions     execution providers the workbench offers; the answer keeps a copy
	 */
	public Greeting(
			@NotNull String name,
			@NotNull Path workDirectory,
			@NotNull Path cacheDirectory,
			@NotNull List<OfferedExecution> executions
	) {
		this.name = name;
		this.workDirectory = workDirectory;
		this.cacheDirectory = cacheDirectory;
		this.executions = List.copyOf(executions);
	}
}
