package me.whereareiam.anvil.edition.java.data.registry.type;

import lombok.Getter;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Optional;

/**
 * A registry of the game whose entries Anvil carries by numeric ID, as packets name them: each knows its registry key,
 * as the vanilla server's data reports name it.
 */
@Getter
public enum VanillaRegistry {
	/**
	 * The entity types that spawn packets name, such as {@code minecraft:zombie}.
	 */
	ENTITY_TYPE("entity_type"),
	/**
	 * The status effects that effect packets name, such as {@code minecraft:speed}.
	 */
	MOB_EFFECT("mob_effect"),
	/**
	 * The menu types that opened screens name, such as {@code minecraft:generic_9x3}.
	 */
	MENU("menu"),
	/**
	 * The argument types of the command tree, such as {@code brigadier:bool}; a registry of the game since Minecraft
	 * 1.19, before which the command tree named them by key.
	 */
	COMMAND_ARGUMENT_TYPE("command_argument_type"),
	/**
	 * The items that item stacks name, such as {@code minecraft:diamond}.
	 */
	ITEM("item"),
	/**
	 * The sound events that sound packets name by ID, such as {@code minecraft:entity.player.levelup}.
	 */
	SOUND_EVENT("sound_event");

	/**
	 * The registry's key, such as {@code minecraft:entity_type}.
	 */
	private final @NotNull Key key;

	VanillaRegistry(@NotNull String path) {
		this.key = Key.minecraft(path);
	}

	/**
	 * Finds the registry a key names.
	 *
	 * @param key a registry key, such as {@code minecraft:menu}
	 * @return the registry, or empty when Anvil carries no registry of that key
	 */
	public static @NotNull Optional<VanillaRegistry> find(@NotNull Key key) {
		return Arrays.stream(values()).filter(registry -> registry.key.equals(key)).findFirst();
	}
}
