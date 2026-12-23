package me.whereareiam.anvil.workbench.requirement;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.api.java.local.model.LocalJavaExecutable;
import me.whereareiam.anvil.api.java.local.model.LocalJavaHome;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.process.model.ContainerProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.scenario.exception.ScenarioRequirementsException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.scenario.model.ScenarioRequirements;
import me.whereareiam.anvil.workbench.api.model.WorkbenchFacts;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks what a scenario requires, declared and implied, against the facts of the workbench chosen to run it.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RequirementCheck {
	private static final String NEOFORGE = "neoforge";

	/**
	 * Refuses a scenario the workbench cannot run, naming every unmet requirement at once.
	 *
	 * @param scenario scenario about to be prepared
	 * @param defaultExecutionProviderId execution provider of processes that name none, the engine's default
	 * @param facts current facts of the chosen workbench
	 * @throws ScenarioRequirementsException when at least one requirement is unmet
	 */
	public static void require(
			@NotNull AnvilScenario scenario,
			@NotNull String defaultExecutionProviderId,
			@NotNull WorkbenchFacts facts
	) {
		List<String> unmet = unmet(scenario, defaultExecutionProviderId, facts);
		if (!unmet.isEmpty()) throw new ScenarioRequirementsException(scenario.name(), facts.workbenchName(), unmet);
	}

	/**
	 * Lists every requirement of a scenario that the workbench does not meet, in declaration order.
	 *
	 * @param scenario scenario about to be prepared
	 * @param defaultExecutionProviderId execution provider of processes that name none, the engine's default
	 * @param facts current facts of the chosen workbench
	 * @return unmet requirements, one sentence each; empty when the workbench can run the scenario
	 */
	public static @NotNull List<String> unmet(
			@NotNull AnvilScenario scenario,
			@NotNull String defaultExecutionProviderId,
			@NotNull WorkbenchFacts facts
	) {
		List<String> unmet = new ArrayList<>();
		for (String execution : executions(scenario, defaultExecutionProviderId)) {
			String reason = facts.unavailableExecutions().get(execution);
			if (reason != null) unmet.add("execution provider '" + execution + "' is unavailable: " + reason);
		}

		if (!facts.local()) unmet.addAll(localOnly(scenario));

		ScenarioRequirements requirements = scenario.requirements();
		for (String host : requirements.reaches())
			if (facts.reachableHosts().stream().noneMatch(pattern -> HostPattern.matches(pattern, host)))
				unmet.add("its processes may not reach " + host);

		Integer processors = requirements.processors();
		if (processors != null && processors > facts.processors())
			unmet.add("it needs " + processors + " processors, but " + facts.processors() + " are available");

		Integer memory = requirements.memoryMegabytes();
		if (memory != null && memory > facts.memoryMegabytes())
			unmet.add("it needs " + memory + " MiB of memory, but " + facts.memoryMegabytes() + " MiB are available");

		String execution = scenarioExecution(scenario, defaultExecutionProviderId);
		if (requirements.loopback() && !facts.loopbackExecutions().contains(execution))
			unmet.add("its players need the machine's loopback, which execution provider '" + execution
					+ "' does not share with them there");

		return List.copyOf(unmet);
	}

	/**
	 * What only a workbench on the engine's own machine can do: link NeoForge's installation with the machine's own
	 * file operations, and run a Java installation the declaration names by its path on the engine's machine.
	 */
	private static List<String> localOnly(AnvilScenario scenario) {
		List<String> unmet = new ArrayList<>();
		List<MinecraftProcess> processes = new ArrayList<>(scenario.servers());
		processes.addAll(scenario.proxies());
		for (MinecraftProcess process : processes) {
			if (process.platform().equals(NEOFORGE))
				unmet.add("NeoForge process '" + process.name() + "' runs only on the workbench in the engine's own JVM");
			if (localJava(process.javaSelection()) || localJava(scenario.javaSelection()))
				unmet.add("process '" + process.name() + "' names a Java installation by its path on the engine's machine");
		}

		return unmet;
	}

	private static boolean localJava(JavaSelection selection) {
		return selection.source() instanceof LocalJavaHome || selection.source() instanceof LocalJavaExecutable;
	}

	/**
	 * Execution providers the scenario's processes run on. Servers and proxies run on the scenario's provider, a
	 * container on its own when it names one; a scenario of remotes alone runs nothing.
	 */
	private static Set<String> executions(AnvilScenario scenario, String defaultExecutionProviderId) {
		String scenarioExecution = scenarioExecution(scenario, defaultExecutionProviderId);
		Set<String> executions = new LinkedHashSet<>();
		if (!scenario.servers().isEmpty() || !scenario.proxies().isEmpty()) executions.add(scenarioExecution);
		for (ContainerProcess container : scenario.containers())
			executions.add(container.executionProviderId() == null ? scenarioExecution : container.executionProviderId());

		return executions;
	}

	/**
	 * The execution provider of the scenario's servers, proxies and players, also when it runs no process.
	 */
	private static String scenarioExecution(AnvilScenario scenario, String defaultExecutionProviderId) {
		return scenario.executionProviderId() == null ? defaultExecutionProviderId : scenario.executionProviderId();
	}
}
