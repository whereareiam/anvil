package me.whereareiam.anvil.workbench.remote.pairing.model;

import org.jetbrains.annotations.NotNull;

/**
 * Where an engine's scenarios run: on the engine's own machine, or on a workbench it paired with.
 *
 * <pre>{@code
 * String where = switch (pairings.defaultTarget()) {
 *     case WorkbenchTarget.Local local -> "this machine";
 *     case WorkbenchTarget.Paired paired -> "workbench '" + paired.name() + "'";
 * };
 * }</pre>
 */
public sealed interface WorkbenchTarget permits WorkbenchTarget.Local, WorkbenchTarget.Paired {
	/**
	 * The engine's own machine, through the local workbench.
	 */
	record Local() implements WorkbenchTarget {
	}

	/**
	 * A workbench the engine paired with.
	 *
	 * @param name name the engine knows the workbench by
	 */
	record Paired(@NotNull String name) implements WorkbenchTarget {
	}
}
