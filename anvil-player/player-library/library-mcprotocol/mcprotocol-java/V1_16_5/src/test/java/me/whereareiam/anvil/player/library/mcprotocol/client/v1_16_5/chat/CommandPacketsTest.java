package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat;

import com.github.steveice10.mc.protocol.data.game.command.CommandParser;
import com.github.steveice10.mc.protocol.data.game.command.CommandType;
import com.github.steveice10.mc.protocol.data.game.command.SuggestionType;
import com.github.steveice10.mc.protocol.data.game.command.properties.CommandProperties;
import com.github.steveice10.mc.protocol.data.game.command.properties.IntegerProperties;
import com.github.steveice10.mc.protocol.data.game.command.properties.StringProperties;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerDeclareCommandsPacket;
import me.whereareiam.anvil.edition.java.protocol.command.ClientboundCommands;
import me.whereareiam.anvil.edition.java.protocol.command.model.CommandNode;
import me.whereareiam.anvil.edition.java.protocol.command.type.CommandNodeType;
import me.whereareiam.anvil.edition.java.protocol.command.type.StringArgumentMode;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class CommandPacketsTest {
	private final CommandPackets packets = new CommandPackets();

	@Test
	void decodesTheCommandTreeWithVanillaIdsAndNoPermissionFlag() {
		ServerDeclareCommandsPacket declared = declared(
				node(CommandType.ROOT, false, new int[]{1}, -1, null, null, null, null),
				node(CommandType.LITERAL, false, new int[]{2}, -1, "give", null, null, null),
				node(CommandType.ARGUMENT, true, new int[0], 0, "amount", CommandParser.INTEGER,
						new IntegerProperties(1, 64), SuggestionType.ASK_SERVER),
				node(CommandType.ARGUMENT, true, new int[0], -1, "text", CommandParser.STRING,
						StringProperties.GREEDY_PHRASE, null),
				node(CommandType.ARGUMENT, true, new int[0], -1, "message", CommandParser.MESSAGE, null, null)
		);

		ClientboundCommands tree = assertInstanceOf(ClientboundCommands.class, packets.decode(declared));

		assertEquals(0, tree.rootIndex());
		assertEquals(CommandNode.builder().type(CommandNodeType.ROOT).child(1).build(), tree.nodes().get(0));
		assertEquals(CommandNode.builder()
				.type(CommandNodeType.ARGUMENT)
				.name("amount")
				.redirect(0)
				.executable(true)
				.parser(Key.of("brigadier", "integer"))
				.min(1D)
				.max(64D)
				.suggestions(Key.minecraft("ask_server"))
				.build(), tree.nodes().get(2));
		assertEquals(StringArgumentMode.GREEDY_PHRASE, tree.nodes().get(3).stringMode());
		assertEquals(Key.of("brigadier", "string"), tree.nodes().get(3).parser());
		assertEquals(Key.minecraft("message"), tree.nodes().get(4).parser());
	}

	@Test
	void carriesTheCommandTreeOfTheRelease() {
		assertEquals(Set.of(ClientboundCommands.class), packets.packets());
	}

	private static ServerDeclareCommandsPacket declared(
			com.github.steveice10.mc.protocol.data.game.command.CommandNode... nodes
	) {
		return new ServerDeclareCommandsPacket(nodes, 0);
	}

	/**
	 * Builds a node of the release, which marks a node without a redirect with the index {@code -1}.
	 */
	private static com.github.steveice10.mc.protocol.data.game.command.CommandNode node(
			CommandType type,
			boolean executable,
			int[] children,
			int redirect,
			String name,
			CommandParser parser,
			CommandProperties properties,
			SuggestionType suggestions
	) {
		return new com.github.steveice10.mc.protocol.data.game.command.CommandNode(type, executable, children,
				redirect, name, parser, properties, suggestions);
	}
}
