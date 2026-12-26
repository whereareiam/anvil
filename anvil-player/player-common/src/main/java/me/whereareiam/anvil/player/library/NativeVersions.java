package me.whereareiam.anvil.player.library;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.scenario.model.RemoteEndpoint;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The Minecraft versions a scenario's servers and remotes run themselves, which players adopt by default.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NativeVersions {
	/**
	 * Returns the valid native version of each server and remote, the targets whose version a player adopts, keyed
	 * by a label naming the target.
	 *
	 * @param scenario validated scenario
	 * @return versions in the order of the servers, then the remotes
	 */
	static @NotNull Map<String, MinecraftVersion> of(@NotNull AnvilScenario scenario) {
		Map<String, MinecraftVersion> versions = new LinkedHashMap<>();
		for (MinecraftServer server : scenario.servers())
			nativeVersion(server::nativeVersion).ifPresent(version -> versions.put("server '" + server.name() + "'", version));
		for (RemoteEndpoint remote : scenario.remotes())
			nativeVersion(remote::nativeVersion).ifPresent(version -> versions.put("remote '" + remote.name() + "'", version));

		return versions;
	}

	private static Optional<MinecraftVersion> nativeVersion(Supplier<MinecraftVersion> version) {
		try {
			return Optional.ofNullable(version.get());
		} catch (IllegalArgumentException invalid) {
			return Optional.empty();
		}
	}
}
