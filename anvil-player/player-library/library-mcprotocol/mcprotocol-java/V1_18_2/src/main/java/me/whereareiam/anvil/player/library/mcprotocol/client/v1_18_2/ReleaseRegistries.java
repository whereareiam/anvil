package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2;

import com.github.steveice10.mc.protocol.data.MagicValues;
import com.github.steveice10.mc.protocol.data.game.entity.Effect;
import com.github.steveice10.mc.protocol.data.game.inventory.ContainerType;
import org.jetbrains.annotations.NotNull;

/**
 * The registry IDs of the MCProtocolLib 1.18.2 release, which reads a menu's ID into its constant through its
 * {@link MagicValues} table and an effect's through {@link Effect#fromNetworkId}, and gives each back the same way.
 */
public final class ReleaseRegistries extends RegistryTranslator {
	public ReleaseRegistries(int protocol) {
		super(protocol);
	}

	@Override
	protected int menuId(@NotNull ContainerType type) {
		return MagicValues.value(Integer.class, type);
	}

	@Override
	protected int effectId(@NotNull Effect effect) {
		return Effect.toNetworkId(effect);
	}
}
