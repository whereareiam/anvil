package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat;

import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.command.CommandNode;
import org.jetbrains.annotations.NotNull;

/**
 * Commands of the MCProtocolLib 1.20.6 and 1.21.1 releases, whose nodes carry no permission flag, which Minecraft
 * 1.21.6 added.
 */
public final class CommandPackets extends CommandTranslation {
	/**
	 * Creates the translation of the release's commands.
	 *
	 * @param registries names the parsers by their IDs
	 */
	public CommandPackets(@NotNull RegistryTranslator registries) {
		super(registries);
	}

	@Override
	protected boolean restricted(@NotNull CommandNode node) {
		return false;
	}
}
