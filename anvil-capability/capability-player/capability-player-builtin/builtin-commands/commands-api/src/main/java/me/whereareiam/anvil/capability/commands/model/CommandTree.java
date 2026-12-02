package me.whereareiam.anvil.capability.commands.model;

import lombok.Value;
import me.whereareiam.anvil.capability.commands.type.CommandNodeType;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;

/**
 * The command tree the server sent to the player: the commands it may run, as nodes that refer to their children by
 * index.
 */
@Value
public class CommandTree {
	@NotNull List<CommandTreeNode> nodes;
	/**
	 * Index of the root node.
	 */
	int root;

	/**
	 * Creates a command tree.
	 *
	 * @param nodes the tree's nodes, in the order the server sent them, which their children's indexes refer to; the
	 *              tree keeps a copy
	 * @param root  index of the root node
	 */
	public CommandTree(@NotNull List<CommandTreeNode> nodes, int root) {
		this.nodes = List.copyOf(nodes);
		this.root = root;
	}

	/**
	 * Finds a command by its name, a literal child of the root.
	 *
	 * @param name the command's name without a slash, such as {@code login}
	 * @return the command's node, or empty when the player may not run the command
	 */
	public @NotNull Optional<CommandTreeNode> literal(@NotNull String name) {
		return nodes.get(root).children().stream()
				.map(nodes::get)
				.filter(node -> node.type() == CommandNodeType.LITERAL && node.name().equals(name))
				.findFirst();
	}
}
