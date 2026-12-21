package me.whereareiam.anvil.edition.java.protocol.model.world;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.edition.java.protocol.type.world.CardinalLight;
import me.whereareiam.anvil.edition.java.protocol.type.world.Skybox;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The type of a dimension the server put the player in: the block heights its levels span, and what decides how the
 * client renders them, their sky and the shading of block faces. Releases before Minecraft 1.21.11 name sky and
 * shading together as the type's effects, which every release reports in this form; a type with a mod's own effects
 * has neither. From Minecraft 26.1 a type also names the world clock its day follows. Every release tells whether lava
 * is fast in the type's levels, which changes how its flow pushes the player.
 *
 * <pre>{@code
 * DimensionType nether = DimensionType.builder()
 *         .key(Key.minecraft("the_nether"))
 *         .skybox(Skybox.NONE)
 *         .cardinalLight(CardinalLight.NETHER)
 *         .minY(0)
 *         .height(256)
 *         .build();
 * }</pre>
 */
@Value
@Builder(toBuilder = true)
public class DimensionType {
	private static final Key OVERWORLD = Key.minecraft("overworld");
	private static final Key NETHER = Key.minecraft("the_nether");
	private static final Key END = Key.minecraft("the_end");
	private static final Map<Key, Effects> VANILLA_EFFECTS = Map.of(
			OVERWORLD, new Effects(Skybox.OVERWORLD, CardinalLight.DEFAULT),
			NETHER, new Effects(Skybox.NONE, CardinalLight.NETHER),
			END, new Effects(Skybox.END, CardinalLight.DEFAULT)
	);

	/**
	 * The block heights of every vanilla type from Minecraft 1.20.5 on, the first release whose server may leave a
	 * type's description to the client's own data pack, until Minecraft 26.3.
	 */
	private static final Map<Key, DimensionType> VANILLA = Map.of(
			OVERWORLD, withEffects(OVERWORLD, OVERWORLD, -64, 384),
			Key.minecraft("overworld_caves"), withEffects(Key.minecraft("overworld_caves"), OVERWORLD, -64, 384),
			NETHER, withEffects(NETHER, NETHER, 0, 256).toBuilder()
					.fastLava(true)
					.build(),
			END, withEffects(END, END, 0, 256)
	);

	/**
	 * The type's key in the {@code minecraft:dimension_type} registry, with its namespace, such as
	 * {@code minecraft:the_nether} or a data pack's {@code example:void}.
	 */
	@NotNull Key key;
	/**
	 * The sky the client draws, or {@code null} when the type has a mod's own effects.
	 */
	@Nullable Skybox skybox;
	/**
	 * The shading of block faces, or {@code null} for the same types as the skybox.
	 */
	@Nullable CardinalLight cardinalLight;
	/**
	 * The key of the world clock whose time is the level's time of day, such as {@code minecraft:overworld}, or
	 * {@code null} before Minecraft 26.1, which has no world clocks, and for a type without a clock, such as the
	 * nether's.
	 */
	@Nullable Key defaultClock;
	/**
	 * The lowest block height of a level of the type, such as {@code -64} for the overworld from Minecraft 1.18 on.
	 */
	int minY;
	/**
	 * The number of block heights a level of the type spans from {@link #minY()} up, a multiple of 16: {@code 384}
	 * for the overworld from Minecraft 1.18 on, and {@code 256} for every type before Minecraft 1.17, whose levels had
	 * no other height.
	 */
	int height;
	/**
	 * Whether lava is fast in the type's levels, as in the vanilla nether: it spreads farther and sooner, and its flow
	 * pushes an entity in it by {@code 0.007} rather than {@code 0.0023333333333333335} per tick, which the client
	 * moves its own player by. Releases before Minecraft 1.21.11 tell it by the type's {@code ultrawarm}, which also
	 * makes water evaporate; from Minecraft 1.21.11 by the type's {@code minecraft:gameplay/fast_lava} environment
	 * attribute. A timeline of the type that changes the attribute over time is not followed: this is the type's own
	 * value.
	 */
	boolean fastLava;

	/**
	 * Describes a type by the effects that releases before Minecraft 1.21.11 name.
	 *
	 * @param key the type's key
	 * @param effects the type's effects, such as {@code minecraft:the_nether}
	 * @param minY the lowest block height of the type's levels
	 * @param height the number of block heights the type's levels span
	 * @return the type, without a skybox or shading for a mod's own effects and with slow lava, which
	 * {@link #toBuilder()} changes for an {@code ultrawarm} type
	 */
	public static @NotNull DimensionType withEffects(
			@NotNull Key key,
			@NotNull Key effects,
			int minY,
			int height
	) {
		Effects vanilla = VANILLA_EFFECTS.get(effects);
		return DimensionType.builder()
				.key(key)
				.skybox(vanilla == null ? null : vanilla.skybox())
				.cardinalLight(vanilla == null ? null : vanilla.cardinalLight())
				.minY(minY)
				.height(height)
				.build();
	}

	/**
	 * Describes a vanilla type as a client from Minecraft 1.20.5 on knows it from its own data pack, which the server
	 * synchronized without its description because the client named that pack among those it knows.
	 *
	 * @param key the type's key
	 * @return the type without a world clock, with fast lava for the nether alone, or {@code null} when no vanilla type
	 * has that key
	 */
	public static @Nullable DimensionType known(@NotNull Key key) {
		return VANILLA.get(key);
	}

	/**
	 * The sky and shading a vanilla type's effects stand for.
	 */
	private record Effects(@NotNull Skybox skybox, @NotNull CardinalLight cardinalLight) {
	}
}
