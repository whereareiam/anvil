package me.whereareiam.anvil.launcher.adapter.execution;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.model.ContainerProcess;
import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.environment.execution.api.preparation.ExecutionPreparation;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedProcess;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import me.whereareiam.anvil.environment.provisioning.workspace.api.WorkspaceProvisioner;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceLayout;
import me.whereareiam.anvil.launcher.adapter.execution.platform.PlatformProcessPreparation;
import me.whereareiam.anvil.platform.api.model.PlatformPlan;
import me.whereareiam.anvil.workbench.api.Workbench;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.util.Map;

/**
 * Binds complete execution topology to scoped workspace and platform preparation: it owns the scenario's run
 * directory, prepares containers itself and hands platform processes to their preparation.
 */
@RequiredArgsConstructor
public final class ScenarioProcessPreparation implements ExecutionPreparation {
	private final @NotNull EngineOptions options;
	private final @NotNull Workbench workbench;
	private final @NotNull PlatformPlan plan;
	private final @NotNull WorkspaceLayout layout;
	private final @NotNull WorkspaceProvisioner workspaces;
	private final @NotNull PlatformProcessPreparation platformProcesses;

	@Override
	public void open() {
		workspaces.recreateRunDirectory(workbench.workDirectory(), layout.runDirectory());
	}

	@Override
	public @NotNull PreparedProcess prepare(
			@NotNull ProcessSpec process,
			@NotNull ProcessTarget target,
			@NotNull Map<String, InetSocketAddress> peers,
			@NotNull ProcessAddresses processes
	) {
		ProcessFiles files = workspaces.files(process.request().workspace());
		if (process.container()) return PreparedContainer.prepare(container(process.request().name()), process, files, processes);

		return platformProcesses.prepare(process, target, peers, processes, files);
	}

	private ContainerProcess container(String name) {
		return plan.scenario().containers().stream()
				.filter(container -> container.name().equals(name))
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("The scenario declares no container '" + name + "'"));
	}

	@Override
	public void finish(boolean successful) {
		workspaces.finishRunDirectory(workbench.workDirectory(), layout.runDirectory(),
				successful, options.keepFailedWorkspaces());
	}
}
