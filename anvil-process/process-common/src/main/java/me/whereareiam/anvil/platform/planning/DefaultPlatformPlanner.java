package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.network.type.NetworkExposure;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.platform.api.PlatformAgentSource;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.PlatformJavaSource;
import me.whereareiam.anvil.platform.api.PlatformPlanner;
import me.whereareiam.anvil.platform.api.PlatformPreparer;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.model.PlatformPlan;
import me.whereareiam.anvil.platform.api.model.PlatformRequest;
import me.whereareiam.anvil.platform.api.model.ProcessPlan;
import me.whereareiam.anvil.platform.planning.java.JavaRequirementPlanner;
import me.whereareiam.anvil.platform.planning.java.PlannedJava;
import me.whereareiam.anvil.platform.planning.topology.ForwardingNegotiator;
import me.whereareiam.anvil.platform.planning.topology.ForwardingPlan;
import me.whereareiam.anvil.platform.planning.topology.ProcessTopology;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Owns provider selection, artifact declarations, Java planning, forwarding, and platform preparation.
 * Execution supplies endpoints only after the scenario has a compatible platform plan.
 */
public final class DefaultPlatformPlanner implements PlatformPlanner, PlatformPreparer {
	private final EngineOptions options;
	private final JavaRequirementPlanner javaPlanner;
	private final Map<String, PlatformProvider> providers;
	private final PlatformArtifactSource downloads;
	private final DistributionJars jars;
	private final ScenarioArtifactResolver artifacts;

	public DefaultPlatformPlanner(
			@NotNull EngineOptions options,
			@NotNull Map<String, PlatformProvider> providers,
			@NotNull PlatformArtifactSource downloads,
			@NotNull PlatformAgentSource agents,
			@NotNull PlatformJavaSource javaSources
	) {
		this.options = options;
		this.javaPlanner = new JavaRequirementPlanner(options, providers, javaSources, System.err);
		this.providers = Map.copyOf(providers);
		this.downloads = downloads;
		this.jars = new DistributionJars(downloads);
		this.artifacts = new ScenarioArtifactResolver(options.artifacts(), agents);
	}

	@Override
	public @NotNull PlatformPlan plan(@NotNull AnvilScenario scenario) {
		AnvilScenario resolved = artifacts.resolve(ProcessDebugging.apply(scenario, options));
		var declarations = new ProcessDeclarationValidator().validate(resolved, providers);
		ForwardingPlan topology = new ForwardingNegotiator().negotiate(ProcessTopology.from(resolved), providers);
		Map<String, ForwardingConfiguration> forwarding = forwarding(topology);

		List<String> servers = resolved.servers().stream().map(MinecraftProcess::name).toList();
		PlatformPlan.PlatformPlanBuilder plan = PlatformPlan.builder().scenario(resolved);
		declarations.forEach((name, declaration) -> {
			PlatformProvider provider = providers.get(declaration.platform());
			var agent = provider.platformAgent();
			List<PlatformAgentDescriptor> javaAgents = provider.javaAgents(declaration);
			boolean proxy = !(declaration instanceof MinecraftServer);
			PlannedJava planned = javaPlanner.plan(resolved, declaration);
			plan.process(name, ProcessPlan.builder()
					.declaration(declaration)
					.javaSelection(planned.selection())
					.proxy(proxy)
					.publishGame(proxy || resolved.networkPolicy().backendNetworkExposure() != NetworkExposure.PRIVATE)
					.dependencies(proxy ? servers : List.of())
					.workspace(workspace(declaration, agent, javaAgents))
					.forwarding(forwarding.get(name))
					.agent(agent != null)
					.readinessPattern(provider.readinessPattern())
					.stopCommand(provider.stopCommand())
					.jvmArguments(jvmArguments(declaration, provider, planned, javaAgents))
					.programArguments(provider.programArguments(declaration))
					.defaultCaches(provider.defaultCaches(declaration))
					.build());
		});

		return plan.build();
	}

	private WorkspacePlan workspace(
			MinecraftProcess declaration,
			PlatformAgentDescriptor agent,
			List<PlatformAgentDescriptor> javaAgents
	) {
		WorkspacePlan installed = artifacts.installAgent(declaration.workspace(), declaration.platform(), agent);

		return artifacts.installJavaAgents(installed, javaAgents);
	}

	/**
	 * Orders a process's JVM arguments so that a later one overrides an earlier one of the same name: the
	 * engine's processor limit, the Java planning arguments, the platform's Java agents, its defaults and session
	 * server, and last the arguments the declaration supplies itself. The JVM starts in the workspace, on the
	 * host and in a container alike, so an agent's path is its target there.
	 */
	private List<String> jvmArguments(
			MinecraftProcess declaration,
			PlatformProvider provider,
			PlannedJava planned,
			List<PlatformAgentDescriptor> javaAgents
	) {
		List<String> arguments = new ArrayList<>();
		Integer processors = options.processScheduling().processors();
		if (processors != null) arguments.add("-XX:ActiveProcessorCount=" + processors);

		arguments.addAll(planned.jvmArguments());
		for (PlatformAgentDescriptor agent : javaAgents)
			arguments.add("-javaagent:" + agent.target().toString().replace('\\', '/'));
		arguments.addAll(provider.jvmArguments(declaration, options.consoleColors()));
		if (declaration.sessionServer() != null)
			arguments.addAll(provider.sessionServerArguments(declaration, declaration.sessionServer()));
		arguments.addAll(declaration.jvmArguments());

		return arguments;
	}

	@Override
	public @NotNull Path resolve(@NotNull ProcessPlan process, @NotNull PlatformRequest request) throws IOException {
		PlatformProvider provider = provider(process);
		MinecraftProcess declaration = process.declaration();
		PlatformContext context = context(process, request);
		Path jar = declaration.distribution().isLocal()
				? jars.stored(declaration)
				: jars.downloaded(declaration, provider.locate(declaration, context));

		return provider.executable(declaration, jar, context);
	}

	@Override
	public void configure(@NotNull ProcessPlan process, @NotNull PlatformRequest request) throws IOException {
		provider(process).configure(process.declaration(), context(process, request));
	}

	private PlatformProvider provider(ProcessPlan process) {
		return providers.get(process.declaration().platform());
	}

	private PlatformContext context(ProcessPlan process, PlatformRequest request) {
		return PlatformContext.builder()
				.scenario(request.scenario())
				.cacheDirectory(request.cacheDirectory())
				.files(request.files())
				.workDirectory(request.workDirectory())
				.workspaceGroupDirectory(request.workspaceGroupDirectory())
				.bindAddress(request.bindAddress())
				.port(request.port())
				.processAddresses(request.processAddresses())
				.eulaAccepted(options.eulaAccepted())
				.artifactSource(downloads)
				.forwarding(process.forwarding())
				.build();
	}

	private Map<String, ForwardingConfiguration> forwarding(ForwardingPlan plan) {
		Map<String, ForwardingConfiguration> result = new LinkedHashMap<>();
		SecureRandom random = new SecureRandom();
		for (ForwardingPlan.Group group : plan.groups()) {
			byte[] secret = new byte[32];
			random.nextBytes(secret);
			ForwardingConfiguration configuration = ForwardingConfiguration.builder()
					.mode(group.mode())
					.proxyOnlineMode(group.proxyOnlineMode())
					.secret(group.mode() == ForwardingMode.NONE ? null : HexFormat.of().formatHex(secret))
					.build();

			group.processes().forEach(name -> result.put(name, configuration));
		}

		return Map.copyOf(result);
	}
}
