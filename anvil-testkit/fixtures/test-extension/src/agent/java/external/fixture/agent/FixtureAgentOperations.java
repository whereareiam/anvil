package external.fixture.agent;

import me.whereareiam.anvil.agent.server.api.PlatformAgent;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationProvider;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationRegistry;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Platform extension compiled only against public Anvil contracts.
 */
public final class FixtureAgentOperations implements AgentOperationProvider {
	@Override
	public @NotNull String id() {
		return "external.fixture";
	}

	@Override
	public void install(@NotNull PlatformAgent platform, @NotNull AgentOperationRegistry registry) {
		var prefix = new AtomicReference<>("fixture");
		registry.register(FixtureOperations.ECHO, (agent, request) ->
				agent.call(FixtureOperations.ECHO, () -> prefix.get() + ":" + request));
		registry.register(FixtureOperations.SET_PREFIX, (agent, request) -> {
			prefix.set(request);
			return null;
		});
		registry.register(FixtureOperations.GET_PREFIX, (agent, request) -> prefix.get());
		registry.register(FixtureOperations.HOLD, (agent, millis) -> {
			agent.requireService(Executor.class).execute(() -> hold(millis));
			return null;
		});
	}

	/**
	 * Holds the server thread, which a platform whose native server is an {@link Executor} runs this on, as a mod
	 * doing slow work on it does, and prints {@code anvil:held} once it lets go.
	 */
	private static void hold(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			return;
		}
		System.out.println("anvil:held");
	}
}
