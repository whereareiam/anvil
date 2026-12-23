package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessScheduling;
import me.whereareiam.anvil.api.process.lifecycle.model.ProcessTimeouts;
import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.engine.config.EngineDefaults;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionContext;
import me.whereareiam.anvil.environment.execution.api.model.ExecutionPlan;
import me.whereareiam.anvil.environment.execution.api.preparation.ExecutionPreparation;
import me.whereareiam.anvil.environment.execution.api.preparation.PreparedProcess;
import me.whereareiam.anvil.environment.execution.api.process.ProcessTarget;
import me.whereareiam.anvil.environment.execution.api.process.model.ProcessSpec;
import me.whereareiam.anvil.environment.execution.local.LocalExecutionProvider;
import me.whereareiam.anvil.environment.execution.managed.ManagedProcessGroup;
import me.whereareiam.anvil.environment.execution.managed.ManagedProcessService;
import me.whereareiam.anvil.launcher.adapter.player.WorkbenchWorkerLauncher;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.GradleReleaseClosures;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;
import org.jetbrains.annotations.NotNull;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Runs the worker contracts in an execution session of the launcher's local workbench with the release artifacts Gradle resolved.
 */
final class LocalWorkers implements AutoCloseable {
	private final LocalWorkbench workbench;
	private final ManagedProcessGroup processes;

	LocalWorkers(Path directory) {
		var options = EngineOptions.builder()
				.cacheDirectory(directory.resolve("cache"))
				.workDirectory(directory.resolve("work"))
				.build();
		workbench = new LocalWorkbench(EngineDefaults.resolve(options), Map.of("local", new LocalExecutionProvider()));
		processes = new ManagedProcessService(workbench.executions()).prepare(ExecutionPlan.builder()
				.executionProviderId("local")
				.context(ExecutionContext.builder().build())
				.processes(List.of())
				.processScheduling(ProcessScheduling.builder().parallelism(1).startupMemoryMegabytes(1024).build())
				.processTimeouts(ProcessTimeouts.builder().startup(Duration.ofSeconds(30)).shutdown(Duration.ofSeconds(5)).build())
				.build(), new NoProcesses(), null);
	}

	ProtocolWorkerProcess start(ProtocolRelease release) {
		return new ProtocolWorkerProcess(release, GradleReleaseClosures.of(release), new WorkbenchWorkerLauncher(workbench, processes));
	}

	@Override
	public void close() {
		try (workbench) {
			processes.finish(true);
		}
	}

	/**
	 * Prepares a group whose only members are the workers.
	 */
	private static final class NoProcesses implements ExecutionPreparation {
		@Override
		public void open() {
		}

		@Override
		public @NotNull PreparedProcess prepare(
				@NotNull ProcessSpec process,
				@NotNull ProcessTarget target,
				@NotNull Map<String, InetSocketAddress> peers,
				@NotNull ProcessAddresses addresses
		) {
			throw new AssertionError("Only workers run here");
		}

		@Override
		public void finish(boolean successful) {
		}
	}
}
