package me.whereareiam.anvil.api.process.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import me.whereareiam.anvil.api.java.model.JavaSelection;
import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.presentation.model.PresentationMetadata;
import me.whereareiam.anvil.api.process.type.ProcessLifetime;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Immutable declaration of one direct or proxy-backed Minecraft server process.
 */
@Value
@Builder(toBuilder = true)
public class MinecraftServer implements MinecraftProcess {
	@NotNull String name;

	/**
	 * Optional labels for tooling; the process name remains its routing identity.
	 */
	@Nullable PresentationMetadata metadata;

	@NotNull String platform;
	@NotNull Distribution distribution;

	/**
	 * Process-specific Java selection; omitted members inherit from the scenario and engine.
	 */
	@NotNull
	@Builder.Default
	JavaSelection javaSelection = JavaSelection.builder().build();

	@Nullable String minecraftVersion;

	@Builder.Default
	boolean onlineMode = false;

	/**
	 * Session server that verifies online logins instead of Mojang's; see {@link MinecraftProcess#sessionServer()}.
	 */
	@Nullable URI sessionServer;

	/**
	 * How the server takes players' identities from the proxies in front of it, when this scenario sets that up, or
	 * null to let its platform choose. Declare it for a server that gets forwarding from a mod or plugin, such as a
	 * NeoForge server: its workspace installs the mod and hands it the run's secret, which the placeholder
	 * {@code ${anvil.forwarding.secret}} becomes in its text assets and JVM arguments:
	 *
	 * <pre>{@code
	 * MinecraftServer.builder()
	 *         .name("lobby")
	 *         .platform(Platforms.NEOFORGE)
	 *         .forwarding(ForwardingMode.MODERN)
	 *         // ...
	 * }</pre>
	 *
	 * A server without a proxy in front of it uses no forwarding and has no secret.
	 */
	@Nullable ForwardingMode forwarding;

	/**
	 * How long the process keeps running; see {@link MinecraftProcess#lifetime()}.
	 */
	@NotNull
	@Builder.Default
	ProcessLifetime lifetime = ProcessLifetime.SCENARIO;

	@Builder.Default
	int memoryMegabytes = 1024;

	@NotNull
	@Builder.Default
	WorkspacePlan workspace = WorkspacePlan.builder().build();

	@NotNull
	@Singular("setting")
	Map<String, String> settings;

	@NotNull
	@Singular("jvmArgument")
	List<String> jvmArguments;

	/**
	 * Listeners the process binds besides its game port; see {@link MinecraftProcess#listeners()}.
	 */
	@NotNull
	@Singular
	List<String> listeners;

	/**
	 * Returns the Minecraft version this server speaks: the remote distribution version, or the
	 * declared {@link #minecraftVersion() minecraftVersion} for local and artifact distributions.
	 *
	 * @return the native version, or null when a local or artifact distribution declares none
	 * @throws IllegalArgumentException when the version is not a release version
	 */
	public @Nullable MinecraftVersion nativeVersion() {
		String version = distribution.isLocal() || distribution.isArtifact()
				? minecraftVersion
				: distribution.version();
		if (version == null || version.isBlank()) return null;

		return MinecraftVersion.parse(version);
	}
}
