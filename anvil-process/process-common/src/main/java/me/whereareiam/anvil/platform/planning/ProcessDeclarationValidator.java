package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.Sha256;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Validates process declarations against their selected platform providers after scenario structure validation.
 */
public final class ProcessDeclarationValidator {
	public @NotNull Map<String, MinecraftProcess> validate(
			@NotNull AnvilScenario scenario,
			@NotNull Map<String, PlatformProvider> providers
	) {
		Map<String, MinecraftProcess> processes = new LinkedHashMap<>();
		scenario.servers().forEach(server -> register(server, processes, providers, scenario.manual()));
		scenario.proxies().forEach(proxy -> register(proxy, processes, providers, scenario.manual()));

		return processes;
	}

	private void register(
			@NotNull MinecraftProcess process,
			@NotNull Map<String, MinecraftProcess> processes,
			@NotNull Map<String, PlatformProvider> providers,
			boolean manual
	) {
		PlatformProvider provider = providers.get(process.platform());
		if (provider == null)
			throw new ScenarioValidationException("No PlatformProvider for '" + process.platform()
					+ "'. Available: " + providers.keySet());
		if (!provider.configurationType().isInstance(process))
			throw new ScenarioValidationException("Platform '" + process.platform() + "' requires "
					+ provider.configurationType().getSimpleName() + " but '" + process.name()
					+ "' is " + process.getClass().getSimpleName());
		if (!process.distribution().isLocal() && !process.distribution().isArtifact()
				&& blank(process.distribution().version()))
			throw new ScenarioValidationException("Remote distribution for process '" + process.name()
					+ "' requires a version");

		validateChecksum(process);
		try {
			provider.validateDistribution(process);
		} catch (PlatformException failure) {
			throw invalidDistribution(process, failure);
		}

		if (process instanceof MinecraftServer server
				&& (process.distribution().isLocal() || process.distribution().isArtifact())
				&& blank(server.minecraftVersion()))
			throw new ScenarioValidationException("Local or artifact server distribution for '" + process.name()
					+ "' requires minecraftVersion");
		if (!manual && process.distribution().isLatest())
			throw new ScenarioValidationException("Automated scenario process '" + process.name()
					+ "' must pin an immutable build instead of 'latest'");
		if (manual && process.distribution().isLatest())
			System.err.println("[Anvil] Warning: manual process '" + process.name()
					+ "' selects latest; this run is not reproducible.");
		if (process.memoryMegabytes() < 256)
			throw new ScenarioValidationException("Process '" + process.name() + "' must allocate at least 256 MiB");

		processes.put(process.name(), process);
	}

	/**
	 * Checks how a declared SHA-256 is written, which is the same for every platform and for a local JAR.
	 */
	private void validateChecksum(MinecraftProcess process) {
		String sha256 = process.distribution().sha256();
		if (sha256 == null) return;

		try {
			Sha256.parse(sha256);
		} catch (IllegalArgumentException malformed) {
			throw invalidDistribution(process, malformed);
		}
	}

	private ScenarioValidationException invalidDistribution(MinecraftProcess process, RuntimeException failure) {
		return new ScenarioValidationException("Invalid distribution for process '" + process.name() + "': "
				+ failure.getMessage(), failure);
	}

	private boolean blank(String value) {
		return value == null || value.isBlank();
	}
}
