package me.whereareiam.anvil.environment.execution.local;

import lombok.AllArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.lifecycle.type.ProcessPriority;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.execution.api.ExecutionSession;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.runtime.LocalRuntimePreparation;
import me.whereareiam.anvil.environment.execution.local.config.LocalExecutionSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Executes scenario workloads directly on the current host.
 */
@AllArgsConstructor
public final class LocalExecutionProvider implements ExecutionProvider {
	private final @NotNull LocalExecutionSettings settings;
	private final @Nullable LocalRuntimePreparation runtime;

	public LocalExecutionProvider() {
		this(LocalExecutionSettings.builder().build(), null);
	}

	public LocalExecutionProvider(@NotNull LocalRuntimePreparation runtime) {
		this(LocalExecutionSettings.builder().build(), runtime);
	}

	@Override
	public @NotNull String id() {
		return "local";
	}

	/**
	 * Host processes accept connections directly, so they see the client's own address.
	 */
	@Override
	public boolean preservesClientAddress() {
		return true;
	}

	/**
	 * Host processes listen on host addresses, whichever scenario started them.
	 */
	@Override
	public boolean connectsEnvironments() {
		return true;
	}

	@Override
	public @NotNull ExecutionSession open(@NotNull ExecutionContext context, @NotNull ExecutionServices services) {
		if (context.processPriority() == ProcessPriority.LOW && System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win"))
			throw new ProvisioningException("Local execution lowers process priority through nice, which Windows does not have");

		LocalRuntimePreparation selected = runtime == null ? services.localRuntime() : runtime;

		return new LocalExecutionSession(context, services, settings, selected);
	}
}
