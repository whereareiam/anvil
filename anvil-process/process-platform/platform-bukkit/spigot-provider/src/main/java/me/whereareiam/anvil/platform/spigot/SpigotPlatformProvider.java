package me.whereareiam.anvil.platform.spigot;

import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.platform.StartupRepair;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Supplies Spigot provisioning, configuration, and launch requirements.
 * Java rows, the agent's minimum Java, verified versions and known versions live in
 * {@code spigot-versions.toml}.
 */
public final class SpigotPlatformProvider implements PlatformProvider {
	private static final Pattern READY = Pattern.compile("Done \\([^)]+\\)! For help");
	private static final URL VERSION_DATA = SpigotPlatformProvider.class.getResource("spigot-versions.toml");
	private final SpigotDistributionResolver distributions = new SpigotDistributionResolver();
	private final SpigotConfiguration configuration = new SpigotConfiguration();

	@Override
	public @NotNull String id() {
		return Platforms.SPIGOT;
	}

	@Override
	public @NotNull Class<? extends MinecraftProcess> configurationType() {
		return MinecraftServer.class;
	}

	@Override
	public void validateDistribution(@NotNull MinecraftProcess process) {
		distributions.validate((MinecraftServer) process);
	}

	@Override
	public @NotNull List<ForwardingMode> forwardingModes() {
		return List.of(ForwardingMode.LEGACY, ForwardingMode.NONE);
	}

	@Override
	public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		return distributions.locate((MinecraftServer) process, context);
	}

	@Override
	public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		configuration.write((MinecraftServer) process, context);
	}

	@Override
	public @NotNull Pattern readinessPattern() {
		return READY;
	}

	@Override
	public @NotNull URL versionData() {
		return VERSION_DATA;
	}

	@Override
	public @NotNull List<String> jvmArguments(@NotNull MinecraftProcess process, boolean consoleColors) {
		return consoleColors ? List.of("-Dorg.jline.terminal.dumb.color=true") : List.of();
	}

	@Override
	public @NotNull List<String> programArguments(@NotNull MinecraftProcess process) {
		return List.of("nogui");
	}

	@Override
	public @NotNull PlatformAgentDescriptor platformAgent() {
		return PlatformAgentDescriptor.builder()
				.entrypointClassName("me.whereareiam.anvil.agent.bukkit.AnvilBukkitAgent")
				.build();
	}

	@Override
	public @NotNull List<PlatformAgentDescriptor> javaAgents(@NotNull MinecraftProcess process) {
		return StartupRepair.agents(platformVersion(process));
	}
}
