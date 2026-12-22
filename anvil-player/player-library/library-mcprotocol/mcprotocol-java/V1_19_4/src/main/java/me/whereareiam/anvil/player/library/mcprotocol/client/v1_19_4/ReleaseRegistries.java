package me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4;

import com.github.steveice10.mc.protocol.data.game.entity.Effect;
import com.github.steveice10.mc.protocol.data.game.inventory.ContainerType;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.RegistryTranslator;
import org.jetbrains.annotations.NotNull;

/**
 * The registry IDs of the MCProtocolLib 1.19.4 release, which reads a menu's ID as the index of its constant
 * ({@link ContainerType#from}) and an effect's ID less one, since the game numbers effects from one
 * ({@code MinecraftCodecHelper.readEffect}).
 */
public final class ReleaseRegistries extends RegistryTranslator {
	public ReleaseRegistries(int protocol) {
		super(protocol);
	}

	@Override
	protected int menuId(@NotNull ContainerType type) {
		return type.ordinal();
	}

	@Override
	protected int effectId(@NotNull Effect effect) {
		return effect.ordinal() + 1;
	}
}
