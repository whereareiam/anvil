package me.whereareiam.anvil.workbench.protocol.workspace.model;

import lombok.Value;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;

/**
 * Lays out a scenario run below a root.
 */
@Value
public class LayoutWorkspaces implements WorkspaceProvisioningRequest<LaidOutWorkspaces> {
	/**
	 * Work root on the workbench.
	 */
	@NotNull Path root;

	/**
	 * The scenario.
	 */
	@NotNull AnvilScenario scenario;

	@Override
	public @NotNull Class<LaidOutWorkspaces> responseType() {
		return LaidOutWorkspaces.class;
	}
}
