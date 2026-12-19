package me.whereareiam.anvil.edition.java.data.registry;

import lombok.Getter;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * The entries of one registry in one protocol, which every Minecraft version speaking it shares, looked up by the
 * numeric ID packets carry or by the entry's registry key.
 *
 * <p>IDs are the {@code protocol_id} of the vanilla server's data reports; most registries number their entries from
 * zero without gaps, but some do not, such as the mob effects before 1.20.5, which start at one.
 * {@link ProtocolRegistries} holds registries; they are immutable and safe to share between threads.</p>
 *
 * <pre>{@code
 * Registry entities = JavaRegistryData.shipped().require(767).registry(VanillaRegistry.ENTITY_TYPE);
 * Optional<Key> type = entities.key(packet.typeId());
 * }</pre>
 */
public final class Registry {
	/**
	 * The registry the entries belong to.
	 */
	@Getter
	private final @NotNull VanillaRegistry registry;
	/**
	 * Every entry's key by its ID, lowest ID first.
	 */
	@Getter
	private final @NotNull Map<Integer, Key> keys;
	private final @NotNull Map<Key, Integer> ids;

	/**
	 * Creates a registry.
	 *
	 * @param registry the registry the entries belong to
	 * @param keys the key of each entry, by its ID
	 * @throws IllegalArgumentException when an ID is negative or a key is listed twice
	 */
	Registry(@NotNull VanillaRegistry registry, @NotNull Map<Integer, Key> keys) {
		Map<Key, Integer> ids = new HashMap<>();
		for (Map.Entry<Integer, Key> entry : keys.entrySet()) {
			if (entry.getKey() < 0)
				throw new IllegalArgumentException(registry.key() + " numbers " + entry.getValue() + " " + entry.getKey());
			if (ids.put(entry.getValue(), entry.getKey()) != null)
				throw new IllegalArgumentException(registry.key() + " names two entries " + entry.getValue());
		}

		this.registry = registry;
		this.keys = Collections.unmodifiableMap(new TreeMap<>(keys));
		this.ids = Map.copyOf(ids);
	}

	/**
	 * Names an entry by its ID.
	 *
	 * @param id the entry's numeric ID, as packets carry it
	 * @return the entry's registry key, such as {@code minecraft:zombie}, or empty when the registry has no such entry
	 */
	public @NotNull Optional<Key> key(int id) {
		return Optional.ofNullable(keys.get(id));
	}

	/**
	 * Finds the ID of an entry by its registry key.
	 *
	 * @param key the entry's registry key, such as {@code minecraft:zombie}
	 * @return the entry's numeric ID, or empty when the registry has no such entry
	 */
	public @NotNull OptionalInt id(@NotNull Key key) {
		Integer id = ids.get(key);
		return id == null ? OptionalInt.empty() : OptionalInt.of(id);
	}
}
