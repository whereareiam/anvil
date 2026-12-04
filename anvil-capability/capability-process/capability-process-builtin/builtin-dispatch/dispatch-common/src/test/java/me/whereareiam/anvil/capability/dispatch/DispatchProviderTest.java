package me.whereareiam.anvil.capability.dispatch;

import me.whereareiam.anvil.api.process.ProcessCapability;
import me.whereareiam.anvil.capability.agent.api.process.AgentProcessCapabilityContext;
import me.whereareiam.anvil.capability.api.event.CapabilityEvent;
import me.whereareiam.anvil.capability.api.model.channel.ChannelOperation;
import me.whereareiam.anvil.capability.api.model.platform.PlatformEvent;
import me.whereareiam.anvil.capability.api.platform.ProcessPlatform;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DispatchProviderTest {
	private final DispatchProvider provider = new DispatchProvider();

	@Test
	void describesTheDispatchCapabilityWithoutDependencies() {
		assertEquals("anvil.dispatch", provider.descriptor().id());
		assertTrue(provider.descriptor().requiredCapabilities().isEmpty());
		assertEquals(Dispatch.class, provider.capability());
	}

	@Test
	void servesEveryPlatformThroughItsCoreOperationsAlone() {
		assertTrue(provider.supportsPlatform("paper"));
		assertTrue(provider.supportsPlatform("velocity"));
		assertTrue(provider.supportsPlatform("neoforge"));
		assertTrue(provider.agentExtensions().isEmpty());
	}

	@Test
	void runsCommandsOnTheConsoleOfItsOwnProcess() {
		Console console = new Console();
		Dispatch dispatch = provider.create(new ConsoleContext(console));

		assertTrue(dispatch.execute("say hello"));
		console.accepting = false;
		assertFalse(dispatch.execute("unknown"));
		assertEquals(List.of("say hello", "unknown"), console.commands);
	}

	private static final class Console implements ProcessPlatform {
		private final List<String> commands = new ArrayList<>();
		private boolean accepting = true;

		@Override
		public boolean execute(@NotNull String command) {
			commands.add(command);
			return accepting;
		}

		@Override
		public @NotNull List<PlatformEvent> events() {
			return List.of();
		}
	}

	private record ConsoleContext(Console platform) implements AgentProcessCapabilityContext {
		@Override
		public @NotNull RequestChannel channel() {
			return new RequestChannel() {
				@Override
				public <Q, R> R request(@NotNull ChannelOperation<Q, R> operation, Q request) {
					throw new AssertionError("Dispatch uses only the core command operation");
				}
			};
		}

		@Override
		public @NotNull String processName() {
			return "lobby";
		}

		@Override
		public @NotNull String platformId() {
			return "paper";
		}

		@Override
		public @NotNull <T extends ProcessCapability> Optional<T> findCapability(@NotNull Class<T> type) {
			return Optional.empty();
		}

		@Override
		public <E extends CapabilityEvent> void on(@NotNull Class<E> event, @NotNull Consumer<E> action) {
		}
	}
}
