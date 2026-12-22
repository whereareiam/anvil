package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.chat;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.command.ClientboundCommands;
import me.whereareiam.anvil.edition.java.protocol.command.model.CommandNode;
import me.whereareiam.anvil.edition.java.protocol.command.type.CommandNodeType;
import me.whereareiam.anvil.edition.java.protocol.command.type.StringArgumentMode;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6.RegistryTranslator;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.data.game.command.CommandType;
import org.geysermc.mcprotocollib.protocol.data.game.command.properties.CommandProperties;
import org.geysermc.mcprotocollib.protocol.data.game.command.properties.DoubleProperties;
import org.geysermc.mcprotocollib.protocol.data.game.command.properties.FloatProperties;
import org.geysermc.mcprotocollib.protocol.data.game.command.properties.IntegerProperties;
import org.geysermc.mcprotocollib.protocol.data.game.command.properties.LongProperties;
import org.geysermc.mcprotocollib.protocol.data.game.command.properties.StringProperties;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundCommandsPacket;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Commands of the MCProtocolLib releases from 1.20.5 on, whose trees keep their shape; each release's
 * {@code CommandPackets} tells whether a node needs permissions, which Minecraft 1.21.6 added. The wire numbers a
 * parser in the game's argument type registry, which the registry data of the release's protocol names
 * ({@link RegistryTranslator}), and names a node's suggestions by their key, which the library hands over.
 */
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class CommandTranslation implements PacketTranslation<Packet> {
	private final @NotNull RegistryTranslator registries;

	@Override
	public final @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(ClientboundCommands.class);
	}

	@Override
	public final @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		if (!(packet instanceof ClientboundCommandsPacket commands)) return null;

		List<CommandNode> nodes = new ArrayList<>();
		for (var node : commands.getNodes()) nodes.add(node(node));

		return new ClientboundCommands(nodes, commands.getFirstNodeIndex());
	}

	@Override
	public final @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		return null;
	}

	/**
	 * Tells whether a node needs permissions, so the client asks before it runs a command using it on its own.
	 *
	 * @param node the library's node
	 * @return whether the node is marked as needing permissions
	 */
	protected abstract boolean restricted(
			@NotNull org.geysermc.mcprotocollib.protocol.data.game.command.CommandNode node
	);

	private CommandNode node(org.geysermc.mcprotocollib.protocol.data.game.command.CommandNode node) {
		CommandNode.CommandNodeBuilder builder = CommandNode.builder()
				.type(type(node.getType()))
				.name(node.getName())
				.redirect(node.getRedirectIndex().isPresent() ? node.getRedirectIndex().getAsInt() : null)
				.executable(node.isExecutable())
				.restricted(restricted(node))
				.parser(node.getParser() == null ? null : registries.parser(node.getParser()))
				.suggestions(suggestions(node.getSuggestionType()));
		for (int child : node.getChildIndices()) builder.child(child);
		properties(builder, node.getProperties());

		return builder.build();
	}

	/**
	 * Reads the key of the suggestions, which the library hands as its own key.
	 */
	private static @Nullable Key suggestions(net.kyori.adventure.key.@Nullable Key suggestions) {
		return suggestions == null ? null : Key.parse(suggestions.asString());
	}

	private static void properties(CommandNode.CommandNodeBuilder builder, CommandProperties properties) {
		switch (properties) {
			case StringProperties mode -> builder.stringMode(stringMode(mode));
			case IntegerProperties range -> builder.min((double) range.getMin()).max((double) range.getMax());
			case LongProperties range -> builder.min((double) range.getMin()).max((double) range.getMax());
			case FloatProperties range -> builder.min((double) range.getMin()).max((double) range.getMax());
			case DoubleProperties range -> builder.min(range.getMin()).max(range.getMax());
			case null, default -> {
			}
		}
	}

	private static CommandNodeType type(CommandType type) {
		return switch (type) {
			case ROOT -> CommandNodeType.ROOT;
			case LITERAL -> CommandNodeType.LITERAL;
			case ARGUMENT -> CommandNodeType.ARGUMENT;
		};
	}

	private static StringArgumentMode stringMode(StringProperties mode) {
		return switch (mode) {
			case SINGLE_WORD -> StringArgumentMode.SINGLE_WORD;
			case QUOTABLE_PHRASE -> StringArgumentMode.QUOTABLE_PHRASE;
			case GREEDY_PHRASE -> StringArgumentMode.GREEDY_PHRASE;
		};
	}
}
