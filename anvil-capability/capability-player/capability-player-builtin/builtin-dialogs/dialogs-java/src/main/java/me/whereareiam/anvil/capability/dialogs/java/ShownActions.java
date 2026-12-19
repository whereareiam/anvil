package me.whereareiam.anvil.capability.dialogs.java;

import lombok.Value;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtTag;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The custom actions one player's worker keeps, so their payloads never leave it: those of the dialog the server
 * shows the player and of the dialog registry its current connection sent, each under the handle the capability's
 * custom action carries and a click names. Handles are unique for the player, across its connections, so a
 * click naming an action of a dialog or connection that is gone finds nothing. Methods synchronize on the instance,
 * since packets and clicks arrive on different threads.
 */
final class ShownActions {
	private final Map<Long, RetainedAction> shown = new HashMap<>();
	private final Map<Long, RetainedAction> registry = new HashMap<>();
	private long next;

	/**
	 * Keeps a custom action of the dialog the server shows until that dialog is gone.
	 *
	 * @param id the custom click's ID
	 * @param payload the payload or additions the action declared, or {@code null} for none
	 * @return the action's handle
	 */
	synchronized long retainShown(@NotNull Key id, @Nullable NbtTag payload) {
		return retain(shown, id, payload);
	}

	/**
	 * Keeps a custom action of a dialog of the dialog registry until a new registry replaces it or the connection
	 * ends.
	 *
	 * @param id the custom click's ID
	 * @param payload the payload or additions the action declared, or {@code null} for none
	 * @return the action's handle
	 */
	synchronized long retainRegistered(@NotNull Key id, @Nullable NbtTag payload) {
		return retain(registry, id, payload);
	}

	/**
	 * Releases the actions of the shown dialog, which the server replaced or cleared, or the client closed with every
	 * other screen.
	 */
	synchronized void releaseShown() {
		shown.clear();
	}

	/**
	 * Releases the actions of the dialog registry, which a new registry replaces.
	 */
	synchronized void releaseRegistry() {
		registry.clear();
	}

	/**
	 * Releases every action, as the connection that sent them ended.
	 */
	synchronized void releaseAll() {
		shown.clear();
		registry.clear();
	}

	/**
	 * Finds a kept action by its handle.
	 *
	 * @param handle the handle a click names
	 * @return the action
	 * @throws IllegalStateException when the action is no longer kept
	 */
	synchronized @NotNull RetainedAction find(long handle) {
		RetainedAction action = shown.containsKey(handle) ? shown.get(handle) : registry.get(handle);
		if (action != null) return action;

		throw new IllegalStateException("The pressed custom action " + handle
				+ " is no longer shown: the server replaced or cleared its dialog, or the connection that showed it ended");
	}

	private long retain(Map<Long, RetainedAction> actions, Key id, @Nullable NbtTag payload) {
		long handle = ++next;
		actions.put(handle, new RetainedAction(id, payload));

		return handle;
	}

	/**
	 * A kept custom action: its click ID and the payload or additions it declared, or {@code null} for none.
	 */
	@Value
	static class RetainedAction {
		@NotNull Key id;
		@Nullable NbtTag payload;
	}
}
