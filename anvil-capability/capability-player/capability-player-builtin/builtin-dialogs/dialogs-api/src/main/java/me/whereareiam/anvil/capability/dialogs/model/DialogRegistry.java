package me.whereareiam.anvil.capability.dialogs.model;

import lombok.Value;
import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.RegistryDialog;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The dialog registry a server sent, in registry order, through which references to registry dialogs are resolved.
 */
@Value
public class DialogRegistry {
	@NotNull List<RegistryDialog> dialogs;

	/**
	 * Creates a dialog registry.
	 *
	 * @param dialogs the registry's dialogs in registry order, so a registry ID indexes them; the registry keeps a copy
	 */
	public DialogRegistry(@NotNull List<RegistryDialog> dialogs) {
		this.dialogs = List.copyOf(dialogs);
	}

	/**
	 * Resolves the dialog a show-dialog packet refers to by registry ID, keeping the reference on it.
	 *
	 * @param dialog a dialog that carries only its registry ID
	 * @return the registry's dialog, or the reference with its registry name when the registry has no data for it
	 */
	public @NotNull Dialog resolve(@NotNull Dialog dialog) {
		Integer id = dialog.registryId();
		if (id == null || id < 0 || id >= dialogs.size()) return dialog;

		RegistryDialog entry = dialogs.get(id);
		Dialog known = entry.dialog();
		if (known == null) return dialog.toBuilder().registryName(entry.name()).build();

		return known.toBuilder().registryId(id).registryName(entry.name()).build();
	}

	/**
	 * Finds a registry dialog by its name.
	 *
	 * @param name registry name, such as {@code example:rules}
	 * @return the dialog, or {@code null} when the registry has no data for it
	 */
	public @Nullable Dialog find(@NotNull Key name) {
		for (int id = 0; id < dialogs.size(); id++) {
			RegistryDialog entry = dialogs.get(id);
			if (entry.name().equals(name) && entry.dialog() != null)
				return entry.dialog().toBuilder().registryId(id).registryName(name).build();
		}

		return null;
	}
}
