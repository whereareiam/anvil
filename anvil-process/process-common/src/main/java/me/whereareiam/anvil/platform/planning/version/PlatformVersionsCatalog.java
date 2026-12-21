package me.whereareiam.anvil.platform.planning.version;

import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The version data of the installed platform providers, each read once, when planning first needs it, and kept for
 * every later process of the same platform. Safe for scenarios planned concurrently.
 */
public final class PlatformVersionsCatalog {
	private final PlatformVersionsReader reader = new PlatformVersionsReader();
	private final Map<String, PlatformVersions> versionsByPlatform = new ConcurrentHashMap<>();

	/**
	 * Returns a provider's validated version data, reading it on first use.
	 *
	 * @param provider the platform provider whose data is wanted
	 * @return the provider's version data
	 * @throws PlatformException when the provider's data is missing, unreadable, or invalid
	 */
	public @NotNull PlatformVersions versions(@NotNull PlatformProvider provider) {
		return versionsByPlatform.computeIfAbsent(provider.id(), id -> reader.read(id, provider.versionData()));
	}
}
