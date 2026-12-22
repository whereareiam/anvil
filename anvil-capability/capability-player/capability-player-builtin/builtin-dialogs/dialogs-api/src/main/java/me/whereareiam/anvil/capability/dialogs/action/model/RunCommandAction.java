package me.whereareiam.anvil.capability.dialogs.action.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Runs a command, which the client checks against its command tree first.
 */
@Value
public class RunCommandAction implements DialogAction {
	/**
	 * The command as the action declares it, such as {@code /spawn}.
	 */
	@NotNull String command;
}
