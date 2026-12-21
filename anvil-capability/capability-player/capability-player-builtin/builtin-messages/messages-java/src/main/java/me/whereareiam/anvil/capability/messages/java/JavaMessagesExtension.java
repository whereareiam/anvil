package me.whereareiam.anvil.capability.messages.java;

import me.whereareiam.anvil.capability.messages.channel.MessagesChannel;
import me.whereareiam.anvil.capability.messages.model.ChatMessage;
import me.whereareiam.anvil.capability.messages.model.DroppedChat;
import me.whereareiam.anvil.capability.messages.type.ChatDropReason;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.model.chat.MessageSignature;
import me.whereareiam.anvil.edition.java.protocol.model.chat.PackedMessageSignature;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundDeleteChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundDisguisedChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundPlayerChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChatCommand;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundLogin;
import me.whereareiam.anvil.edition.java.protocol.packet.connection.ClientboundStartConfiguration;
import me.whereareiam.anvil.edition.java.protocol.type.chat.FilterMaskType;
import me.whereareiam.anvil.player.api.channel.Subscription;
import me.whereareiam.anvil.player.api.model.text.Text;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Installs the built-in messages capability for players that speak the Java Edition protocol: it sends chat and
 * commands and reports what the vanilla client's chat does with each chat message that reaches it: a shown message as
 * the server sent it, and a dropped one as plain text. A
 * system message shown as an overlay is action-bar text, which the screen capability follows, not chat.
 *
 * <p>The chat shows the other system messages, disguised chat and player chat, but only while the client has a player:
 * from the server's login packet until the server returns the client to configuration or the connection ends. It
 * leaves out a message that arrives at another time, such as one a proxy sends while the client still configures,
 * and player chat the server's filter hides completely; the worker reports such a message as dropped, with the
 * reason. A new connection starts the chat empty, while a return to configuration keeps it.</p>
 *
 * <p>The server deletes a player's message by its signature, which the worker unpacks against the client's
 * {@link MessageSignatureCache}, as the client does, and reports by the identity it gave the message. A release
 * without disguised chat or deletions simply never delivers one, and a protocol without logins keeps one signature
 * cache for each connection and, having no login to wait for, shows every message.</p>
 */
public final class JavaMessagesExtension implements WorkerExtension {
	@Override
	public @NotNull String id() {
		return MessagesChannel.ID;
	}

