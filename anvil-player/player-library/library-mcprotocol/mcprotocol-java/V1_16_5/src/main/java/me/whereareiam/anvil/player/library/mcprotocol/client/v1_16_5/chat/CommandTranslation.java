package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat;

import com.github.steveice10.mc.protocol.data.MagicValues;
import com.github.steveice10.mc.protocol.data.game.command.CommandType;
import com.github.steveice10.mc.protocol.data.game.command.properties.CommandProperties;
import com.github.steveice10.mc.protocol.data.game.command.properties.DoubleProperties;
import com.github.steveice10.mc.protocol.data.game.command.properties.FloatProperties;
import com.github.steveice10.mc.protocol.data.game.command.properties.IntegerProperties;
import com.github.steveice10.mc.protocol.data.game.command.properties.StringProperties;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerDeclareCommandsPacket;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.command.ClientboundCommands;
import me.whereareiam.anvil.edition.java.protocol.command.model.CommandNode;
import me.whereareiam.anvil.edition.java.protocol.command.type.CommandNodeType;
import me.whereareiam.anvil.edition.java.protocol.command.type.StringArgumentMode;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketTranslation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Commands of the MCProtocolLib releases from 1.16.5 until 1.17.1, whose nodes carry no permission flag, mark a node
 * without a redirect with a negative index and name a node's suggestions by a constant. The wire names a parser and
 * a suggestion by its key, which the library reads into its constant through its {@link MagicValues} table and gives
 * back through the same table. Each release's {@code CommandPackets} reads the ranges of its numeric arguments, since
 * Minecraft 1.17 added the long argument.
 */
public abstract class CommandTranslation implements PacketTranslation<Packet> {
	@Override
	public final @NotNull Set<Class<? extends JavaPacket>> packets() {
		return Set.of(ClientboundCommands.class);
	}

	@Override
	public final @Nullable ClientboundPacket decode(@NotNull Packet packet) {
		if (!(packet instanceof ServerDeclareCommandsPacket commands)) return null;

		List<CommandNode> nodes = new ArrayList<>();
		for (var node : commands.getNodes()) nodes.add(node(node));

		return new ClientboundCommands(nodes, commands.getFirstNodeIndex());
	}

	@Override
	public final @Nullable Packet encode(@NotNull ServerboundPacket packet) {
		return null;
	}

	/**
	 * Copies the range or the mode of an argument's properties to the protocol's node.
	 *
	 * @param builder the protocol's node
	 * @param properties the library's properties of the argument, or {@code null} for a node without any
	 */
	protected void properties(
			@NotNull CommandNode.CommandNodeBuilder builder,
			@Nullable CommandProperties properties
	) {
		switch (properties) {
			case StringProperties mode -> builder.stringMode(stringMode(mode));
			case IntegerProperties range -> builder.min((double) range.getMin()).max((double) range.getMax());
			case FloatProperties range -> builder.min((double) range.getMin()).max((double) range.getMax());
			case DoubleProperties range -> builder.min(range.getMin()).max(range.getMax());
			case null, default -> {
			}
		}
	}

	private CommandNode node(com.github.steveice10.mc.protocol.data.game.command.CommandNode node) {
		CommandNode.CommandNodeBuilder builder = CommandNode.builder()
				.type(type(node.getType()))
				.name(node.getName())
				.redirect(node.getRedirectIndex() < 0 ? null : node.getRedirectIndex())
				.executable(node.isExecutable())
				.restricted(false)
				.parser(key(node.getParser()))
				.suggestions(key(node.getSuggestionType()));
		for (int child : node.getChildIndices()) builder.child(child);
		properties(builder, node.getProperties());

		return builder.build();
	}

	/**
	 * Reads the key the wire named a parser or suggestions by, which the library keeps in its table.
	 */
	private static @Nullable Key key(@Nullable Enum<?> constant) {
		return constant == null ? null : Key.parse(MagicValues.value(String.class, constant));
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
