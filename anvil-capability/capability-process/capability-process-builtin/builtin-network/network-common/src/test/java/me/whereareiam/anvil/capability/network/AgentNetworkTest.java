package me.whereareiam.anvil.capability.network;

import me.whereareiam.anvil.api.model.player.PayloadChannel;
import me.whereareiam.anvil.api.type.network.ChannelFlow;
import me.whereareiam.anvil.api.type.network.ChannelPhase;
import me.whereareiam.anvil.capability.api.model.channel.ChannelOperation;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.network.agent.NetworkOperations;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannel;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannelFlow;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannelList;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannelPhase;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AgentNetworkTest {
	private final ListingServer server = new ListingServer();
	private final AgentNetwork network = new AgentNetwork(server);

	@Test
	void readsTheChannelsTheServerRegisteredThroughItsAgent() {
		server.channels = AgentChannelList.builder()
				.channel(AgentChannel.builder()
						.id("example:sync")
						.version("2")
						.phase(AgentChannelPhase.PLAY)
						.flow(AgentChannelFlow.SERVERBOUND)
						.optional(true)
						.build())
				.build();

		List<PayloadChannel> channels = network.channels();

		assertEquals(List.of(PayloadChannel.builder()
				.id("example:sync")
				.version("2")
				.phase(ChannelPhase.PLAY)
				.flow(ChannelFlow.SERVERBOUND)
				.optional(true)
				.build()), channels);
		assertEquals(List.of(NetworkOperations.CHANNELS.name()), server.requested);
	}

	@Test
	void keepsAChannelWithoutAFlowOpenInBothDirections() {
		server.channels = AgentChannelList.builder()
				.channel(AgentChannel.builder().id("neoforge:register").version("1").phase(AgentChannelPhase.CONFIGURATION).build())
				.build();

		PayloadChannel channel = network.channels().get(0);

		assertEquals(ChannelPhase.CONFIGURATION, channel.phase());
		assertNull(channel.flow());
	}

	private static final class ListingServer implements RequestChannel {
		private final List<String> requested = new ArrayList<>();
		private AgentChannelList channels = AgentChannelList.builder().build();

		@Override
		public <Q, R> @Nullable R request(@NotNull ChannelOperation<Q, R> channelOperation, @Nullable Q request) {
			requested.add(channelOperation.id());

			return channelOperation.responseType().cast(channels);
		}
	}
}
