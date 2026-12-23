package me.whereareiam.anvil.capability.network.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.whereareiam.anvil.agent.api.AgentJson;
import me.whereareiam.anvil.agent.api.model.AgentInfo;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.agent.api.type.AgentRole;
import me.whereareiam.anvil.agent.server.api.PlatformAgent;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationHandler;
import me.whereareiam.anvil.agent.server.api.operation.AgentOperationRegistry;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannel;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannelList;
import me.whereareiam.anvil.capability.network.agent.type.AgentChannelFlow;
import me.whereareiam.anvil.capability.network.agent.type.AgentChannelPhase;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NetworkAgentOperationsTest {
	private static final ObjectMapper MAPPER = AgentJson.configure(new ObjectMapper());
	private static final AgentChannel SYNC = AgentChannel.builder()
			.id("example:sync")
			.version("1")
			.phase(AgentChannelPhase.PLAY)
			.flow(AgentChannelFlow.CLIENTBOUND)
			.optional(false)
			.build();
	private static final AgentChannel QUERY = AgentChannel.builder()
			.id("neoforge:register")
			.version("1")
			.phase(AgentChannelPhase.CONFIGURATION)
			.optional(true)
			.build();

	private final RecordingPlatform platform = new RecordingPlatform();
	private final RecordingRegistry registry = new RecordingRegistry();

	@Test
	void ownsItsNamespaceAndRegistersTheChannelList() {
		new Operations().install(platform, registry);

		assertEquals("me.whereareiam.anvil.network", new Operations().id());
		assertEquals(List.of("me.whereareiam.anvil.network.channels"), List.copyOf(registry.handlers.keySet()));
	}

	@Test
	void listsThePlatformsChannelsOnThePlatformsThread() throws Exception {
		new Operations().install(platform, registry);

		AgentChannelList listed = registry.execute(NetworkOperations.CHANNELS, null);

		assertEquals(List.of(SYNC, QUERY), listed.channels());
		assertEquals(1, platform.calls);
	}

	@Test
	void carriesTheChannelListThroughTheJsonMapperOfTheAgentAndTheHost() throws Exception {
		AgentChannelList list = AgentChannelList.builder().channel(SYNC).channel(QUERY).build();

		assertEquals(list, MAPPER.treeToValue(MAPPER.valueToTree(list), AgentChannelList.class));
	}

	private static final class Operations extends NetworkAgentOperations {
		@Override
		public boolean supports(@NotNull AgentInfo platform) {
			return true;
		}

		@Override
		protected @NotNull List<AgentChannel> channels(@NotNull PlatformAgent platform) {
			return List.of(SYNC, QUERY);
		}
	}

	private static final class RecordingPlatform implements PlatformAgent {
		private int calls;

		@Override
		public @NotNull AgentInfo info() {
			return AgentInfo.builder().platform("NeoForge").version("1.21.1").role(AgentRole.SERVER).build();
		}

		@Override
		public boolean executeCommand(@NotNull String command) {
			throw new AssertionError("The network uses no commands");
		}

		@Override
		public <T> @Nullable T call(@NotNull AgentOperation<?, ?> operation, @NotNull Supplier<T> action) {
			calls++;
			return action.get();
		}
	}

	private final class RecordingRegistry implements AgentOperationRegistry {
		private final Map<String, AgentOperationHandler<?, ?>> handlers = new LinkedHashMap<>();

		@Override
		public <Q, R> void register(@NotNull AgentOperation<Q, R> operation, @NotNull AgentOperationHandler<Q, R> handler) {
			handlers.put(operation.name(), handler);
		}

		@SuppressWarnings("unchecked")
		private <Q, R> R execute(AgentOperation<Q, R> operation, Q request) throws Exception {
			return ((AgentOperationHandler<Q, R>) handlers.get(operation.name())).execute(platform, request);
		}
	}
}
