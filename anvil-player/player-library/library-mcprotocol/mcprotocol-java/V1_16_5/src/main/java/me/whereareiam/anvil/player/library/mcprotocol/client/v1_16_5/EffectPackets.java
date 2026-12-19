package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5;

import com.github.steveice10.mc.protocol.data.MagicValues;
import com.github.steveice10.mc.protocol.data.game.entity.Effect;
import org.jetbrains.annotations.NotNull;

/**
 * The effects of entities in the MCProtocolLib 1.16.5 release, whose library reads an effect's number into its effect
 * through its {@link MagicValues} table, which gives the number back.
 */
final class EffectPackets extends EffectTranslation {
	EffectPackets(@NotNull RegistryTranslator registries) {
		super(registries);
	}

	@Override
	protected int id(@NotNull Effect effect) {
		return MagicValues.value(Integer.class, effect);
	}
}
