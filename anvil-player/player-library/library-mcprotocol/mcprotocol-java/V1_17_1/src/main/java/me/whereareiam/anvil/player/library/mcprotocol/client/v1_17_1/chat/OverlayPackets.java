package me.whereareiam.anvil.player.library.mcprotocol.client.v1_17_1.chat;

import com.github.steveice10.mc.protocol.packet.ingame.server.title.ServerClearTitlesPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.title.ServerSetActionBarTextPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.title.ServerSetSubtitleTextPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.title.ServerSetTitleTextPacket;
import com.github.steveice10.mc.protocol.packet.ingame.server.title.ServerSetTitlesAnimationPacket;
import com.github.steveice10.packetlib.packet.Packet;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundClearTitles;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundSetActionBarText;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundSetSubtitleText;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundSetTitleText;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundSetTitlesAnimation;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.player.library.mcprotocol.adventure.ComponentTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.ValueTranslator;
import me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5.chat.OverlayTranslation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Titles of the MCProtocolLib 1.17.1 release, whose titles, subtitles, title times and action bars have the packets of
 * their own that Minecraft 1.17 gave them.
 */
public final class OverlayPackets extends OverlayTranslation {
	public OverlayPackets(@NotNull ComponentTranslator text) {
		super(text);
	}

	@Override
	protected @Nullable ClientboundPacket decodeTitle(@NotNull Packet packet) {
		return switch (packet) {
			case ServerSetTitleTextPacket title -> new ClientboundSetTitleText(text.translate(title.getText()).plain());
			case ServerSetSubtitleTextPacket subtitle ->
					new ClientboundSetSubtitleText(text.translate(subtitle.getText()).plain());
			case ServerSetTitlesAnimationPacket times ->
					new ClientboundSetTitlesAnimation(times.getFadeIn(), times.getStay(), times.getFadeOut());
			case ServerClearTitlesPacket clear -> new ClientboundClearTitles(clear.isResetTimes());
			case ServerSetActionBarTextPacket actionBar ->
					new ClientboundSetActionBarText(text.translate(actionBar.getText()).plain());
			default -> null;
		};
	}
}
