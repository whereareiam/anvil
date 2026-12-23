package me.whereareiam.anvil.platform.velocity;

import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.workspace.model.WorkspaceCache;
import me.whereareiam.anvil.api.workspace.type.CacheIdentity;
import me.whereareiam.anvil.platform.PaperMcDistributionResolver;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Supplies Velocity provisioning, configuration, and launch requirements.
 * Java rows, the agent's minimum Java, verified releases and known releases live in
 * {@code velocity-versions.toml}, keyed by Velocity release.
 */
public final class VelocityPlatformProvider implements PlatformProvider {
	private static final Pattern READY = Pattern.compile("Done \\([^)]+\\)!");
	private static final Pattern RELEASE = Pattern.compile("(\\d+(?:\\.\\d+){1,2})(?:-[A-Za-z0-9.]+)?");
	private static final URL VERSION_DATA = VelocityPlatformProvider.class.getResource("velocity-versions.toml");
	private final PaperMcDistributionResolver distributions = new PaperMcDistributionResolver("velocity", "Velocity");
	private final VelocityConfiguration configuration = new VelocityConfiguration();

	@Override
	public @NotNull String id() {
		return Platforms.VELOCITY;
	}

	@Override
	public @NotNull Class<? extends MinecraftProcess> configurationType() {
		return MinecraftProxy.class;
	}

	@Override
	public void validateDistribution(@NotNull MinecraftProcess process) {
		distributions.validate(process.distribution());
	}

	@Override
	public @NotNull List<ForwardingMode> forwardingModes() {
		return List.of(ForwardingMode.MODERN, ForwardingMode.LEGACY);
	}

	@Override
	public @NotNull ResolvedDistribution resolve(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		return distributions.resolve(process.distribution(), context);
	}

	@Override
	public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) throws IOException {
		configuration.write((MinecraftProxy) process, context);
	}

	@Override
	public @NotNull Pattern readinessPattern() {
		return READY;
	}

	@Override
	public @NotNull URL versionData() {
		return VERSION_DATA;
	}

	/**
	 * Returns the Velocity release of a remote distribution, ignoring a qualifier such as
	 * {@code -SNAPSHOT}. Local and artifact JARs carry no release and use the newest Java row.
	 *
	 * @param process Velocity proxy declaration
	 * @return Velocity release, or null for local and artifact JARs
	 * @throws PlatformException when the remote version is not a Velocity release
	 */
	@Override
	public @Nullable MinecraftVersion platformVersion(@NotNull MinecraftProcess process) {
		var distribution = process.distribution();
		if (distribution.isLocal() || distribution.isArtifact() || distribution.version() == null) return null;

		Matcher release = RELEASE.matcher(distribution.version());
		if (!release.matches()) throw new PlatformException("Velocity version '" + distribution.version() + "' is not a Velocity release");

		return MinecraftVersion.parse(release.group(1));
	}

	/**
	 * Returns Velocity's downloaded {@code libraries}, which follow from the proxy distribution alone and so
	 * belong to the process and survive a rebuilt plugin.
	 *
	 * @param process Velocity proxy declaration
	 * @return cache declarations for the proxy
	 */
	@Override
	public @NotNull List<WorkspaceCache> defaultCaches(@NotNull MinecraftProcess process) {
		return List.of(WorkspaceCache.builder().group("velocity").path(Path.of("libraries")).identity(CacheIdentity.PROCESS).build());
	}

	@Override
	public @NotNull List<String> jvmArguments(@NotNull MinecraftProcess process, boolean consoleColors) {
		return consoleColors ? List.of("-Dterminal.ansi=true", "-Dterminal.jline=false") : List.of();
	}

	/**
	 * Points Velocity's login verification at the session server's {@code hasJoined} endpoint.
	 *
	 * @param process proxy declaration
	 * @param sessionServer base address of the session server
	 * @return the system property Velocity reads its verification address from
	 */
	@Override
	public @NotNull List<String> sessionServerArguments(@NotNull MinecraftProcess process, @NotNull URI sessionServer) {
		return List.of("-Dmojang.sessionserver=" + sessionServer + "/hasJoined");
	}

	@Override
	public @NotNull String stopCommand() {
		return "shutdown";
	}

	@Override
	public @NotNull PlatformAgentDescriptor platformAgent() {
		return PlatformAgentDescriptor.builder()
				.entrypointClassName("me.whereareiam.anvil.agent.velocity.AnvilVelocityAgent")
				.build();
	}
}
