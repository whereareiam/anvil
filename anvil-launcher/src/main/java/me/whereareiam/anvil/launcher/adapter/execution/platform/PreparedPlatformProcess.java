package me.whereareiam.anvil.launcher.adapter.execution.platform;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.capability.CapabilityOwner;
import me.whereareiam.anvil.api.exception.ProcessException;
import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedLaunch;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedProcess;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRefresh;
import me.whereareiam.anvil.platform.api.PlatformPreparer;
import me.whereareiam.anvil.platform.api.model.PlatformRequest;
import me.whereareiam.anvil.platform.api.model.ProcessPlan;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.function.Supplier;

/**
 * Retains prepared workspace ownership while refreshing its assets and creating fresh platform configuration for
 * each generation. The workspace is refreshed with the current sources of its assets, which the workbench holds copies
 * of.
 */
@RequiredArgsConstructor
final class PreparedPlatformProcess implements PreparedProcess {
	private final @NotNull ProcessPlan plan;
	private final @NotNull PlatformRequest request;
	private final @NotNull PlatformPreparer platforms;
	private final @NotNull PreparedWorkspace workspace;
	private final @NotNull Supplier<WorkspaceRefresh> refresh;
	private final @NotNull JavaCommand command;
	private final @NotNull ProcessAttachment attachment;

	@Override
	public @NotNull PreparedLaunch launch() {
		workspace.refresh(refresh.get());
		try {
			platforms.configure(plan, request);
		} catch (IOException failure) {
			String name = plan.declaration().name();
			throw new ProcessException(name, "Could not configure process '" + name + "'", failure);
		}

		return attachment.launch(command);
	}

	@Override
	public @NotNull ProcessFiles files() {
		return request.files();
	}

	@Override
	public @Nullable CapabilityOwner<ProcessCapability> capabilities() {
		return attachment.owner();
	}

	@Override
	public void finish(boolean successful) {
		workspace.finish(successful);
	}
}
