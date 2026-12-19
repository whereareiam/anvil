package me.whereareiam.anvil.capability.cookies.model;

import lombok.Value;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * The cookies the player holds after a change, numbered so the host keeps the latest one whichever way it arrives:
 * as an event or as the answer to a change the test made.
 */
@Value
public class HeldCookies {
	/**
	 * Number of the change, increasing with each one.
	 */
	long version;
	/**
	 * Payloads by key, each key with its namespace.
	 */
	@NotNull Map<Key, byte[]> cookies;

	/**
	 * Creates the cookies held after a change.
	 *
	 * @param version number of the change, increasing with each one
	 * @param cookies payloads by key, each key with its namespace; the value keeps a copy of the map
	 */
	public HeldCookies(long version, @NotNull Map<Key, byte[]> cookies) {
		this.version = version;
		this.cookies = Map.copyOf(cookies);
	}
}
