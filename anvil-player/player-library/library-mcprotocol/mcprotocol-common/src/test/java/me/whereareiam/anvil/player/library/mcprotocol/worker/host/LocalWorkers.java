package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.engine.config.EngineDefaults;
import me.whereareiam.anvil.launcher.adapter.player.WorkbenchWorkerLauncher;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.GradleReleaseClosures;
import me.whereareiam.anvil.workbench.local.LocalWorkbench;

import java.nio.file.Path;
import java.util.Map;

/**
 * Runs the worker contracts through the launcher's local workbench with the release artifacts Gradle resolved.
 */
final class LocalWorkers implements AutoCloseable {
	private final LocalWorkbench workbench;

	LocalWorkers(Path directory) {
		var options = EngineOptions.builder()
				.cacheDirectory(directory.resolve("cache"))
				.workDirectory(directory.resolve("work"))
				.build();
		workbench = new LocalWorkbench(EngineDefaults.resolve(options), Map.of());
	}

	ProtocolWorkerProcess start(ProtocolRelease release) {
		return new ProtocolWorkerProcess(release, GradleReleaseClosures.of(release), new WorkbenchWorkerLauncher(workbench));
	}

	@Override
	public void close() {
		workbench.close();
	}
}
