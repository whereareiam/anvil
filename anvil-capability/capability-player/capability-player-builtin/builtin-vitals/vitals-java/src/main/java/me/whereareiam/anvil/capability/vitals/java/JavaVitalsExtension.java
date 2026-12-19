package me.whereareiam.anvil.capability.vitals.java;

import me.whereareiam.anvil.capability.vitals.channel.VitalsChannel;
import me.whereareiam.anvil.capability.vitals.model.Death;
import me.whereareiam.anvil.capability.vitals.model.VitalStatus;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.health.ClientboundPlayerCombatKill;
import me.whereareiam.anvil.edition.java.protocol.packet.health.ClientboundSetHealth;
import me.whereareiam.anvil.edition.java.protocol.packet.health.ServerboundClientCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.world.ClientboundGameEvent;
import me.whereareiam.anvil.edition.java.protocol.type.player.ClientCommandAction;
import me.whereareiam.anvil.edition.java.protocol.type.world.GameEventType;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Installs the built-in vitals capability for players that speak the Java Edition protocol: it emits the health, food
 * and saturation the server sends, the initial values when a connection starts, and each death the server reports for
 * the player's own entity, and respawns the player on request.
 *
 * <p>Like the game's client, it respawns the player by itself when it dies while the server has the death screen
 * turned off: the login says whether the death screen shows, and the immediate-respawn game event changes it.</p>
 */
public final class JavaVitalsExtension implements WorkerExtension<NoNativeSession> {
	private static final ServerboundClientCommand RESPAWN =
			new ServerboundClientCommand(ClientCommandAction.PERFORM_RESPAWN);

	@Override
	public @NotNull String id() {
		return VitalsChannel.ID;
	}

	@Override
	public @NotNull Class<NoNativeSession> nativeSessionType() {
		return NoNativeSession.class;
	}

	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext<NoNativeSession> player, @NotNull OperationRegistry operations) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		Life life = new Life();
		operations.register(VitalsChannel.RESPAWN, ignored -> {
			protocol.send(RESPAWN);
			return null;
		});

		Subscription binding = Subscription.all(
				protocol.listen(ClientboundLogin.class,
						login -> life.joined(login.entityId().value(), login.showDeathScreen())),
				protocol.listen(ClientboundGameEvent.class, event -> {
					if (event.event() == GameEventType.IMMEDIATE_RESPAWN) life.deathScreen(event.value() == 0F);
				}),
				protocol.listen(ClientboundSetHealth.class, health -> player.emit(VitalsChannel.STATUS,
						new VitalStatus(health.health(), health.food(), health.saturation()))),
				protocol.listen(ClientboundPlayerCombatKill.class, kill -> {
					if (!life.isPlayer(kill.playerId().value())) return;

					boolean immediately = !life.showsDeathScreen();
					player.emit(VitalsChannel.DIED, new Death(kill.message(), immediately));
					if (immediately) protocol.send(RESPAWN);
				}),
				player.bindConnection(() -> {
					life.reset();
					player.emit(VitalsChannel.STATUS, VitalStatus.INITIAL);
					return () -> { };
				})
		);

		return binding::close;
	}

	/**
	 * What the client knows of the current connection's player: its entity, once it joined a level, and whether it
	 * shows the death screen. The connection's packets arrive on its packet thread, while a new connection starts
	 * from another thread.
	 */
	private static final class Life {
		private @Nullable Integer entityId;
		private boolean deathScreen = true;

		private synchronized void reset() {
			entityId = null;
			deathScreen = true;
		}

		private synchronized void joined(int entityId, boolean deathScreen) {
			this.entityId = entityId;
			this.deathScreen = deathScreen;
		}

		private synchronized void deathScreen(boolean deathScreen) {
			this.deathScreen = deathScreen;
		}

		private synchronized boolean isPlayer(int entityId) {
			return this.entityId != null && this.entityId == entityId;
		}

		private synchronized boolean showsDeathScreen() {
			return deathScreen;
		}
	}
}
