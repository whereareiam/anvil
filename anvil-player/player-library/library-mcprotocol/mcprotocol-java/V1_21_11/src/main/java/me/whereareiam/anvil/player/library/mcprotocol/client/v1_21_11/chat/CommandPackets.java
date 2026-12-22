package me.whereareiam.anvil.player.library.mcprotocol.client.v1_21_11.chat;

import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat.CommandTranslation;
import org.geysermc.mcprotocollib.protocol.data.game.command.CommandNode;
import org.jetbrains.annotations.NotNull;

/**
 * Commands of the MCProtocolLib 1.21.11 release, whose nodes carry the flag that marks a node as needing permissions,
 * which the library reads as {@code allowsRestricted}.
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
		return node.isAllowsRestricted();
	}
}
