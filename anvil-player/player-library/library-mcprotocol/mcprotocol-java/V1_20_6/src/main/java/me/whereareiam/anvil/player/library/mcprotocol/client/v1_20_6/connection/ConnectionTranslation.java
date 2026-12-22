package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.connection;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.configuration.model.RegistryEntry;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtNumber;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtTag;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.player.type.GameMode;
import me.whereareiam.anvil.edition.java.protocol.world.model.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.world.model.Level;
import me.whereareiam.anvil.edition.java.protocol.world.type.CardinalLight;
import me.whereareiam.anvil.edition.java.protocol.world.type.Skybox;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.type.BooleanModifier;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.configuration.SynchronizedRegistries;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerSpawnInfo;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRespawnPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundStartConfigurationPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;

/**
 * The moments the MCProtocolLib releases from 1.20.5 on join a level, respawn and return to the configuration phase.
 * A login and a respawn name the game mode the player is in. These releases name the dimension type by its ID in the
 * {@code minecraft:dimension_type} registry, which the translation looks up in the connection's
 * {@link SynchronizedRegistries}. A vanilla type arrives without its description when the client named the vanilla
 * core pack among those it knows, and the client takes it from its own data pack, as
 * {@link DimensionType#known(Key)} describes it. A description gives the type's block heights, names
 * its effects before Minecraft 1.21.11 and its skybox and shading from then on; one without either takes the
 * overworld's. From Minecraft 26.1 it also names the world clock its day follows. Each release's
 * {@code ConnectionPackets} names the clock of a vanilla type sent without its description, and reads whether a
 * described type's lava is fast where the release keeps it: the type's {@code ultrawarm} before Minecraft 1.21.11, its
 * {@code minecraft:gameplay/fast_lava} environment attribute from then on.
 *
 * <p>A type the configuration did not list, a description without block heights or its release's fast lava, and a
 * type without its description that no vanilla client knows break the protocol: a vanilla client cannot read the
 * packet and disconnects, and the translation throws, which makes MCProtocolLib disconnect the session as well.</p>
 */
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class ConnectionTranslation implements PacketTranslation<Packet> {
	private static final Key DIMENSION_TYPES = Key.minecraft("dimension_type");
	private static final Key FAST_LAVA = Key.minecraft("gameplay/fast_lava");
	private static final Key OVERWORLD = Key.minecraft("overworld");
	private static final Key THE_END = Key.minecraft("the_end");
	/**
	 * The world clock each vanilla type with a clock follows from Minecraft 26.1 on: the overworld's types the
	 * overworld's clock, the end's the end's; the nether's has none.
	 */
	private static final Map<Key, Key> VANILLA_CLOCKS = Map.of(
			OVERWORLD, OVERWORLD,
			Key.minecraft("overworld_caves"), OVERWORLD,
			THE_END, THE_END
	);

	private final @NotNull SynchronizedRegistries registries;
	private final @NotNull ConnectionLevel level;

	@Override
	public final @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(ClientboundLogin.class, ClientboundRespawn.class, ClientboundStartConfiguration.class);
	}

	@Override
	public final @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		return switch (packet) {
			case ClientboundLoginPacket login -> {
				PlayerSpawnInfo spawn = login.getCommonPlayerSpawnInfo();
				yield entered(ClientboundLogin.builder()
						.entityId(new EntityId(login.getEntityId()))
						.levels(Arrays.stream(login.getWorldNames())
								.map(name -> Key.parse(name.asString())).toList())
						.hardcore(login.isHardcore())
						.dimension(Key.parse(spawn.getWorldName().asString()))
						.dimensionType(type(spawn.getDimension()))
						.gameMode(gameMode(spawn.getGameMode()))
						.debug(spawn.isDebug())
						.flat(spawn.isFlat())
						.showDeathScreen(login.isEnableRespawnScreen())
						.build());
			}
			case ClientboundRespawnPacket respawn -> {
				PlayerSpawnInfo spawn = respawn.getCommonPlayerSpawnInfo();
				yield entered(ClientboundRespawn.builder()
						.dimension(Key.parse(spawn.getWorldName().asString()))
						.dimensionType(type(spawn.getDimension()))
						.gameMode(gameMode(spawn.getGameMode()))
						.debug(spawn.isDebug())
						.flat(spawn.isFlat())
						.build());
			}
			case ClientboundStartConfigurationPacket ignored -> new ClientboundStartConfiguration();
			default -> null;
		};
	}

	@Override
	public final @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		return null;
	}

	/**
	 * Records the level a login names for the connection's other translations.
	 */
	private ClientboundLogin entered(ClientboundLogin login) {
		level.enter(new Level(login.dimension(), login.dimensionType()));
		return login;
	}

	/**
	 * Records the level a respawn names for the connection's other translations.
	 */
	private ClientboundRespawn entered(ClientboundRespawn respawn) {
		level.enter(new Level(respawn.dimension(), respawn.dimensionType()));
		return respawn;
	}

	/**
	 * Names the world clock of a vanilla type the server sent without its description.
	 *
	 * @param type the type's key
	 * @return the clock's key, or {@code null} before Minecraft 26.1, which has no world clocks
	 */
	protected @Nullable Key knownClock(@NotNull Key type) {
		return null;
	}

	/**
	 * Reads whether lava is fast in the levels of a type the server described, where the release keeps it.
	 *
	 * @param key the type's key
	 * @param description the type's description
	 * @return whether the type's lava is fast
	 * @throws IllegalStateException when the description lacks or breaks what the release reads, which a vanilla
	 * client cannot read either
	 */
	protected abstract boolean fastLava(@NotNull Key key, @NotNull NbtCompound description);

	/**
	 * Reads a type's {@code ultrawarm} flag, which makes its lava fast before Minecraft 1.21.11 and which every type of
	 * those releases names.
	 *
	 * @param key the type's key
	 * @param description the type's description
	 * @return whether the type is ultrawarm
	 * @throws IllegalStateException when the description has no such number
	 */
	protected static boolean ultrawarm(@NotNull Key key, @NotNull NbtCompound description) {
		return description.number("ultrawarm")
				.map(NbtNumber::asBoolean)
				.orElseThrow(() -> new IllegalStateException("The server described the dimension type " + key
						+ " without its ultrawarm"));
	}

	/**
	 * Reads a type's {@code minecraft:gameplay/fast_lava} environment attribute from Minecraft 1.21.11 on, as the
	 * client's dimension layer applies it to the attribute's default, {@code false}: a value replaces the default, an
	 * entry with a {@code modifier} and its {@code argument} combines them, and a type without the attribute keeps the
	 * default. The client reads an attribute named without a namespace as one in {@code minecraft}'s.
	 *
	 * @param key the type's key
	 * @param description the type's description
	 * @return whether the type's lava is fast
	 * @throws IllegalStateException when the attribute is neither a boolean nor a boolean modifier entry
	 */
	protected static boolean fastLavaAttribute(@NotNull Key key, @NotNull NbtCompound description) {
		NbtCompound attributes = description.compound("attributes").orElse(NbtCompound.EMPTY);
		NbtTag entry = attribute(attributes);
		if (entry == null) return false;
		if (entry instanceof NbtNumber value) return value.asBoolean();
		if (!(entry instanceof NbtCompound modified))
			throw new IllegalStateException("The server described the dimension type " + key + " with a fast_lava "
					+ "attribute that is no boolean");

		String name = modified.string("modifier").map(NbtString::value).orElse(null);
		NbtNumber argument = modified.number("argument").orElse(null);
		if (name == null || argument == null)
			throw new IllegalStateException("The server described the dimension type " + key + " with a fast_lava "
					+ "modifier without its operation or argument");

		BooleanModifier modifier = BooleanModifier.named(name);
		if (modifier == null)
			throw new IllegalStateException("The server described the dimension type " + key
					+ " with the fast_lava modifier " + name + ", which no boolean attribute has");

		return modifier.apply(false, argument.asBoolean());
	}

	/**
	 * Finds the fast lava attribute among a type's attributes, which the server names with or without its namespace.
	 */
	private static @Nullable NbtTag attribute(@NotNull NbtCompound attributes) {
		NbtTag named = attributes.get(FAST_LAVA.toString());
		return named != null ? named : attributes.get(FAST_LAVA.path());
	}

	/**
	 * Names the world clock of a vanilla type from Minecraft 26.1 on: the overworld's types follow the overworld's
	 * clock, the end's the end's, and the nether's none.
	 *
	 * @param type the type's key
	 * @return the clock's key, or {@code null} for a type without a clock or no vanilla type
	 */
	protected static @Nullable Key vanillaClock(@NotNull Key type) {
		return VANILLA_CLOCKS.get(type);
	}

	/**
	 * Translates the game mode the server puts the player in, which every release from 1.20.5 on names alike.
	 */
	private static @NotNull GameMode gameMode(
			org.geysermc.mcprotocollib.protocol.data.game.entity.player.@NotNull GameMode gameMode
	) {
		return switch (gameMode) {
			case SURVIVAL -> GameMode.SURVIVAL;
			case CREATIVE -> GameMode.CREATIVE;
			case ADVENTURE -> GameMode.ADVENTURE;
			case SPECTATOR -> GameMode.SPECTATOR;
		};
	}

	private @NotNull DimensionType type(int id) {
		RegistryEntry entry = registries.entry(DIMENSION_TYPES, id);
		if (entry == null)
			throw new IllegalStateException("The server sent the dimension type " + id
					+ ", which its configuration did not list");

		NbtCompound description = entry.data();
		Key key = entry.key();

		return description == null ? known(key) : described(key, description);
	}

	/**
	 * Describes a vanilla type the server left to the client's own data pack, with its world clock from Minecraft 26.1.
	 */
	private @NotNull DimensionType known(@NotNull Key key) {
		DimensionType known = DimensionType.known(key);
		if (known == null)
			throw new IllegalStateException("The server sent the dimension type " + key + " without its description, "
					+ "which only a vanilla type may lack");

		return known.toBuilder().defaultClock(knownClock(key)).build();
	}

	/**
	 * Describes a type by its skybox and shading from Minecraft 1.21.11 on and by its effects before, with its block
	 * heights, whether its lava is fast and, from Minecraft 26.1, its world clock.
	 */
	private @NotNull DimensionType described(@NotNull Key key, @NotNull NbtCompound description) {
		int minY = integer(key, description, "min_y");
		int height = integer(key, description, "height");
		boolean fastLava = fastLava(key, description);
		String effects = string(description, "effects");
		if (effects != null && !description.contains("skybox"))
			return DimensionType.withEffects(key, Key.parse(effects), minY, height).toBuilder()
					.fastLava(fastLava)
					.build();

		String skybox = string(description, "skybox");
		String cardinalLight = string(description, "cardinal_light");

		return DimensionType.builder()
				.key(key)
				.skybox(Skybox.named(skybox == null ? "overworld" : skybox))
				.cardinalLight(CardinalLight.named(cardinalLight == null ? "default" : cardinalLight))
				.defaultClock(parsed(string(description, "default_clock")))
				.minY(minY)
				.height(height)
				.fastLava(fastLava)
				.build();
	}

	private static int integer(@NotNull Key key, @NotNull NbtCompound description, @NotNull String field) {
		return description.number(field)
				.map(number -> number.number().intValue())
				.orElseThrow(() -> new IllegalStateException("The server described the dimension type " + key
						+ " without its " + field));
	}

	private static @Nullable Key parsed(@Nullable String key) {
		return key == null ? null : Key.parse(key);
	}

	private static @Nullable String string(@NotNull NbtCompound description, @NotNull String field) {
		return description.string(field).map(NbtString::value).orElse(null);
	}
}
