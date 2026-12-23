package me.whereareiam.anvil.capability.network;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.network.model.PayloadChannel;
import me.whereareiam.anvil.api.network.type.ChannelFlow;
import me.whereareiam.anvil.api.network.type.ChannelPhase;
import me.whereareiam.anvil.capability.api.process.RequestChannel;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import me.whereareiam.anvil.capability.network.agent.NetworkOperations;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannel;
import me.whereareiam.anvil.capability.network.agent.model.AgentChannelList;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;

/**
 * The network capability of one NeoForge server, read through its agent channel.
 */
@RequiredArgsConstructor
final class AgentNetwork implements Network {
	private static final ChannelOperation<Void, AgentChannelList> CHANNELS = new ChannelOperation<>(
			NetworkOperations.CHANNELS.name(),
			NetworkOperations.CHANNELS.requestType(),
			NetworkOperations.CHANNELS.responseType(),
			NetworkOperations.CHANNELS.timeout()
	);

	private final @NotNull RequestChannel channel;

	@Override
	public @NotNull List<PayloadChannel> channels() {
		return Objects.requireNonNull(channel.request(CHANNELS, null)).channels().stream()
				.map(AgentNetwork::channel)
				.toList();
	}

	private static PayloadChannel channel(AgentChannel channel) {
		return PayloadChannel.builder()
				.id(channel.id())
				.version(channel.version())
				.phase(ChannelPhase.valueOf(channel.phase().name()))
				.flow(channel.flow() == null ? null : ChannelFlow.valueOf(channel.flow().name()))
				.optional(channel.optional())
				.build();
	}
}
