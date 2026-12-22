package me.whereareiam.anvil.edition.java.protocol.entity.state.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * One attribute of an entity as the server sent it: its base value and every modifier on it, which together give the
 * value the game uses.
 */
@Value
public class AttributeSnapshot {
	/**
	 * The attribute's key in the names of Minecraft 1.21.2, such as {@code minecraft:movement_speed}; releases before
	 * name it with a {@code generic.} or {@code player.} prefix, which they report without.
	 */
	@NotNull Key attribute;
	/**
	 * The attribute's base value.
	 */
	double base;
	/**
	 * The modifiers on the attribute, in the order the server sent them.
	 */
	@NotNull List<AttributeModifier> modifiers;

	/**
	 * Creates an attribute as the server sent it.
	 *
	 * @param attribute the attribute's key in the names of Minecraft 1.21.2, such as {@code minecraft:movement_speed}
	 * @param base      the attribute's base value
	 * @param modifiers the modifiers on the attribute, in the order the server sent them; the snapshot keeps a copy
	 */
	public AttributeSnapshot(@NotNull Key attribute, double base, @NotNull List<AttributeModifier> modifiers) {
		this.attribute = attribute;
		this.base = base;
		this.modifiers = List.copyOf(modifiers);
	}
}
