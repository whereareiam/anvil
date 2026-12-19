package me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1;

import com.github.steveice10.mc.protocol.data.game.entity.Effect;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.EffectTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.RegistryTranslator;
import org.jetbrains.annotations.NotNull;

/**
 * The effects of entities in the MCProtocolLib 1.17.1 release, whose library reads an effect's number through
 * {@link Effect#fromNetworkId} and gives it back through {@link Effect#toNetworkId}.
 */
final class EffectPackets extends EffectTranslation {
	EffectPackets(@NotNull RegistryTranslator registries) {
		super(registries);
	}

	@Override
	protected int id(@NotNull Effect effect) {
		return Effect.toNetworkId(effect);
	}
}
