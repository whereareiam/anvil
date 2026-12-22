package me.whereareiam.anvil.tooling.api.process.type;

import com.fasterxml.jackson.annotation.JsonCreator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Lifecycle state reported for one live scenario process. Unknown wire values remain readable.
 */
public enum ProcessState {
	CREATED,
	STARTING,
	READY,
	STOPPING,
	STOPPED,
	FAILED,
	UNKNOWN;

	/**
	 * Maps a wire value while preserving forward compatibility with newer runtimes.
	 *
	 * @param value the wire value, or {@code null} when the peer sent none
	 * @return the state it names, or {@link #UNKNOWN} for a missing or newer value
	 */
	@JsonCreator
	public static @NotNull ProcessState fromWireValue(@Nullable String value) {
		if (value == null) return UNKNOWN;

		try {
			return valueOf(value);
		} catch (IllegalArgumentException unknown) {
			return UNKNOWN;
		}
	}
}
