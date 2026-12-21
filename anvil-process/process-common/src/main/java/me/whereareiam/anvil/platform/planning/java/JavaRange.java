package me.whereareiam.anvil.platform.planning.java;

import lombok.Value;
import me.whereareiam.anvil.platform.planning.version.JavaCompatibility;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The Java one platform version accepts with the agent its provider installs.
 */
@Value
class JavaRange {
	/**
	 * Platform row for the version.
	 */
	@NotNull JavaCompatibility row;

	/**
	 * Oldest Java the installed agent runs on, or null without an agent.
	 */
	@Nullable Integer agentMinimum;

	/**
	 * Returns the oldest Java both the platform and its agent run on.
	 */
	int minimum() {
		return agentMinimum == null ? row.minimum() : Math.max(row.minimum(), agentMinimum);
	}

	/**
	 * Returns the Java a process runs without a request: the row's preferred LTS, raised to the smallest LTS at or
	 * above the minimum.
	 */
	int preferred() {
		if (row.preferred() >= minimum()) return row.preferred();

		return JavaCompatibility.nextLongTermSupport(minimum());
	}

	/**
	 * Tells whether the default Java stays at or below the row's maximum.
	 */
	boolean defaultFits() {
		return !row.exceedsMaximum(preferred());
	}

	/**
	 * Tells whether the agent requires a newer Java than the platform does.
	 */
	boolean raisedByAgent() {
		return agentMinimum != null && agentMinimum > row.minimum();
	}

	/**
	 * Describes the accepted versions, such as {@code Java 17 to 21} or {@code Java 17 or newer}.
	 */
	@NotNull
	String bounds() {
		if (row.maximum() == null) return "Java " + minimum() + " or newer";

		return "Java " + minimum() + " to " + row.maximum();
	}
}
