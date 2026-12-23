package me.whereareiam.anvil.api.process.type;

import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

/**
 * Selects which build of a remote distribution's version a platform provider downloads: one exact build the
 * provider publishes, or the newest one, which is looked up once and kept until a run with
 * {@code anvil.refresh=true}.
 *
 * <pre>{@code
 * Distribution pinned = Distribution.remote("1.21.11", "132");
 * Distribution tracking = Distribution.latest("1.21.11");
 *
 * switch (pinned.build()) {
 *     case BuildSelector.Latest latest -> download(newestBuild());
 *     case BuildSelector.Build build -> download(build.id());
 * }
 * }</pre>
 *
 * Only manual scenarios may select the latest build, because an automated run must not change with the upstream.
 */
public sealed interface BuildSelector permits BuildSelector.Latest, BuildSelector.Build {
	/**
	 * Selects the newest build the provider publishes.
	 *
	 * @return the latest-build selector
	 */
	static @NotNull BuildSelector latest() {
		return Latest.INSTANCE;
	}

	/**
	 * Selects one exact build.
	 *
	 * @param id the provider's identifier of the build, such as {@code 132} or a NeoForge release
	 * @return the selector of that build
	 * @throws IllegalArgumentException when the identifier is blank
	 */
	static @NotNull BuildSelector build(@NotNull String id) {
		if (id.isBlank()) throw new IllegalArgumentException("A build identifier must not be blank");

		return new Build(id);
	}

	/**
	 * The newest build the provider publishes. The build found first is kept, and later runs use it until one with
	 * {@code anvil.refresh=true} looks for a newer build.
	 */
	@NoArgsConstructor(access = AccessLevel.PRIVATE)
	final class Latest implements BuildSelector {
		private static final Latest INSTANCE = new Latest();

		/**
		 * Returns how the selector is written: {@code latest}.
		 *
		 * @return {@code latest}
		 */
		@Override
		public @NotNull String toString() {
			return "latest";
		}
	}

	/**
	 * One exact build, named by the provider's identifier.
	 */
	@Getter
	@EqualsAndHashCode
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	final class Build implements BuildSelector {
		/**
		 * The provider's identifier of the build.
		 */
		private final @NotNull String id;

		/**
		 * Returns how the selector is written: the build's identifier.
		 *
		 * @return the identifier
		 */
		@Override
		public @NotNull String toString() {
			return id;
		}
	}
}
