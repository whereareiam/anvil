package me.whereareiam.anvil.workbench.api.model;

import lombok.Builder;
import lombok.Value;
import me.whereareiam.anvil.api.engine.config.EngineOptions;
import org.jetbrains.annotations.NotNull;

/**
 * What a workbench may download for one engine, as the engine's options declare it. It counts for everything the
 * workbench downloads for that engine: version lists, distributions, Java installations and Docker images.
 */
@Value
public class DownloadPolicy {
	/**
	 * Whether the workbench uses only what it keeps already.
	 */
	boolean offline;

	/**
	 * Whether the workbench looks up moving selections again, such as a platform's latest build, although it keeps an
	 * earlier answer.
	 */
	boolean refresh;

	/**
	 * Whether the workbench downloads Java when no installation on it matches.
	 */
	boolean java;

	/**
	 * Creates a policy; one built without further calls downloads what is missing.
	 *
	 * @param offline whether the workbench uses only what it keeps already
	 * @param refresh whether the workbench looks up moving selections again
	 * @param java    whether the workbench downloads Java when no installation on it matches
	 * @throws IllegalArgumentException when offline and refresh are both set
	 */
	@Builder(toBuilder = true)
	private DownloadPolicy(boolean offline, boolean refresh, boolean java) {
		if (offline && refresh) throw new IllegalArgumentException("Offline and refresh cannot be combined");

		this.offline = offline;
		this.refresh = refresh;
		this.java = java;
	}

	/**
	 * Returns the policy an engine's options declare.
	 *
	 * @param options the engine's options
	 * @return policy for the workbench the engine uses
	 * @throws IllegalArgumentException when the options are both offline and refreshing
	 */
	public static @NotNull DownloadPolicy of(@NotNull EngineOptions options) {
		return new DownloadPolicy(options.offline(), options.refresh(), options.downloadJava());
	}

	/**
	 * Builds a policy; Java is downloaded unless it is told otherwise.
	 */
	public static final class DownloadPolicyBuilder {
		private boolean java = true;
	}
}
