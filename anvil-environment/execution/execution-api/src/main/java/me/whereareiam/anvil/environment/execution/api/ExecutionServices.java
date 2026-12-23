package me.whereareiam.anvil.environment.execution.api;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.environment.execution.api.image.ImageLocks;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.api.runtime.RuntimeValidator;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * The services of the machine execution sessions run on: its cache, Java runtimes, image coordination and ports, and
 * what the sessions may download there. The workbench of that machine supplies them; providers own execution, endpoint
 * translation, image selection and metadata layout.
 */
@Value
@Builder
public class ExecutionServices {
	/**
	 * Cache root of the machine.
	 */
	@NotNull Path cacheDirectory;

	/**
	 * Work directory of the machine, for files a session needs only while it is open.
	 */
	@NotNull Path workDirectory;
	@NotNull LocalRuntimePreparation localRuntime;
	@NotNull RuntimeValidator runtimeValidator;
	@NotNull ImageLocks imageLocks;
	/**
	 * Listener ports shared by every execution session of the machine.
	 */
	@NotNull PortReservations ports;
	/**
	 * Whether a provider uses only what the machine keeps already, such as the images it pulled before. The Java
	 * runtimes above follow the same policy themselves.
	 */
	boolean offline;
	/**
	 * Whether a provider downloads a moving selection again, such as the image a tag names, although the machine keeps
	 * one. Never set together with {@link #offline}.
	 */
	boolean refresh;
}
