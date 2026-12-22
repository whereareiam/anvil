package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.player;

import com.github.steveice10.mc.protocol.data.game.entity.player.CombatState;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerCombatPacket;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.health.ClientboundPlayerCombatKill;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The player's health of the MCProtocolLib 1.16.5 release, whose combat packet reports the player's death as its
 * entity-dead state; its other states, entering and leaving combat, are not modelled.
 */
public final class HealthPackets extends HealthTranslation {
	public HealthPackets(@NotNull ComponentTranslator text) {
		super(text);
	}

	@Override
	protected @Nullable ClientboundPlayerCombatKill decodeDeath(@NotNull Packet packet) {
		if (!(packet instanceof ServerCombatPacket combat) || combat.getCombatState() != CombatState.ENTITY_DEAD) return null;

		return new ClientboundPlayerCombatKill(new EntityId(combat.getPlayerId()),
				text.translate(combat.getMessage()).plain());
	}
}
