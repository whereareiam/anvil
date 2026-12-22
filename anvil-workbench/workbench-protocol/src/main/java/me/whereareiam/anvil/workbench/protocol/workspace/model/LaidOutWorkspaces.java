package me.whereareiam.anvil.workbench.protocol.workspace.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Value;
import me.whereareiam.anvil.environment.provisioning.workspace.api.model.WorkspaceLayout;
import me.whereareiam.anvil.workbench.protocol.model.WorkbenchAnswer;
import org.jetbrains.annotations.NotNull;

/**
 * The layout of a scenario run on the workbench, the answer to {@link LayoutWorkspaces}. It crosses the wire as the
 * layout itself.
 */
@Value
public class LaidOutWorkspaces implements WorkbenchAnswer {
	/**
	 * The run's layout below the work root.
	 */
	@JsonValue
	@NotNull WorkspaceLayout layout;

	/**
	 * Creates the answer from the layout the wire carries.
	 *
	 * @param layout the run's layout
	 */
	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	public LaidOutWorkspaces(@NotNull WorkspaceLayout layout) {
		this.layout = layout;
	}
}
