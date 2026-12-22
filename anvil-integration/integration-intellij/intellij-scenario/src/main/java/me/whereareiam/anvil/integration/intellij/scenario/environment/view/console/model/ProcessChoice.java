package me.whereareiam.anvil.integration.intellij.scenario.environment.view.console.model;

import lombok.Value;
import me.whereareiam.anvil.tooling.api.process.type.ProcessRole;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * One entry of the console's process lists: a process, or what stands for none.
 */
@Value
public class ProcessChoice {
	/**
	 * Name of the process, or null for the entry that stands for none.
	 */
	@Nullable String name;

	/**
	 * What the entry is called in the list.
	 */
	@NotNull String displayName;

	/**
	 * Role the scenario declares, or null when it declares none.
	 */
	@Nullable ProcessRole role;

	/**
	 * Returns the choice of the named process.
	 *
	 * @param none returned when no process is named, or the choices no longer hold it
	 */
	public static @NotNull ProcessChoice of(
			@Nullable String name,
			@NotNull List<ProcessChoice> choices,
			@NotNull ProcessChoice none
	) {
		return choices.stream().filter(choice -> Objects.equals(choice.getName(), name)).findFirst().orElse(none);
	}

	@Override
	public @NotNull String toString() {
		return displayName;
	}
}
