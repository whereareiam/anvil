package me.whereareiam.anvil.integration.intellij.scenario.environment.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Whether a scenario or process can run now.
 */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Availability {
	/**
	 * Running is possible.
	 */
	public static final Availability AVAILABLE = new Availability(true, null);

	/**
	 * Whether running is possible.
	 */
	boolean available;

	/**
	 * Why it cannot run, as a short sentence without a final period; null when it can.
	 */
	@Nullable String reason;

	/**
	 * Running is not possible, for the given reason.
	 */
	public static @NotNull Availability unavailable(@NotNull String reason) {
		return new Availability(false, reason);
	}
}
