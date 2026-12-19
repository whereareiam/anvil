package me.whereareiam.anvil.workbench.remote.pairing;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.workbench.remote.pairing.model.WorkbenchTarget;
import org.jetbrains.annotations.NotNull;

/**
 * Reads the name of a workbench, as {@code anvil.workbench}, {@code ANVIL_WORKBENCH} and the pairing commands give
 * it, into the target it names: {@value #LOCAL} names the engine's own machine, every other name a paired workbench.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorkbenchTargetMapper {
	/**
	 * Name of the engine's own machine.
	 */
	public static final String LOCAL = "local";

	/**
	 * Returns the target a name names.
	 *
	 * @param name workbench name, or {@value #LOCAL}
	 * @return the engine's own machine for {@value #LOCAL}, else the paired workbench of that name
	 */
	public static @NotNull WorkbenchTarget target(@NotNull String name) {
		if (name.equals(LOCAL)) return new WorkbenchTarget.Local();

		return new WorkbenchTarget.Paired(name);
	}
}
