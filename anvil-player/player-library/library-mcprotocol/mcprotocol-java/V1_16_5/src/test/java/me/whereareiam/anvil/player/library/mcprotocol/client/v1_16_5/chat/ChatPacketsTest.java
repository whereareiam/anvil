package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat;

import com.github.steveice10.mc.protocol.data.game.MessageType;
import com.github.steveice10.mc.protocol.packet.ingame.client.ClientChatPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerChatPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.ServerKeepAlivePacket;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundPlayerChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ServerboundChat;
import me.whereareiam.anvil.edition.java.protocol.chat.ServerboundChatCommand;
import me.whereareiam.anvil.player.api.model.text.Text;
import me.whereareiam.anvil.player.api.model.text.content.TranslatedContent;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.TextTranslator;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChatPacketsTest {
	private final ChatPackets packets = new ChatPackets(new TextTranslator());

	@Test
	void decodesEachMessageTypeAsTheProtocolsChat() {
		Component joined = Component.translatable("multiplayer.player.joined", Component.text("Alice"));

		assertEquals(ClientboundPlayerChat.unsigned(Text.builder()
				.content(new TranslatedContent("chat.type.text", null, List.of(Text.literal("Alice"), Text.literal("hello"))))
				.build()), packets.decode(new ServerChatPacket(
				Component.translatable("chat.type.text", Component.text("Alice"), Component.text("hello")),
				MessageType.CHAT, new UUID(0, 1))));
		assertEquals(new ClientboundSystemChat(Text.builder()
				.content(new TranslatedContent("multiplayer.player.joined", null, List.of(Text.literal("Alice"))))
				.build(), false),
				packets.decode(new ServerChatPacket(joined, MessageType.SYSTEM)));
		assertEquals(new ClientboundSystemChat(Text.literal("anvil:action-bar"), true),
				packets.decode(new ServerChatPacket(Component.text("anvil:action-bar"), MessageType.NOTIFICATION)));
	}

	@Test
	void sendsChatAndCommandsThroughTheChatPacket() {
		assertEquals("hello there", assertInstanceOf(ClientChatPacket.class,
				packets.encode(new ServerboundChat("hello there"))).getMessage());
		assertEquals("/anvil-fixture ping", assertInstanceOf(ClientChatPacket.class,
				packets.encode(new ServerboundChatCommand("anvil-fixture ping"))).getMessage());
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ServerKeepAlivePacket(7)));
	}

	@Test
	void carriesTheChatPacketsOfTheRelease() {
		assertEquals(Set.of(ClientboundSystemChat.class, ClientboundPlayerChat.class, ServerboundChat.class,
				ServerboundChatCommand.class), packets.packets());
	}
}
