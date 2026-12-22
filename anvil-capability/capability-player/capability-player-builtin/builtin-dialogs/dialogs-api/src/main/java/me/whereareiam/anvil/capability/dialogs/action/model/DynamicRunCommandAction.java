package me.whereareiam.anvil.capability.dialogs.action.model;

import lombok.Value;
import org.jetbrains.annotations.NotNull;

/**
 * Runs the command built from a template, in which each {@code $(key)} is replaced with the value of the input with
 * that key.
 */
@Value
public class DynamicRunCommandAction implements DialogAction {
	/**
	 * The template, such as {@code /pay $(player) $(amount)}.
	 */
	@NotNull String template;
}
