package me.whereareiam.anvil.environment.provisioning.workspace.preparation;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.scenario.ScenarioValidationException;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspaceCache;
import me.whereareiam.anvil.api.workspace.model.WorkspaceCleanup;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.api.workspace.type.CachePolicy;
import me.whereareiam.anvil.environment.paths.PathConfinement;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Merges provider cache defaults and validates workspace declarations before installation.
 */
@RequiredArgsConstructor
final class WorkspacePlanValidator {
	private final @NotNull WorkspaceFiles files;

	WorkspacePlan validate(
			WorkspacePlan declared,
			List<WorkspaceCache> providerDefaults
	) {
		List<WorkspaceAsset> assets = List.copyOf(declared.assets());
		Map<String, WorkspaceCache> cachesByPath = new LinkedHashMap<>();
		for (WorkspaceCache cache : providerDefaults)
			cachesByPath.put(cachePath(cache), cache);
		for (WorkspaceCache cache : declared.caches())
			cachesByPath.put(cachePath(cache), cache);

		List<WorkspaceCache> allCaches = List.copyOf(cachesByPath.values());
		List<WorkspaceCache> caches = allCaches.stream()
				.filter(cache -> cache.policy() != CachePolicy.DISABLED)
				.toList();
		List<WorkspaceCleanup> cleanups = List.copyOf(declared.cleanups());
		validateAssets(assets);
		validateCaches(allCaches, cleanups);

		return WorkspacePlan.builder()
				.mode(declared.mode())
				.assets(assets)
				.caches(caches)
				.cleanups(cleanups)
				.build();
	}

	private String cachePath(WorkspaceCache cache) {
		return files.resolveRelative(Path.of("/anvil-workspace"), cache.path(), "Cache path")
				.toString();
	}

	private void validateAssets(List<WorkspaceAsset> assets) {
		List<Path> targets = new ArrayList<>();
		for (WorkspaceAsset asset : assets) {
			if (asset.group() == null || asset.group().isBlank())
				throw new ScenarioValidationException("Workspace asset group must not be blank");
			Path target = files.resolveRelative(Path.of("/anvil-workspace"), asset.target(), "Asset target");
			for (Path previous : targets)
				if (overlaps(previous, target))
					throw new ScenarioValidationException("Workspace asset targets overlap: " + previous + " and " + target);
			targets.add(target);
			AssetSource source = asset.source();
			if (source == null || source.declaredSources() != 1)
				throw new ScenarioValidationException("Workspace asset must declare exactly one source: " + asset);
		}
	}

	private void validateCaches(
			List<WorkspaceCache> caches,
			List<WorkspaceCleanup> cleanups
	) {
		validateCleanups(cleanups, cachePaths(caches));
	}

	/**
	 * Returns the caches' paths in the workspace, refusing a blank group and paths that overlap.
	 */
	private List<Path> cachePaths(List<WorkspaceCache> caches) {
		List<Path> cachePaths = new ArrayList<>();
		for (WorkspaceCache cache : caches) {
			if (cache.group() == null || cache.group().isBlank())
				throw new ScenarioValidationException("Workspace cache group must not be blank");
			Path path = files.resolveRelative(Path.of("/anvil-workspace"), cache.path(), "Cache path");
			for (Path previous : cachePaths)
				if (overlaps(previous, path))
					throw new ScenarioValidationException("Workspace cache paths overlap: " + previous + " and " + path);
			cachePaths.add(path);
		}

		return cachePaths;
	}

	private void validateCleanups(List<WorkspaceCleanup> cleanups, List<Path> cachePaths) {
		for (WorkspaceCleanup cleanup : cleanups) {
			if (cleanup.group() == null || cleanup.group().isBlank())
				throw new ScenarioValidationException("Workspace cleanup group must not be blank");
			Path cleanupPath = files.resolveRelative(Path.of("/anvil-workspace"), cleanup.path(), "Cleanup path");
			for (Path cachePath : cachePaths)
				if (overlaps(cachePath, cleanupPath))
					throw new ScenarioValidationException("Workspace cleanup overlaps a cache path: " + cleanupPath);
		}
	}

	private static boolean overlaps(Path first, Path second) {
		return PathConfinement.encloses(second, first) || PathConfinement.encloses(first, second);
	}

}
