package me.whereareiam.anvil.capability.commands.model;

import me.whereareiam.anvil.capability.commands.type.ArgumentParser;
import me.whereareiam.anvil.capability.commands.type.CommandNodeType;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandTreeTest {
	private static final CommandTreeNode LOGIN = literal("login", 3);
	private static final CommandTreeNode PASSWORD = CommandTreeNode.builder()
			.type(CommandNodeType.ARGUMENT)
			.name("password")
			.parser(ArgumentParser.STRING).parserKey(Key.of("brigadier", "string"))
			.executable(true)
			.build();
	private static final CommandTreeNode HELP = literal("help");

	@Test
	void findsACommandAmongTheRootsLiteralChildren() {
		CommandTree tree = new CommandTree(List.of(root(1, 4), LOGIN, HELP, PASSWORD, HELP), 0);

		assertEquals(Optional.of(LOGIN), tree.literal("login"));
		assertEquals(Optional.of(HELP), tree.literal("help"));
	}

	@Test
	void findsNoCommandTheRootDoesNotOffer() {
		CommandTree tree = new CommandTree(List.of(root(1), LOGIN, HELP, PASSWORD), 0);

		assertTrue(tree.literal("help").isEmpty());
		assertTrue(tree.literal("Login").isEmpty());
		assertTrue(tree.literal("password").isEmpty());
	}

	@Test
	void startsFromTheRootTheServerNamed() {
		CommandTree tree = new CommandTree(List.of(LOGIN, HELP, PASSWORD, root(1)), 3);

		assertEquals(Optional.of(HELP), tree.literal("help"));
		assertTrue(tree.literal("login").isEmpty());
	}

	@Test
	void keepsACopyOfTheNodes() {
		List<CommandTreeNode> nodes = new ArrayList<>(List.of(root(1), LOGIN));
		CommandTree tree = new CommandTree(nodes, 0);
		nodes.set(1, HELP);

		assertEquals(List.of(root(1), LOGIN), tree.nodes());
		assertEquals(Optional.of(LOGIN), tree.literal("login"));
	}

	private static CommandTreeNode root(Integer... children) {
		return CommandTreeNode.builder().type(CommandNodeType.ROOT).children(List.of(children)).build();
	}

	private static CommandTreeNode literal(String name, Integer... children) {
		return CommandTreeNode.builder().type(CommandNodeType.LITERAL).name(name).children(List.of(children)).build();
	}
}
