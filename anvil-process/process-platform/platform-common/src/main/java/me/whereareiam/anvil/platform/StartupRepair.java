package me.whereareiam.anvil.platform;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;

/**
 * The Java agent that Paper and Spigot servers start with on the Minecraft versions whose own start can hang: up
 * to 1.18.2, the workers that read the data packs share a set that is not safe to share, and now and then the server
 * waits for them forever. No build of those versions fixes it.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StartupRepair {
	/**
	 * The oldest version known to change the set on its main thread alone. The repair does no harm to one that needs
	 * none, so the versions between 1.18.2 and this one get it too.
	 */
	private static final MinecraftVersion REPAIRED = MinecraftVersion.parse("1.19.4");
	private static final PlatformAgentDescriptor AGENT = PlatformAgentDescriptor.builder()
			.entrypointClassName("me.whereareiam.anvil.agent.bukkit.startup.StartupAgent")
			.target(Path.of("anvil-startup-agent.jar"))
			.build();

	/**
	 * Selects the agent for a server.
	 *
	 * @param version the server's Minecraft version, or null when its distribution carries none
	 * @return the agent when the version needs the repair, otherwise nothing
	 */
	public static @NotNull List<PlatformAgentDescriptor> agents(@Nullable MinecraftVersion version) {
		return version == null || version.isAtLeast(REPAIRED) ? List.of() : List.of(AGENT);
	}
}