	@Override
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext player, @NotNull OperationRegistry operations) {
		JavaProtocol protocol = player.protocol(JavaProtocol.class);
		registerSending(protocol, operations);

		boolean logsIn = protocol.supports(ClientboundLogin.class);
		AtomicReference<ConnectionChat> connection = new AtomicReference<>(new ConnectionChat(!logsIn));
		List<Subscription> listening = new ArrayList<>(followConnections(player, protocol, connection));
		listening.addAll(followChat(player, protocol, connection));
		Subscription subscriptions = Subscription.all(listening);

		return subscriptions::close;
	}

	/**
	 * Registers the operations that send chat and commands.
	 */
	private static void registerSending(JavaProtocol protocol, OperationRegistry operations) {
		operations.register(MessagesChannel.CHAT, request -> {
			protocol.send(new ServerboundChat(request.text()));
			return null;
		});
		operations.register(MessagesChannel.COMMAND, request -> {
			protocol.send(new ServerboundChatCommand(request.text()));
			return null;
		});
	}

	/**
	 * Follows whether the client has a player: a new connection starts the chat empty and without a player, the login
	 * gives it one and a return to configuration takes it away. A protocol without logins has a player from the start.
	 */
	private static List<Subscription> followConnections(
			PlayerBindingContext player,
			JavaProtocol protocol,
			AtomicReference<ConnectionChat> connection
	) {
		boolean logsIn = protocol.supports(ClientboundLogin.class);
		List<Subscription> listening = new ArrayList<>();
		listening.add(player.bindConnection(() -> {
			connection.set(new ConnectionChat(!logsIn));
			player.emit(MessagesChannel.CHAT_CLEARED, null);
			return () -> {
			};
		}));
		if (logsIn)
			listening.add(protocol.listen(ClientboundLogin.class, ignored -> connection.get().login()));
		if (protocol.supports(ClientboundStartConfiguration.class))
			listening.add(protocol.listen(ClientboundStartConfiguration.class, ignored -> connection.get().configure()));

		return listening;
	}

	/**
	 * Follows the chat messages that reach the client, reporting each as shown or dropped, and the server's deletions
	 * of shown player chat.
	 */
	private static List<Subscription> followChat(
			PlayerBindingContext player,
			JavaProtocol protocol,
			AtomicReference<ConnectionChat> connection
	) {
		AtomicLong ids = new AtomicLong();
		List<Subscription> listening = new ArrayList<>();
		listening.add(protocol.listen(ClientboundSystemChat.class, chat -> {
			if (chat.overlay()) return;

			show(player, connection.get(), ids, chat.text());
		}));
		listening.add(protocol.listen(ClientboundPlayerChat.class, chat -> {
			ConnectionChat current = connection.get();
			if (!current.accept(chat)) return;
			if (chat.filterMask() == FilterMaskType.FULLY_FILTERED) {
				dropped(player, chat.text().plain(), ChatDropReason.FULLY_FILTERED);
				return;
			}

			Long id = show(player, current, ids, chat.text());
			if (id != null) current.remember(chat.signature(), id);
		}));
		if (protocol.supports(ClientboundDisguisedChat.class))
			listening.add(protocol.listen(ClientboundDisguisedChat.class, chat ->
					show(player, connection.get(), ids, chat.text())));
		if (protocol.supports(ClientboundDeleteChat.class))
			listening.add(protocol.listen(ClientboundDeleteChat.class, delete -> {
				Long id = connection.get().deleted(delete.signature());
				if (id != null) player.emit(MessagesChannel.CHAT_DELETED, id);
			}));

		return listening;
	}

	/**
	 * Shows a message in the chat while the client has a player, and reports it as dropped otherwise.
	 *
	 * @return the identity the shown message got, or null when the chat dropped it
	 */
	private static @Nullable Long show(
			PlayerBindingContext player,
			ConnectionChat connection,
			AtomicLong ids,
			Text text
	) {
		if (!connection.hasPlayer()) {
			dropped(player, text.plain(), ChatDropReason.NO_PLAYER);
			return null;
		}

		long id = ids.getAndIncrement();
		player.emit(MessagesChannel.CHAT_ADDED, new ChatMessage(id, text));

		return id;
	}

	private static void dropped(PlayerBindingContext player, String text, ChatDropReason reason) {
		player.emit(MessagesChannel.CHAT_DROPPED, new DroppedChat(text, reason));
	}

	/**
	 * The chat state of one connection: whether the client has a player, which the login creates and a return to
	 * configuration removes, the client's signature cache, which every login replaces, and the signed messages still in
	 * the client's chat, by signature, which last as long as the chat does.
	 */
	private static final class ConnectionChat {
		/**
		 * Number of messages the vanilla client keeps in its chat, and so can still delete.
		 */
		private static final int KEPT_MESSAGES = 100;

		private final Map<MessageSignature, Long> shown = new LinkedHashMap<>();
		private MessageSignatureCache cache = new MessageSignatureCache();
		private boolean hasPlayer;

		private ConnectionChat(boolean hasPlayer) {
			this.hasPlayer = hasPlayer;
		}

		synchronized void login() {
			cache = new MessageSignatureCache();
			hasPlayer = true;
		}

		synchronized void configure() {
			hasPlayer = false;
		}

		/**
		 * Tells whether the client has a player, without which the vanilla client drops every chat message.
		 */
		synchronized boolean hasPlayer() {
			return hasPlayer;
		}

		/**
		 * Pushes a player message's signatures to the cache, as the client does before it decides whether to show it,
		 * and tells whether the client goes on to decide: a message whose last seen signatures the client cannot unpack
		 * is a protocol error.
		 */
		synchronized boolean accept(ClientboundPlayerChat chat) {
			List<MessageSignature> lastSeen = new ArrayList<>();
			for (PackedMessageSignature packed : chat.lastSeen()) {
				MessageSignature signature = cache.unpack(packed);
				if (signature == null) return false;

				lastSeen.add(signature);
			}
			cache.push(lastSeen, chat.signature());

			return true;
		}

		synchronized void remember(@Nullable MessageSignature signature, long id) {
			if (signature == null) return;

			shown.put(signature, id);
			if (shown.size() > KEPT_MESSAGES) shown.remove(shown.keySet().iterator().next());
		}

		synchronized @Nullable Long deleted(PackedMessageSignature packed) {
			MessageSignature signature = cache.unpack(packed);

			return signature == null ? null : shown.remove(signature);
		}
	}
}
