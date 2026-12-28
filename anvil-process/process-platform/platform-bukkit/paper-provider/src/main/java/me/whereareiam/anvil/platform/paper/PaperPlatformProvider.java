package me.whereareiam.anvil.platform.paper;

import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.workspace.model.WorkspaceCache;
import me.whereareiam.anvil.api.workspace.type.CacheIdentity;
import me.whereareiam.anvil.platform.PaperMcDistributionResolver;
import me.whereareiam.anvil.platform.StartupRepair;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Supplies Paper provisioning, configuration, and launch requirements.
 * Java rows, the agent's minimum Java, verified versions and known versions live in
 * {@code paper-versions.toml}.
 */
public final class PaperPlatformProvider implements PlatformProvider {
	private static final Pattern READY = Pattern.compile("Done \\([^)]+\\)! For help");
	private static final URL VERSION_DATA = PaperPlatformProvider.class.getResource("paper-versions.toml");
	private static final MinecraftVersion LIBRARIES_SINCE = MinecraftVersion.parse("1.18");
	private static final MinecraftVersion REMAPPED_SINCE = MinecraftVersion.parse("1.20.5");
	private static final MinecraftVersion UNOBFUSCATED_SINCE = MinecraftVersion.parse("26.1");
	private final PaperMcDistributionResolver distributions = new PaperMcDistributionResolver("paper", "Paper");
	private final PaperConfiguration configuration = new PaperConfiguration();

	@Override
	public @NotNull String id() {
		return Platforms.PAPER;
	}

	@Override
	public @NotNull Class<? extends MinecraftProcess> configurationType() {
		return MinecraftServer.class;
	}

	@Override
	public void validateDistribution(@NotNull MinecraftProcess process) {
		distributions.validate(process.distribution());
	}

	@Override
	public @NotNull List<ForwardingMode> forwardingModes() {
		return List.of(ForwardingMode.MODERN, ForwardingMode.LEGACY, ForwardingMode.NONE);
	}

	@Override
	public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		return distributions.locate(process.distribution(), context);
	}

	@Override
	public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		configuration.write((MinecraftServer) process, version(process), context);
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
		return consoleColors ? List.of("-Dterminal.ansi=true", "-Dterminal.jline=false") : List.of();
	}

	@Override
	public @NotNull List<String> programArguments(@NotNull MinecraftProcess process) {
		return List.of("nogui");
	}

	/**
	 * Returns what Paper makes from its distribution on the first start: {@code cache} holds the downloaded
	 * Mojang server, and from 1.18 Paperclip also extracts its {@code libraries} and keeps the patched server
	 * under {@code versions}. From 1.20.5 until Minecraft came without obfuscation in 26.1, Paper also remaps
	 * its whole server to load plugins against, into {@code plugins/.paper-remapped/remap-classpath}. All of
	 * them follow from the server distribution alone, so they belong to the process and survive a rebuilt plugin.
	 *
	 * @param process Paper server declaration
	 * @return cache declarations for the server's Minecraft version
	 */
	@Override
	public @NotNull List<WorkspaceCache> defaultCaches(@NotNull MinecraftProcess process) {
		MinecraftVersion version = version(process);
		WorkspaceCache cache = distributionCache("cache");
		if (version.compareTo(LIBRARIES_SINCE) < 0) return List.of(cache);

		WorkspaceCache libraries = distributionCache("libraries");
		WorkspaceCache versions = distributionCache("versions");
		if (version.compareTo(REMAPPED_SINCE) < 0 || version.compareTo(UNOBFUSCATED_SINCE) >= 0) return List.of(libraries, versions, cache);

		return List.of(libraries, versions, cache, distributionCache("plugins/.paper-remapped/remap-classpath"));
	}

	private static WorkspaceCache distributionCache(String directory) {
		return WorkspaceCache.builder().group("paper").path(Path.of(directory)).identity(CacheIdentity.PROCESS).build();
	}

	private MinecraftVersion version(MinecraftProcess process) {
		MinecraftVersion version = platformVersion(process);
		if (version == null) throw new PlatformException("Paper server '" + process.name() + "' declares no Minecraft version");

		return version;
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
