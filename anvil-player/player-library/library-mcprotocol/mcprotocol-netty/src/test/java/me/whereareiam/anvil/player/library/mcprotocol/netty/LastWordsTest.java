package me.whereareiam.anvil.player.library.mcprotocol.netty;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.EncoderException;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LastWordsTest {
	private final EmbeddedChannel channel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());

	@Test
	void keepsTheChannelOpenAfterAFailedWrite() {
		LastWords.await(channel);

		assertFalse(channel.config().isAutoClose());
	}

	@Test
	void outlivesAWriteIntoAClosedConnectionAlone() {
		ChannelHandlerContext reading = channel.pipeline().firstContext();

		assertTrue(LastWords.outlive(null, new IOException("Broken pipe")));
		assertFalse(LastWords.outlive(null, new EncoderException("a packet that cannot be written")));
		assertFalse(LastWords.outlive(reading, new IOException("Connection reset by peer")));
	}
}
