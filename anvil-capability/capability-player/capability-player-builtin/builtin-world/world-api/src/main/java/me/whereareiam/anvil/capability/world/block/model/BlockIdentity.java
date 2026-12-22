package me.whereareiam.anvil.capability.world.block.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * What a block state is by name: the block, with its namespace, and the values of the block's properties in that
 * state, as the game names them in commands, such as {@code minecraft:oak_door} with {@code open=true}.
 */
@Value
public class BlockIdentity {
	/**
	 * The block's key, such as {@code minecraft:stone}.
	 */
	@NotNull Key name;
	/**
	 * Each property of the block, by name, with its value in this state; empty for a block without properties.
	 */
	@NotNull Map<String, String> properties;
	/**
	 * Whether the state is one of air's, which the game treats as no block.
	 */
	boolean air;

	/**
	 * Creates the identity of a block state.
	 *
	 * @param name       the block's name with its namespace, such as {@code minecraft:stone}
	 * @param properties each property of the block, by name, with its value in this state, in the block's property
	 *                   order; the identity keeps a copy in that order
	 * @param air        whether the state is one of air's
	 */
	public BlockIdentity(@NotNull Key name, @NotNull Map<String, String> properties, boolean air) {
		this.name = name;
		this.properties = Collections.unmodifiableMap(new LinkedHashMap<>(properties));
		this.air = air;
	}

	/**
	 * Returns the value of one property in this state.
	 *
	 * @param name the property's name, such as {@code facing}
	 * @return its value, or empty when the block has no such property
	 */
	public @NotNull Optional<String> property(@NotNull String name) {
		return Optional.ofNullable(properties.get(name));
	}
}
