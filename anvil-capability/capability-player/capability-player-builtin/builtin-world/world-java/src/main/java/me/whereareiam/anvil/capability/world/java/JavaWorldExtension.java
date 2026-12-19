package me.whereareiam.anvil.capability.world.java;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.capability.world.channel.WorldChannel;
import me.whereareiam.anvil.capability.world.model.environment.Clock;
import me.whereareiam.anvil.capability.world.model.environment.SpawnPoint;
import me.whereareiam.anvil.capability.world.model.environment.Weather;
import me.whereareiam.anvil.capability.world.model.environment.WorldBorder;
import me.whereareiam.anvil.capability.world.model.environment.WorldState;
import me.whereareiam.anvil.capability.world.model.environment.WorldTime;
import me.whereareiam.anvil.capability.world.model.level.DimensionChange;
import me.whereareiam.anvil.capability.world.model.level.Level;
import me.whereareiam.anvil.capability.world.model.level.ServerLevels;
import me.whereareiam.anvil.capability.world.type.Environment;
import me.whereareiam.anvil.capability.world.type.LevelGeneration;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.model.world.BlockPosition;
import me.whereareiam.anvil.edition.java.protocol.model.world.ClockState;
import me.whereareiam.anvil.edition.java.protocol.model.world.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundRespawn;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundGameEvent;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundSetDefaultSpawnPosition;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundSetTime;
import me.whereareiam.anvil.edition.java.protocol.packet.world.border.ClientboundInitializeBorder;
import me.whereareiam.anvil.edition.java.protocol.packet.world.border.ClientboundSetBorderCenter;
import me.whereareiam.anvil.edition.java.protocol.packet.world.border.ClientboundSetBorderLerpSize;
import me.whereareiam.anvil.edition.java.protocol.packet.world.border.ClientboundSetBorderSize;
import me.whereareiam.anvil.edition.java.protocol.packet.world.border.ClientboundSetBorderWarningDelay;
import me.whereareiam.anvil.edition.java.protocol.packet.world.border.ClientboundSetBorderWarningDistance;
import me.whereareiam.anvil.edition.java.protocol.type.world.CardinalLight;
import me.whereareiam.anvil.edition.java.protocol.type.world.Skybox;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Installs the built-in world capability for players that speak the Java Edition protocol: it emits the server each
 * join of the player's current connection names, the level each join and respawn puts the player in, together with
 * the dimension it was in, and the dimension the connection was in when it ends. Each connection starts in no level.
 *
 * <p>It also emits the whole world state each time the connection is told about the time, the weather, the world
 * border or the spawn point, as the client keeps them: a join starts a fresh state, a respawn into another dimension
 * starts a level with clear weather and no border yet, and the end of the connection empties the state. From
 * Minecraft 26.1 the time of day is the time of the clock the level's dimension type follows; before, the server
 * sends it. A spawn point of a release that names no level is in the level the player is in.</p>
 *
 * <p>The player keeps the chunks the server sends it from the moment the world binds, as a vanilla client does, so the
 * host can read its blocks and watch areas of them through {@link WorldBlocks}.</p>
 */
public final class JavaWorldExtension implements WorkerExtension<NoNativeSession> {
	/**
	 * The border of a level the server has not described yet, as the game starts one.
	 */
	private static final WorldBorder DEFAULT_BORDER = WorldBorder.builder()
			.size(5.9999968E7)
			.lerpFrom(5.9999968E7)
			.absoluteMaxSize(29999984)
			.warningBlocks(5)
			.warningTime(15)
			.build();

	@Override
	public @NotNull String id() {
		return WorldChannel.ID;
	}

