package me.whereareiam.anvil.capability.dialogs.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The type of a dialog, which decides its buttons, as the server names it by key: the types of Minecraft's dialogs
 * and {@link #OTHER} for every other type, such as a mod's, whose key the {@code Dialog} keeps beside it.
 *
 * <pre>{@code
 * DialogType notice = DialogType.of(Key.minecraft("notice"));    // NOTICE
 * DialogType modded = DialogType.of(Key.of("example", "wizard")); // OTHER
 * }</pre>
 */
@Getter
@RequiredArgsConstructor
public enum DialogType {
	/**
	 * {@code minecraft:notice}: a message with one button.
	 */
	NOTICE(Key.minecraft("notice")),
	/**
	 * {@code minecraft:confirmation}: a question with a yes and a no button.
	 */
	CONFIRMATION(Key.minecraft("confirmation")),
	/**
	 * {@code minecraft:multi_action}: any number of buttons and an exit button.
	 */
	MULTI_ACTION(Key.minecraft("multi_action")),
	/**
	 * {@code minecraft:server_links}: a button for each link the server sent and an exit button.
	 */
	SERVER_LINKS(Key.minecraft("server_links")),
	/**
	 * {@code minecraft:dialog_list}: a button for each dialog it lists and an exit button.
	 */
	DIALOG_LIST(Key.minecraft("dialog_list")),
	/**
	 * Any other type, whose buttons are its actions followed by its exit action.
	 */
	OTHER(null);

	private static final Map<Key, DialogType> BY_KEY = Arrays.stream(values())
			.filter(type -> type.key != null)
			.collect(Collectors.toUnmodifiableMap(DialogType::key, Function.identity()));

	/**
	 * The type's key, or {@code null} for {@link #OTHER}.
	 */
	private final @Nullable Key key;

	/**
	 * Returns the type of a key.
	 *
	 * @param key the type's key as the server names it, such as {@code minecraft:notice}
	 * @return the type, or {@link #OTHER} for a key none of the others has
	 */
	public static @NotNull DialogType of(@NotNull Key key) {
		return BY_KEY.getOrDefault(key, OTHER);
	}
}
