package me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4.chat;

import com.github.steveice10.mc.protocol.data.game.command.CommandNode;
import com.github.steveice10.mc.protocol.data.game.command.CommandParser;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.RegistryTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat.CommandTranslation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.OptionalInt;

/**
 * Commands of the MCProtocolLib 1.19.4 release, which keeps a node's redirect as an optional index and names a node's
 * suggestions by their key. The wire numbers a parser in the game's argument type registry, which the library reads
 * as the index of its constant ({@link CommandParser#from}) and writes back as that index.
 */
@RequiredArgsConstructor
public final class CommandPackets extends CommandTranslation {
	private final @NotNull RegistryTranslator registries;

	@Override
	protected @Nullable Integer redirect(@NotNull CommandNode node) {
		OptionalInt redirect = node.getRedirectIndex();
		return redirect.isPresent() ? redirect.getAsInt() : null;
	}

	@Override
	protected @Nullable Key parser(@Nullable CommandParser parser) {
		return parser == null ? null : registries.key(VanillaRegistry.COMMAND_ARGUMENT_TYPE, parser.ordinal());
	}

	@Override
	protected @Nullable Key suggestions(@NotNull CommandNode node) {
		String suggestions = node.getSuggestionType();
		return suggestions == null ? null : Key.parse(suggestions);
	}
}
