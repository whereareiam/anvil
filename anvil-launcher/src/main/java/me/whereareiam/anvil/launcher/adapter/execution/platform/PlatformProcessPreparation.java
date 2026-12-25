package me.whereareiam.anvil.launcher.adapter.execution.platform;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.agent.client.ScenarioAgentDirectory;
import me.whereareiam.anvil.agent.client.api.connection.AgentConnectionProvider;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.capability.process.ProcessCapabilityRuntime;
import me.whereareiam.anvil.engine.CleanupFailures;
import me.whereareiam.anvil.environment.execution.api.model.JavaCommand;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedProcess;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import me.whereareiam.anvil.environment.provisioning.workspace.api.PreparedWorkspace;
import me.whereareiam.anvil.environment.provisioning.workspace.api.WorkspaceProvisioner;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.AssetRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceLayout;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRequest;
import me.whereareiam.anvil.platform.api.PlatformPreparer;
import me.whereareiam.anvil.platform.api.model.PlatformPlan;
import me.whereareiam.anvil.platform.api.model.PlatformRequest;
import me.whereareiam.anvil.platform.api.model.ProcessPlan;
import me.whereareiam.anvil.workbench.api.Workbench;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Prepares a platform process: its workspace on the workbench, the files it copies from the engine's machine, its
 * platform's server JAR and Java command, and what its generations attach to: its agent and its capabilities.
 */
@RequiredArgsConstructor
public final class PlatformProcessPreparation {
	private final @NotNull Workbench workbench;
	private final @NotNull PlatformPlan plan;
	private final @NotNull WorkspaceLayout layout;
	private final @NotNull WorkspaceProvisioner workspaces;
	private final @NotNull PlatformPreparer platforms;
	private final @NotNull AgentConnectionProvider connections;
	private final @NotNull ScenarioAgentDirectory agents;
	private final @Nullable ProcessCapabilityRuntime capabilities;

	/**
	 * Prepares one planned platform process at its allocated target.
	 *
	 * @param process   the process's execution declaration
	 * @param target    where the process runs
	 * @param peers     where the process reaches the other processes' game listeners
	 * @param processes the addresses that fill the process's placeholders
	 * @param files     the files of the process's workspace
	 * @return the prepared process, which owns its workspace
	 */
	public @NotNull PreparedProcess prepare(
			@NotNull ProcessSpec process,
			@NotNull ProcessTarget target,
			@NotNull Map<String, InetSocketAddress> peers,
			@NotNull ProcessAddresses processes,
			@NotNull ProcessFiles files
	) {
		var planned = plan.processes().get(process.request().name());
		UnaryOperator<String> placeholders = new ProcessPlaceholders(processes, planned.forwarding());
		var request = PlatformRequest.builder()
				.scenario(plan.scenario())
				.workDirectory(process.request().workspace())
				.files(files)
				.cacheDirectory(workbench.cacheDirectory())
				.workspaceGroupDirectory(layout.runDirectory())
				.bindAddress(target.bindAddress())
				.port(target.peerAddress().getPort())
				.processAddresses(peers)
				.build();
		var workspace = workspaces.prepare(WorkspaceRequest.builder()
				.root(workbench.workDirectory())
				.directory(request.workDirectory())
				.process(planned.declaration())
				.plan(stored(planned.workspace()))
				.providerDefaults(planned.defaultCaches())
				.text(placeholders)
				.build());

		return CleanupFailures.undoing(() -> workspace.finish(false), () -> prepared(planned, request, workspace, target, placeholders));
	}

	private PreparedProcess prepared(
			ProcessPlan planned,
			PlatformRequest request,
			PreparedWorkspace workspace,
			ProcessTarget target,
			UnaryOperator<String> placeholders
	) {
		var declaration = planned.declaration();
		try {
			var command = JavaCommand.builder()
					.jar(platforms.resolve(planned, request))
					.memoryMegabytes(declaration.memoryMegabytes())
					.jvmArguments(planned.jvmArguments().stream().map(placeholders).toList())
					.arguments(planned.programArguments().stream().map(placeholders).toList())
					.build();

			return new PreparedPlatformProcess(
					planned,
					request,
					platforms,
					workspace,
					() -> refresh(planned.workspace()),
					command,
					attach(declaration.name(), target, planned.agent())
			);
		} catch (IOException failure) {
			throw new ProvisioningException("Could not prepare process '" + declaration.name() + "'", failure);
		}
	}

	/**
	 * Registers a process's agent, when it runs one, and finds the owner of its capabilities.
	 */
	private ProcessAttachment attach(String name, ProcessTarget target, boolean agent) {
		return new ProcessAttachment(
				target,
				connections,
				agent ? agents.register(name) : null,
				capabilities == null ? null : () -> capabilities.initialize(name),
				capabilities == null ? null : capabilities.owner(name)
		);
	}

	/**
	 * Hands the files a workspace copies from the engine's machine, such as plugin JARs and the platform agent, to
	 * the workbench, and points the assets at the workbench's copies.
	 */
	private WorkspacePlan stored(WorkspacePlan plan) {
		List<WorkspaceAsset> assets = plan.assets().stream()
				.map(asset -> asset.source().isPath()
						? asset.toBuilder().source(AssetSource.path(workbench.store(asset.source().path()))).build()
						: asset)
				.toList();

		return plan.toBuilder().clearAssets().assets(assets).build();
	}

	/**
	 * Hands the workbench the current content of every file asset again, before each generation, so a file rebuilt
	 * since preparation reaches it.
	 */
	private WorkspaceRefresh refresh(WorkspacePlan plan) {
		WorkspaceRefresh.WorkspaceRefreshBuilder refresh = WorkspaceRefresh.builder();
		for (WorkspaceAsset asset : plan.assets())
			if (asset.source().isPath())
				refresh.asset(new AssetRefresh(asset.target(), AssetSource.path(workbench.store(asset.source().path()))));

		return refresh.build();
	}
}
