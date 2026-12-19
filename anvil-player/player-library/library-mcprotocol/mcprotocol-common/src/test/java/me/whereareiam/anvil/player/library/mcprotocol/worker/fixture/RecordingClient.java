package me.whereareiam.anvil.player.library.mcprotocol.worker.fixture;

import me.whereareiam.anvil.edition.java.protocol.packet.JavaPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundPlayerChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.packet.chat.ServerboundChat;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.library.mcprotocol.client.ClientListener;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.client.model.ClientLogin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * In-memory client whose sessions are {@link Session} handles known by identity; tests drive the listener callbacks
 * a release would send. Like a release without disguised chat or chat commands, it carries only system chat, player
 * chat and chat messages. A test's client segment provides a subclass of it compiled into the segment.
 */
public class RecordingClient implements McProtocolClient<RecordingClient.Session> {
	private static final Set<Class<? extends JavaPacket>> SUPPORTED =
			Set.of(ClientboundSystemChat.class, ClientboundPlayerChat.class, ServerboundChat.class);

	private final List<ClientLogin> logins = new ArrayList<>();
	private final Map<Session, ClientListener<? super Session>> listeners = new LinkedHashMap<>();
	private final Set<Session> connected = new LinkedHashSet<>();
	private final List<String> disconnects = new ArrayList<>();
	private final Map<Session, List<ServerboundPacket>> sent = new LinkedHashMap<>();

	@Override
	public int protocolNumber() {
		return 774;
	}

	@Override
	public @NotNull Class<Session> sessionType() {
		return Session.class;
	}

	@Override
	public synchronized @NotNull Session open(@NotNull ClientLogin login, @NotNull ClientListener<? super Session> listener) {
		Session session = new Session();
		logins.add(login);
		listeners.put(session, listener);
		return session;
	}

	@Override
	public synchronized void connect(@NotNull Session session) {
		connected.add(session);
	}

	@Override
	public synchronized boolean connected(@NotNull Session session) {
		return connected.contains(session);
	}

	@Override
	public synchronized void disconnect(@NotNull Session session, @NotNull String reason) {
		connected.remove(session);
		disconnects.add(reason);
	}

	@Override
	public synchronized void send(@NotNull Session session, @NotNull ServerboundPacket packet) {
		if (!supports(packet.getClass()))
			throw new ProtocolUnavailableException("the recording client does not carry " + packet.getClass().getName());

		sent.computeIfAbsent(session, ignored -> new ArrayList<>()).add(packet);
	}

	@Override
	public boolean supports(@NotNull Class<? extends JavaPacket> type) {
		return SUPPORTED.contains(type);
	}

	public synchronized @NotNull List<ClientLogin> logins() {
		return List.copyOf(logins);
	}

	public synchronized @NotNull List<Session> sessions() {
		return List.copyOf(listeners.keySet());
	}

	public synchronized @NotNull ClientListener<? super Session> listener(@NotNull Session session) {
		return listeners.get(session);
	}

	public synchronized @NotNull List<String> disconnects() {
		return List.copyOf(disconnects);
	}

	public synchronized @NotNull List<ServerboundPacket> sent(@NotNull Session session) {
		return List.copyOf(sent.getOrDefault(session, List.of()));
	}

	/**
	 * One session the client opened, which tests tell apart by identity, as a release's sessions are.
	 */
	public static final class Session {
	}
}
