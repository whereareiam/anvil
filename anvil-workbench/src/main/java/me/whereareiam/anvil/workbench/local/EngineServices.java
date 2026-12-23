package me.whereareiam.anvil.workbench.local;

import lombok.Getter;
import me.whereareiam.anvil.environment.execution.api.BoundExecutionProvider;
import me.whereareiam.anvil.environment.execution.api.ExecutionServices;
import me.whereareiam.anvil.environment.provisioning.artifact.HttpArtifactAcquirer;
import me.whereareiam.anvil.environment.provisioning.java.JavaRuntimeResolver;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.local.adapter.execution.CacheImageLocks;
import me.whereareiam.anvil.workbench.local.adapter.execution.JavaExecutionRuntime;
import me.whereareiam.anvil.workbench.local.adapter.provisioning.ArtifactJavaPackageSource;
import me.whereareiam.anvil.workbench.local.adapter.provisioning.CacheArtifactStorage;
import me.whereareiam.anvil.workbench.local.adapter.provisioning.CacheJavaInstallationStorage;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the machine does for one engine under that engine's download policy: artifacts, Java installations, and the
 * execution providers, whose sessions find a process's Java and images under the same policy. Everything here borrows
 * the {@link MachineServices}.
 */
@Getter
final class EngineServices {
	private final @NotNull HttpArtifactAcquirer artifacts;
	private final @NotNull JavaRuntimeResolver java;
	private final @NotNull Map<String, BoundExecutionProvider> executions;

	EngineServices(@NotNull MachineServices machine, @NotNull DownloadPolicy policy) {
		artifacts = new HttpArtifactAcquirer(
				machine.cacheDirectory(),
				new CacheArtifactStorage(machine.cache()),
				machine.downloads(),
				policy.offline(),
				policy.refresh()
		);
		java = new JavaRuntimeResolver(
				machine.cacheDirectory(),
				new ArtifactJavaPackageSource(artifacts),
				new CacheJavaInstallationStorage(machine.cache()),
				policy.java(),
				policy.refresh()
		);

		JavaExecutionRuntime runtime = new JavaExecutionRuntime(java);
		ExecutionServices services = ExecutionServices.builder()
				.cacheDirectory(machine.cacheDirectory())
				.workDirectory(machine.workDirectory())
				.localRuntime(runtime)
				.runtimeValidator(runtime)
				.imageLocks(new CacheImageLocks(machine.cache()))
				.ports(machine.ports())
				.offline(policy.offline())
				.refresh(policy.refresh())
				.build();

		Map<String, BoundExecutionProvider> bound = new LinkedHashMap<>();
		machine.providers().forEach((id, provider) -> bound.put(id, new ServicedExecutionProvider(provider, services)));
		executions = Collections.unmodifiableMap(bound);
	}
}