	@Override
	public @NotNull Class<NoNativeSession> nativeSessionType() {
		return NoNativeSession.class;
	}

	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext<NoNativeSession> player, @NotNull OperationRegistry operations) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		Dimension dimension = new Dimension(player);
		WorldBlocks blocks = new WorldBlocks(player, protocol);
		blocks.register(operations);

		Subscription connections = player.bindConnection(() -> dimension::left);
		Subscription binding = Subscription.all(
				protocol.listen(ClientboundLogin.class, dimension::joined),
				protocol.listen(ClientboundRespawn.class, dimension::respawned),
				protocol.listen(ClientboundSetTime.class, dimension::time),
				protocol.listen(ClientboundGameEvent.class, dimension::event),
				protocol.listen(ClientboundInitializeBorder.class, dimension::border),
				protocol.listen(ClientboundSetBorderCenter.class, center -> dimension.border(border -> border.toBuilder()
						.centerX(center.centerX())
						.centerZ(center.centerZ())
						.build())),
				protocol.listen(ClientboundSetBorderLerpSize.class, lerp -> dimension.border(border -> border.toBuilder()
						.size(lerp.newSize())
						.lerpFrom(lerp.oldSize())
						.lerpTicks(lerp.lerpTime())
						.build())),
				protocol.listen(ClientboundSetBorderSize.class, size -> dimension.border(border -> border.toBuilder()
						.size(size.size())
						.lerpFrom(size.size())
						.lerpTicks(0)
						.build())),
				protocol.listen(ClientboundSetBorderWarningDelay.class, delay -> dimension.border(border -> border.toBuilder()
						.warningTime(delay.warningDelay())
						.build())),
				protocol.listen(ClientboundSetBorderWarningDistance.class, distance -> dimension.border(border -> border.toBuilder()
						.warningBlocks(distance.warningBlocks())
						.build())),
				protocol.listen(ClientboundSetDefaultSpawnPosition.class, dimension::spawn),
				blocks.listen(),
				dimension::discard,
				connections
		);

		return binding::close;
	}

	/**
	 * The level the player's current connection is in and what the connection was told about the world around it. The
	 * packet thread of the connection enters levels and changes the state, while the connection's end may arrive from
	 * another thread.
	 */
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	private static final class Dimension {
		private final PlayerBindingContext<NoNativeSession> player;
		private @Nullable Level current;
		private @Nullable DimensionType type;
		private boolean observed = true;

		private WorldState state = WorldState.EMPTY;
		private @Nullable ClientboundSetTime lastTime;
		private final Map<Key, Clock> clocks = new LinkedHashMap<>();

		private synchronized void joined(ClientboundLogin login) {
			lastTime = null;
			clocks.clear();
			state = WorldState.EMPTY;
			if (observed)
				player.emit(WorldChannel.SERVER, ServerLevels.builder()
						.hardcore(login.hardcore())
						.levels(login.levels())
						.build());
			entered(login.dimension(), login.dimensionType(), login.debug(), login.flat());
		}

		private synchronized void respawned(ClientboundRespawn respawn) {
			entered(respawn.dimension(), respawn.dimensionType(), respawn.debug(), respawn.flat());
		}

		private void entered(Key dimension, DimensionType type, boolean debug, boolean flat) {
			if (!observed) return;

			var levelType = new me.whereareiam.anvil.capability.world.model.level.DimensionType(type.key(),
					environment(type), type.minY(), type.height());
			Level level = new Level(dimension, levelType, generation(debug, flat));
			player.emit(WorldChannel.DIMENSION, new DimensionChange(current == null ? null : current.dimension(),
					dimension, level));
			boolean anotherLevel = current == null || !current.dimension().equals(dimension);
			current = level;
			this.type = type;

			WorldState.WorldStateBuilder next = state.toBuilder().time(time());
			if (anotherLevel) next.weather(Weather.CLEAR).border(null);
			emit(next.build());
		}

		private synchronized void time(ClientboundSetTime time) {
			if (!observed || current == null) return;

			lastTime = time;
			for (Map.Entry<Key, ClockState> update : time.clockUpdates().entrySet())
				clocks.put(update.getKey(), new Clock(update.getValue().totalTicks(), update.getValue().rate()));
			emit(state.toBuilder().time(time()).build());
		}

		/**
		 * Tells the time of the level the player is in: the time of day the server sent before Minecraft 26.1, and from
		 * then the time of the clock the level's dimension type follows.
		 */
		private @Nullable WorldTime time() {
			ClientboundSetTime time = lastTime;
			if (time == null) return null;
			if (time.dayTime() != null)
				return WorldTime.builder()
						.gameTime(time.gameTime())
						.dayTime(time.dayTime())
						.advancing(time.tickDayTime())
						.build();

			Key clockKey = type == null ? null : type.defaultClock();
			Clock clock = clockKey == null ? null : clocks.get(clockKey);

			return WorldTime.builder()
					.gameTime(time.gameTime())
					.dayTime(clock == null ? null : clock.ticks())
					.advancing(clock != null && clock.rate() != 0)
					.clocks(clocks)
					.build();
		}

		/**
		 * Follows the weather events as the client does: the rain and thunder levels, and a rain level that starting or
		 * stopping rain resets to where the following changes begin. Other game events leave the world as it is.
		 */
		private synchronized void event(ClientboundGameEvent event) {
			if (!observed || current == null) return;

			Weather weather = state.weather() == null ? Weather.CLEAR : state.weather();
			Weather next = switch (event.event()) {
				case START_RAINING -> weather.toBuilder().rainLevel(0).build();
				case STOP_RAINING -> weather.toBuilder().rainLevel(1).build();
				case RAIN_LEVEL_CHANGE -> weather.toBuilder().rainLevel(event.value()).build();
				case THUNDER_LEVEL_CHANGE -> weather.toBuilder().thunderLevel(event.value()).build();
				default -> null;
			};
			if (next != null) emit(state.toBuilder().weather(next).build());
		}

		private synchronized void border(ClientboundInitializeBorder border) {
			if (!observed || current == null) return;

			emit(state.toBuilder().border(WorldBorder.builder()
					.centerX(border.centerX())
					.centerZ(border.centerZ())
					.size(border.newSize())
					.lerpFrom(border.oldSize())
					.lerpTicks(border.lerpTime())
					.absoluteMaxSize(border.absoluteMaxSize())
					.warningBlocks(border.warningBlocks())
					.warningTime(border.warningTime())
					.build()).build());
		}

		/**
		 * Changes a part of the level's border, which starts as the game's default border when the server changes a
		 * part before describing the whole border.
		 */
		private synchronized void border(UnaryOperator<WorldBorder> change) {
			if (!observed || current == null) return;

			WorldBorder border = state.border() == null ? DEFAULT_BORDER : state.border();
			emit(state.toBuilder().border(change.apply(border)).build());
		}

		private synchronized void spawn(ClientboundSetDefaultSpawnPosition spawn) {
			if (!observed || current == null) return;

			BlockPosition position = spawn.position();
			emit(state.toBuilder().spawn(SpawnPoint.builder()
					.dimension(spawn.dimension() == null ? current.dimension() : spawn.dimension())
					.x(position.x())
					.y(position.y())
					.z(position.z())
					.yaw(spawn.yaw())
					.pitch(spawn.pitch())
					.build()).build());
		}

		private void emit(WorldState next) {
			state = next;
			player.emit(WorldChannel.STATE, next);
		}

		private synchronized void left() {
			Level left = current;
			current = null;
			type = null;
			lastTime = null;
			clocks.clear();

			boolean known = state != WorldState.EMPTY;
			state = WorldState.EMPTY;
			if (!observed) return;
			if (known) player.emit(WorldChannel.STATE, WorldState.EMPTY);
			if (left != null) player.emit(WorldChannel.LEFT, left.dimension());
		}

		/**
		 * Stops emitting, for a player whose world is no longer observed.
		 */
		private synchronized void discard() {
			observed = false;
			current = null;
			state = WorldState.EMPTY;
		}

		private static LevelGeneration generation(boolean debug, boolean flat) {
			if (debug) return LevelGeneration.DEBUG;

			return flat ? LevelGeneration.FLAT : LevelGeneration.NORMAL;
		}

		/**
		 * Tells the environment a type's sky and shading render: those of the overworld, the nether or the end, or any
		 * other pair, such as a mod's.
		 */
		private static Environment environment(DimensionType type) {
			if (type.skybox() == Skybox.OVERWORLD && type.cardinalLight() == CardinalLight.DEFAULT) return Environment.OVERWORLD;
			if (type.skybox() == Skybox.NONE && type.cardinalLight() == CardinalLight.NETHER) return Environment.NETHER;
			if (type.skybox() == Skybox.END && type.cardinalLight() == CardinalLight.DEFAULT) return Environment.END;

			return Environment.CUSTOM;
		}
	}
}
