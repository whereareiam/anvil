package me.whereareiam.anvil.agent.neoforge;

import lombok.extern.slf4j.Slf4j;
import me.whereareiam.anvil.agent.api.model.AgentInfo;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.api.model.AgentProfile;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.agent.neoforge.api.PayloadRegistrations;
import me.whereareiam.anvil.agent.server.api.PlatformAgent;
import me.whereareiam.anvil.agent.server.api.transport.AgentServer;
import me.whereareiam.anvil.agent.server.api.transport.AgentServerProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Internal NeoForge mod that exposes authenticated test observations to Anvil.
 */
@Mod("anvil_platform_agent")
@Slf4j(topic = "AnvilPlatformAgent")
public final class AnvilNeoForgeAgent implements PlatformAgent {
	private static final String PLATFORM = "NeoForge";

	private volatile MinecraftServer server;
	private AgentServer agent;

	/**
	 * Registers the server lifecycle listeners that start and stop the agent.
	 */
	public AnvilNeoForgeAgent() {
		NeoForge.EVENT_BUS.addListener(this::starting);
		NeoForge.EVENT_BUS.addListener(this::stopping);
		NeoForge.EVENT_BUS.addListener(this::joined);
		NeoForge.EVENT_BUS.addListener(this::left);
	}

	private void starting(ServerAboutToStartEvent event) {
		server = event.getServer();
		agent = AgentServerProvider.discover().start(this, log::info);
	}

	private void joined(PlayerEvent.PlayerLoggedInEvent event) {
		if (agent != null) agent.playerEvents().joined(profile(event.getEntity()), null);
	}

	private void left(PlayerEvent.PlayerLoggedOutEvent event) {
		if (agent != null) agent.playerEvents().left(profile(event.getEntity()), null);
	}

	private static AgentProfile profile(Player player) {
		return AgentProfile.builder().username(player.getScoreboardName()).uniqueId(player.getUUID()).build();
	}

	private void stopping(ServerStoppingEvent event) {
		if (agent != null)
			agent.close();
	}

	@Override
	public @NotNull AgentInfo info() {
		return AgentInfo.builder()
				.platform(PLATFORM)
				.version(server.getServerVersion())
				.role(AgentRole.SERVER)
				.build();
	}

	/**
	 * Hands the command to the server thread and returns without waiting for it to run. The server thread runs it after
	 * the work handed to it before, so a server thread that is busy for longer than a caller would wait still takes
	 * the command, and the command's effects are seen once it ran.
	 */
	@Override
	public boolean executeCommand(@NotNull String command) {
		MinecraftServer running = server;
		running.execute(() -> running.getCommands().performPrefixedCommand(running.createCommandSourceStack(), command));
		return true;
	}

	@Override
	public <T> @NotNull Optional<T> findService(@NotNull Class<T> type) {
		if (type.isInstance(server)) return Optional.of(type.cast(server));
		if (type.isInstance(this)) return Optional.of(type.cast(this));

		return neoForgeService(type);
	}

	/**
	 * Finds a service of {@code server-neoforge-api}, which the agent offers the NeoForge sides of capabilities over
	 * what NeoForge keeps to itself.
	 */
	private static <T> Optional<T> neoForgeService(Class<T> type) {
		if (type != PayloadRegistrations.class) return Optional.empty();

		return Optional.of(type.cast(new AccessorPayloadRegistrations()));
	}

	@Override
	public <T> T call(@NotNull AgentOperation<?, ?> operation, @NotNull Supplier<T> supplier)
			throws InterruptedException, ExecutionException, TimeoutException {
		if (server.isSameThread()) return supplier.get();
		return server.submit(supplier).get(operation.timeout().toMillis(), TimeUnit.MILLISECONDS);
	}
}
