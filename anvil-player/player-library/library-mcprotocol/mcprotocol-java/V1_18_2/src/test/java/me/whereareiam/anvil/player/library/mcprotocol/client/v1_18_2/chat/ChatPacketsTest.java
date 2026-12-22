package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.chat;

import com.github.steveice10.mc.protocol.data.game.MessageType;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundChatPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundKeepAlivePacket;
import com.github.steveice10.mc.protocol.packet.ingame.serverbound.ServerboundChatPacket;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundPlayerChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ServerboundChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ServerboundChatCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.player.api.text.content.model.KeybindContent;
import me.whereareiam.anvil.player.api.text.content.model.LiteralContent;
import me.whereareiam.anvil.player.api.text.content.model.ScoreContent;
import me.whereareiam.anvil.player.api.text.content.model.SelectorContent;
import me.whereareiam.anvil.player.api.text.content.model.TranslatedContent;
import me.whereareiam.anvil.player.api.text.model.Text;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2.TextTranslator;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChatPacketsTest {
	private final ChatPackets packets = new ChatPackets(new TextTranslator());

	@Test
	void decodesChatAsPlayerChatWithTranslationArgumentsAndChildren() {
		Component message = Component.translatable("chat.type.text", Component.text("Alice"), Component.text("hello"))
				.append(Component.text("!"));

		assertEquals(ClientboundPlayerChat.unsigned(Text.builder()
				.content(new TranslatedContent("chat.type.text", null, List.of(Text.literal("Alice"), Text.literal("hello"))))
				.child(Text.literal("!"))
				.build()), packets.decode(new ClientboundChatPacket(message, MessageType.CHAT)));
	}

	@Test
	void decodesSystemMessagesAsSystemChat() {
		Component message = Component.text("anvil:").append(Component.text("welcome"));

		assertEquals(
				new ClientboundSystemChat(Text.builder()
						.content(new LiteralContent("anvil:"))
						.child(Text.literal("welcome"))
						.build(), false),
				packets.decode(new ClientboundChatPacket(message, MessageType.SYSTEM)));
	}

	@Test
	void decodesGameInfoShownAboveTheHotbarAsOverlaySystemChat() {
		ClientboundChatPacket notification = new ClientboundChatPacket(Component.text("anvil:action-bar"), MessageType.NOTIFICATION);

		assertEquals(new ClientboundSystemChat(Text.literal("anvil:action-bar"), true), packets.decode(notification));
	}

	@Test
	void keepsKeybindsSelectorsAndScores() {
		Component message = Component.text("press ").append(Component.keybind("key.jump"))
				.append(Component.text(" near ")).append(Component.selector("@p"))
				.append(Component.score("Alice", "kills")).append(Component.text("!"));

		assertEquals(new ClientboundSystemChat(Text.builder()
				.content(new LiteralContent("press "))
				.child(Text.builder().content(new KeybindContent("key.jump")).build())
				.child(Text.literal(" near "))
				.child(Text.builder().content(new SelectorContent("@p", null)).build())
				.child(Text.builder().content(new ScoreContent("Alice", "kills")).build())
				.child(Text.literal("!"))
				.build(), false), packets.decode(new ClientboundChatPacket(message, MessageType.SYSTEM)));
	}

	@Test
	void encodesChatAsOneChatPacket() {
		ServerboundChatPacket chat = assertInstanceOf(ServerboundChatPacket.class, packets.encode(new ServerboundChat("hello there")));

		assertEquals("hello there", chat.getMessage());
	}

	@Test
	void encodesCommandsAsChatWithALeadingSlash() {
		ServerboundChatPacket command = assertInstanceOf(ServerboundChatPacket.class,
				packets.encode(new ServerboundChatCommand("anvil-fixture ping")));

		assertEquals("/anvil-fixture ping", command.getMessage());
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesEveryChatPacketExceptDisguisedChat() {
		assertEquals(Set.of(ClientboundSystemChat.class, ClientboundPlayerChat.class, ServerboundChat.class, ServerboundChatCommand.class),
				packets.packets());
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
