package me.whereareiam.anvil.player.library.mcprotocol.netty;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

/**
 * Lets a session read what the server said last. A server closes the connection right after its disconnect, so what the
 * client sends just then, such as its movement of that tick, is written into a closed connection. The end of the session
 * is then the disconnect still waiting to be read, or the end of the stream, and never the failed write.
 *
 * <pre>{@code
 * LastWords.await(context.channel()); // when the session's channel becomes active
 * if (LastWords.outlive(context, failure)) return; // before the session ends over a failure
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LastWords {
	/**
	 * Keeps a channel open after a failed write, which netty would close, dropping what was not read yet. The failed
	 * write shuts the output down alone, and the channel closes when it reads the end of the stream.
	 *
	 * @param channel the session's channel
	 */
	public static void await(@NotNull Channel channel) {
		channel.config().setAutoClose(false);
	}

	/**
	 * Tells whether a session outlives a failure, as it is a write into a connection the server closed. The releases up
	 * to 1.21.1 report a failed write to their session as a failure without a handler's context.
	 *
	 * @param context the context the failure was caught in, or {@code null} for a failed write
	 * @param failure the failure
	 * @return whether the session goes on reading
	 */
	public static boolean outlive(@Nullable ChannelHandlerContext context, @NotNull Throwable failure) {
		return context == null && failure instanceof IOException;
	}
}
