package me.whereareiam.anvil.edition.java.data.block.model;

import lombok.Value;
import me.whereareiam.anvil.edition.java.data.block.collision.model.CollisionShape;
import me.whereareiam.anvil.edition.java.data.block.type.BlockKind;
import me.whereareiam.anvil.edition.java.data.block.type.FluidType;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One block state of a protocol, identified by its global ID as chunk and block update packets carry it.
 *
 * <pre>{@code
 * BlockState state = registry.state(stateId);
 * boolean solid = !state.collision().isEmpty();
 * boolean wet = state.fluid() == FluidType.WATER;
 * }</pre>
 */
@Value
public class BlockState {
	/**
	 * The global block state ID.
	 */
	int id;
	/**
	 * The block the state belongs to.
	 */
	@NotNull BlockType block;
	/**
	 * The value of each of the block's properties, in the block's property order.
	 */
	@NotNull Map<String, String> properties;
	/**
	 * The state's collision shape; empty for no collision. It holds for every entity and position only where the
	 * block's {@link BlockType#collision() collision kind} is {@code FIXED}.
	 */
	@NotNull CollisionShape collision;
	/**
	 * The fluid the state holds: the block's own fluid, or water where the state is waterlogged.
	 */
	@NotNull FluidType fluid;

	/**
	 * Creates a block state.
	 *
	 * @param id         the global block state ID
	 * @param block      the block the state belongs to
	 * @param properties the value of each of the block's properties, in the block's property order; the state keeps a
	 *                   copy in that order
	 * @param collision  the state's collision shape; empty for no collision
	 * @param fluid      the fluid the state holds
	 */
	public BlockState(
			int id,
			@NotNull BlockType block,
			@NotNull Map<String, String> properties,
			@NotNull CollisionShape collision,
			@NotNull FluidType fluid
	) {
		this.id = id;
		this.block = block;
		this.properties = Collections.unmodifiableMap(new LinkedHashMap<>(properties));
		this.collision = collision;
		this.fluid = fluid;
	}

	/**
	 * Returns the value of one property.
	 *
	 * @param name property name, such as {@code half}
	 * @return the value, or empty when the block has no such property
	 */
	public @NotNull Optional<String> property(@NotNull String name) {
		return Optional.ofNullable(properties.get(name));
	}

	/**
	 * Reads a boolean property of the state.
	 *
	 * @param name property name, such as {@code open}
	 * @return whether the property is {@code true}; {@code false} when the block has no such property
	 * @throws IllegalStateException when the property is not boolean
	 */
	public boolean flag(@NotNull String name) {
		return block.property(name).map(property -> property.flag(properties.get(name))).orElse(false);
	}

	/**
	 * Reads an integer property of the state.
	 *
	 * @param name property name, such as {@code distance}
	 * @return the property's value, or empty when the block has no such property
	 * @throws IllegalStateException when the property is not an integer property
	 */
	public @NotNull OptionalInt number(@NotNull String name) {
		Optional<BlockProperty> property = block.property(name);
		if (property.isEmpty()) return OptionalInt.empty();

		return OptionalInt.of(property.get().number(properties.get(name)));
	}

	/**
	 * Tests whether the state is air, which chunks leave out and entities move through.
	 *
	 * @return whether the block is {@code air}, {@code cave_air} or {@code void_air}
	 */
	public boolean isAir() {
		return block.kind() == BlockKind.AIR;
	}
}
