package me.whereareiam.anvil.capability.dialogs.action.model;

/**
 * The action a dialog button runs, as Minecraft's dialogs declare it, each with what it carries. Commands and custom
 * clicks reach the server; the other actions stay on the client, and opening a dialog replaces the one the button
 * belongs to.
 *
 * <pre>{@code
 * String does = switch (button.action()) {
 *     case RunCommandAction run -> "runs /" + run.command();
 *     case ShowRegistryDialogAction show -> "opens " + show.name();
 *     default -> "does something else";
 * };
 * }</pre>
 */
public sealed interface DialogAction permits RunCommandAction, DynamicRunCommandAction, SuggestCommandAction,
		OpenUrlAction, CopyToClipboardAction, ChangePageAction, ShowDialogAction, ShowRegistryDialogAction,
		CustomAction, DynamicCustomAction, UnknownAction {
}
