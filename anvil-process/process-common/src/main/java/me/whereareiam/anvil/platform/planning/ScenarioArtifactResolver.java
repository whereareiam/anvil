package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.api.workspace.type.AssetInstallMode;
import me.whereareiam.anvil.platform.api.PlatformAgentSource;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Resolves scenario artifact references and assembles the platform-agent workspace asset.
 */
public final class ScenarioArtifactResolver {
	private static final Path EXTENSIONS = Path.of("plugins", "anvil-agent-extensions");

	private final Map<String, Path> artifacts;
	private final PlatformAgentSource agents;

	public ScenarioArtifactResolver(@NotNull Map<String, Path> artifacts, @NotNull PlatformAgentSource agents) {
		this.artifacts = Map.copyOf(artifacts);
		this.agents = agents;
	}

	/**
	 * Resolves every declared artifact before provisioning starts, preserving the supplied scenario.
	 */
	public @NotNull AnvilScenario resolve(@NotNull AnvilScenario scenario) {
		return scenario.toBuilder()
				.clearServers()
				.servers(scenario.servers().stream().map(server -> server.toBuilder()
						.distribution(resolve(server.distribution()))
						.workspace(resolve(server.workspace()))
						.build()).toList())
				.clearProxies()
				.proxies(scenario.proxies().stream().map(proxy -> proxy.toBuilder()
						.distribution(resolve(proxy.distribution()))
						.workspace(resolve(proxy.workspace()))
						.build()).toList())
				.build();
	}

	/**
	 * Adds the provider's agent to an already resolved workspace plan, together with the agent extensions that the
	 * processes of the platform install into {@code plugins/anvil-agent-extensions}, where the agent loads them.
	 */
	public @NotNull WorkspacePlan installAgent(
			@NotNull WorkspacePlan workspace,
			@NotNull String platformId,
			@Nullable PlatformAgentDescriptor agent
	) {
		if (agent == null) return workspace;

		WorkspacePlan.WorkspacePlanBuilder installed = workspace.toBuilder()
				.asset(WorkspaceAsset.builder()
						.group("anvil-platform-agent")
						.source(AssetSource.path(agents.locate(agent)))
						.target(agent.target())
						.mode(AssetInstallMode.ALWAYS)
						.build());
		for (Path extension : agents.extensions(platformId))
			installed.asset(WorkspaceAsset.builder()
					.group("anvil-agent-extensions")
					.source(AssetSource.path(extension))
					.target(EXTENSIONS.resolve(extension.getFileName().toString()))
					.mode(AssetInstallMode.ALWAYS)
					.build());

		return installed.build();
	}

	/**
	 * Adds the Java agents a process starts with to its workspace plan.
	 */
	public @NotNull WorkspacePlan installJavaAgents(@NotNull WorkspacePlan workspace, @NotNull List<PlatformAgentDescriptor> javaAgents) {
		WorkspacePlan.WorkspacePlanBuilder installed = workspace.toBuilder();
		for (PlatformAgentDescriptor agent : javaAgents)
			installed.asset(WorkspaceAsset.builder()
					.group("anvil-java-agents")
					.source(AssetSource.path(agents.locate(agent)))
					.target(agent.target())
					.mode(AssetInstallMode.ALWAYS)
					.build());

		return installed.build();
	}

	private WorkspacePlan resolve(WorkspacePlan workspace) {
		return workspace.toBuilder().clearAssets()
				.assets(workspace.assets().stream().map(this::resolve).toList()).build();
	}

	private WorkspaceAsset resolve(WorkspaceAsset asset) {
		AssetSource source = asset.source();
		if (source.declaredSources() != 1)
			throw new ScenarioValidationException("Workspace asset must declare exactly one source: " + asset);
		if (source.isText()) return asset;

		Path path = source.isArtifact() ? requireArtifact(source.artifactReference()) : source.path();

		return asset.toBuilder().source(AssetSource.path(path.toAbsolutePath().normalize())).build();
	}

	private Distribution resolve(Distribution distribution) {
		if (!distribution.isArtifact()) return distribution;

		Path jar = requireArtifact(distribution.artifactReference());
		if (!Files.isRegularFile(jar))
			throw new ProvisioningException("Artifact '" + distribution.artifactReference() + "' is no server JAR but a directory: " + jar);

		return distribution.toBuilder().localJar(jar).artifactReference(null).build();
	}

	private Path requireArtifact(String reference) {
		Path artifact = artifacts.get(reference);
		if (artifact == null)
			throw new ProvisioningException("No artifact named '" + reference + "' was supplied. Available: "
					+ artifacts.keySet());
		if (!Files.exists(artifact)) throw new ProvisioningException("Artifact '" + reference + "' does not exist: " + artifact);

		return artifact.toAbsolutePath().normalize();
	}
}
