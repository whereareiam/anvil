package me.whereareiam.anvil.workbench.local;

import lombok.Getter;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.environment.cache.filesystem.FileCache;
import me.whereareiam.anvil.environment.execution.api.ExecutionProvider;
import me.whereareiam.anvil.environment.execution.managed.process.PortSelection;
import me.whereareiam.anvil.environment.provisioning.artifact.HttpDownloads;
import me.whereareiam.anvil.environment.provisioning.workspace.DefaultWorkspaceProvisioner;
import me.whereareiam.anvil.workbench.local.adapter.provisioning.CacheWorkspaceSnapshotStore;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What the machine has once for every engine that uses it, whatever each may download: its directories and cache,
 * the workspaces, the listener ports, the execution providers, and the download transport with its one limit, which
 * it owns.
 */
@Getter
final class MachineServices implements AutoCloseable {
	private final @NotNull Path cacheDirectory;
	private final @NotNull Path workDirectory;
	private final @NotNull FileCache cache;
	private final @NotNull DefaultWorkspaceProvisioner workspaces;
	private final @NotNull PortSelection ports = new PortSelection();
	private final @NotNull Map<String, ExecutionProvider> providers;
	private final @NotNull HttpDownloads downloads;

	MachineServices(@NotNull EngineOptions options, @NotNull Map<String, ExecutionProvider> providers) {
		this.cacheDirectory = options.cacheDirectory();
		this.workDirectory = options.workDirectory();
		this.providers = Collections.unmodifiableMap(new LinkedHashMap<>(providers));

		cache = new FileCache(cacheDirectory);
		workspaces = new DefaultWorkspaceProvisioner(cacheDirectory, new CacheWorkspaceSnapshotStore(cache));
		downloads = new HttpDownloads(options.downloadParallelism());
	}

	@Override
	public void close() {
		downloads.close();
	}
}
