package me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.chat;

import com.github.steveice10.mc.protocol.data.game.command.properties.CommandProperties;
import com.github.steveice10.mc.protocol.data.game.command.properties.LongProperties;
import me.whereareiam.anvil.edition.java.protocol.command.model.CommandNode;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat.CommandTranslation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Commands of the MCProtocolLib 1.17.1 release, whose numeric arguments include the long argument that Minecraft 1.17
 * added, with its range.
 */
public final class CommandPackets extends CommandTranslation {
	@Override
	protected void properties(
			@NotNull CommandNode.CommandNodeBuilder builder,
			@Nullable CommandProperties properties
	) {
		if (properties instanceof LongProperties range) {
			builder.min((double) range.getMin()).max((double) range.getMax());
			return;
		}

		super.properties(builder, properties);
	}
}
