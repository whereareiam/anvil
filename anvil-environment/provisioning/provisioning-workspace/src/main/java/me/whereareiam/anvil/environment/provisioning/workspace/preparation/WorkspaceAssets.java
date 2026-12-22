package me.whereareiam.anvil.environment.provisioning.workspace.preparation;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.api.workspace.type.AssetInstallMode;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.AssetRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceRefresh;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * The assets of one process workspace: the plan's assets with the sources a refresh names, installed by their modes.
 */
@RequiredArgsConstructor
final class WorkspaceAssets {
	private final @NotNull Path workspace;
	private final @NotNull List<WorkspaceAsset> planned;
	private final @NotNull UnaryOperator<String> text;
	private final @NotNull WorkspaceFiles files;

	/**
	 * Returns the plan's assets, each with the source the refresh names for its target.
	 *
	 * @param refresh the current sources by target
	 * @return the validated assets to install
	 * @throws IllegalArgumentException when the refresh names a target twice or one the plan has no asset at
	 */
	@NotNull
	List<WorkspaceAsset> current(@NotNull WorkspaceRefresh refresh) {
		Map<Path, AssetSource> sources = new LinkedHashMap<>();
		for (AssetRefresh asset : refresh.assets()) {
			Path target = files.resolveRelative(workspace, asset.target(), "Asset target");
			if (sources.put(target, asset.source()) != null)
				throw new IllegalArgumentException("The refresh names the asset target " + asset.target() + " twice");
		}

		List<WorkspaceAsset> assets = new ArrayList<>();
		for (WorkspaceAsset asset : planned) {
			AssetSource source = sources.remove(files.resolveRelative(workspace, asset.target(), "Asset target"));
			assets.add(source == null ? asset : asset.toBuilder().source(source).build());
		}
		if (!sources.isEmpty())
			throw new IllegalArgumentException("The workspace's plan has no asset at " + sources.keySet() + ": " + workspace);

		return new WorkspacePlanValidator(files).validate(WorkspacePlan.builder().assets(assets).build(), List.of())
				.assets();
	}

	/**
	 * Installs the plan's assets as declared.
	 */
	void install() {
		install(planned);
	}

	/**
	 * Installs assets: a text asset is written with its text filled in, a path asset is copied, a seeded one only when
	 * its target is missing, and a directory installed always replaces the target's directory.
	 *
	 * @param assets the assets to install
	 * @throws ProvisioningException when an asset's source is not a local path
	 */
	void install(@NotNull List<WorkspaceAsset> assets) {
		for (WorkspaceAsset asset : assets) {
			Path target = files.resolveRelative(workspace, asset.target(), "Asset target");
			if (asset.mode() == AssetInstallMode.SEED_ONCE && Files.exists(target)) continue;
			AssetSource source = asset.source();
			if (source.isText()) {
				files.write(text.apply(source.text()), workspace, asset.target());
				continue;
			}

			Path sourcePath = source.path();
			if (sourcePath == null) throw new ProvisioningException("Workspace asset source must be resolved to a local path: " + source);
			if (asset.mode() == AssetInstallMode.ALWAYS && Files.isDirectory(sourcePath))
				files.deleteAbsolute(target);
			files.copy(sourcePath, workspace, asset.target());
		}
	}
}
