package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.entity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.entity.model.CustomName;
import me.whereareiam.anvil.edition.java.protocol.entity.model.CustomNameVisible;
import me.whereareiam.anvil.edition.java.protocol.entity.model.DisplayText;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityDataValue;
import me.whereareiam.anvil.edition.java.protocol.entity.model.SharedFlags;
import me.whereareiam.anvil.edition.java.protocol.entity.model.ShownItem;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.type.EntityDataField;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.inventory.ItemTranslator;
import net.kyori.adventure.text.Component;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.BooleanEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Reads the entity data values the protocol models from the values the MCProtocolLib releases from 1.20.5 on decode,
 * which keep their kinds: the shared flags as a byte, the custom name as an optional component, the shown item as a
 * stack and a display's text as a component. Each release's table says which index carries which value.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EntityDataValues {
	/**
	 * Reads the value an index carries; a value of another kind than the table names, which only a server of another
	 * release sends, is left out.
	 *
	 * @param field what the index carries for the entity's type
	 * @param entry the entry the library decoded
	 * @param text translates the release's text components
	 * @param items translates the release's item stacks
	 * @return the protocol's value, or {@code null} when the value is of another kind
	 */
	public static @Nullable EntityDataValue value(
			@NotNull EntityDataField field,
			@NotNull EntityMetadata<?, ?> entry,
			@NotNull ComponentTranslator text,
			@NotNull ItemTranslator items
	) {
		return switch (field) {
			case SHARED_FLAGS -> entry instanceof ByteEntityMetadata flags ? SharedFlags.of(flags.getPrimitiveValue()) : null;
			case CUSTOM_NAME -> entry.getValue() instanceof Optional<?> name ? customName(name, text) : null;
			case CUSTOM_NAME_VISIBLE -> entry instanceof BooleanEntityMetadata visible
					? new CustomNameVisible(visible.getPrimitiveValue())
					: null;
			case SHOWN_ITEM -> shownItem(entry, items);
			case DISPLAY_TEXT -> entry.getValue() instanceof Component component
					? new DisplayText(text.translate(component).plain())
					: null;
		};
	}

	private static @Nullable ShownItem shownItem(EntityMetadata<?, ?> entry, ItemTranslator items) {
		return switch (entry.getValue()) {
			case null -> new ShownItem(items.item(null));
			case ItemStack stack -> new ShownItem(items.item(stack));
			default -> null;
		};
	}

	private static @Nullable CustomName customName(Optional<?> name, ComponentTranslator text) {
		if (name.isEmpty()) return new CustomName(null);
		if (!(name.get() instanceof Component component)) return null;

		return new CustomName(text.translate(component).plain());
	}
}
