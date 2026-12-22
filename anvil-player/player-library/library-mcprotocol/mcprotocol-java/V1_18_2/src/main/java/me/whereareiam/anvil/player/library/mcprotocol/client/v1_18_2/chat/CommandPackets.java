package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat;

import com.github.steveice10.mc.protocol.data.MagicValues;
import com.github.steveice10.mc.protocol.data.game.command.CommandNode;
import com.github.steveice10.mc.protocol.data.game.command.CommandParser;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Commands of the MCProtocolLib 1.18.2 release, which marks a node without a redirect with a negative index. The wire
 * names a node's parser and suggestions by their keys, which the library reads into its constants through its
 * {@link MagicValues} table and gives back through the same table.
 */
public final class CommandPackets extends CommandTranslation {
	@Override
	protected @Nullable Integer redirect(@NotNull CommandNode node) {
		return node.getRedirectIndex() < 0 ? null : node.getRedirectIndex();
	}

	@Override
	protected @Nullable Key parser(@Nullable CommandParser parser) {
		return key(parser);
	}

	@Override
	protected @Nullable Key suggestions(@NotNull CommandNode node) {
		return key(node.getSuggestionType());
	}

	private static @Nullable Key key(@Nullable Enum<?> constant) {
		return constant == null ? null : Key.parse(MagicValues.value(String.class, constant));
	}
}
