package me.whereareiam.anvil.platform.neoforge;

import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.platform.ServerSettings;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Supplies NeoForge provisioning, configuration, and launch requirements.
 * A NeoForge server is installed once per release by its official installer and started through the
 * installer's server starter JAR. Java rows, the agent's minimum Java, verified versions and known
 * versions live in {@code neoforge-versions.toml}.
 */
public final class NeoForgePlatformProvider implements PlatformProvider {
	private static final Pattern READY = Pattern.compile("Done \\([^)]+\\)! For help");
	private static final URL VERSION_DATA = NeoForgePlatformProvider.class.getResource("neoforge-versions.toml");

	private final NeoForgeDistributionResolver distributions = new NeoForgeDistributionResolver();
	private final ServerSettings settings = new ServerSettings();

	@Override
	public @NotNull String id() {
		return Platforms.NEOFORGE;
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
	public @NotNull ResolvedDistribution resolve(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		return distributions.resolve((MinecraftServer) process, context);
	}

	@Override
	public @NotNull ResolvedDistribution resolveLocal(
			@NotNull MinecraftProcess process,
			@NotNull Path jar,
			@NotNull PlatformContext context
	) throws IOException {
		return distributions.resolveLocal((MinecraftServer) process, jar, context);
	}

	@Override
	public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		if (context.forwarding().mode() != ForwardingMode.NONE)
			throw new PlatformException("NeoForge does not support identity forwarding");

		MinecraftServer server = (MinecraftServer) process;
		distributions.installation(server, context).linkInto(context.workDirectory());
		settings.write(server, context);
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
	public @NotNull List<String> programArguments(@NotNull MinecraftProcess process) {
		return List.of("nogui");
	}

	@Override
	public @NotNull PlatformAgentDescriptor platformAgent() {
		return PlatformAgentDescriptor.builder()
				.entrypointClassName("me.whereareiam.anvil.agent.neoforge.AnvilNeoForgeAgent")
				.target(Path.of("mods", "anvil-platform-agent.jar"))
				.build();
	}
}
