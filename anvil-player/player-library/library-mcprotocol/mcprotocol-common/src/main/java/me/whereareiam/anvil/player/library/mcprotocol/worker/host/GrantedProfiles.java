package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Getter;
import me.whereareiam.anvil.api.model.player.PlayerProfile;
import me.whereareiam.anvil.player.api.model.channel.EventDescriptor;
import me.whereareiam.anvil.player.api.model.player.PlayerConnectionEvent;
import me.whereareiam.anvil.player.library.mcprotocol.worker.transport.WorkerMessageCodec;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The profiles one player's logins granted, read from its worker's events: the current one and every one granted.
 */
final class GrantedProfiles {
	/**
	 * The events whose payload names the profile a login granted, by their IDs on the worker channel.
	 */
	private static final Map<String, EventDescriptor<?>> PROFILE_EVENTS = Map.of(
			PlayerConnectionEvent.GRANTED.id(), PlayerConnectionEvent.GRANTED,
			PlayerConnectionEvent.CHANGED.id(), PlayerConnectionEvent.CHANGED
	);

	private final WorkerMessageCodec codec = new WorkerMessageCodec();
	private final CopyOnWriteArrayList<PlayerProfile> all = new CopyOnWriteArrayList<>();
	/**
	 * The profile the latest login granted, or null before the first.
	 */
	@Getter
	private volatile @Nullable PlayerProfile current;

	/**
	 * Records the profile an event names, if it names one. The profile arrives with the login success, before the
	 * client enters the game, and again with the connection.
	 */
	void record(@NotNull String eventId, @NotNull JsonNode payload) {
		EventDescriptor<?> event = PROFILE_EVENTS.get(eventId);
		if (PlayerConnectionEvent.GRANTED.equals(event))
			granted(codec.open(payload, PlayerConnectionEvent.GRANTED.payloadType()));
		if (PlayerConnectionEvent.CHANGED.equals(event))
			granted(codec.open(payload, PlayerConnectionEvent.CHANGED.payloadType()).granted());
	}

	@NotNull List<PlayerProfile> all() {
		return List.copyOf(all);
	}

	private void granted(@Nullable PlayerProfile login) {
		current = login;
		if (login != null) all.addIfAbsent(login);
	}
}
