package external.fixture.capability;

import external.fixture.agent.FixtureOperations;
import me.whereareiam.anvil.agent.api.model.AgentOperation;
import me.whereareiam.anvil.capability.api.process.model.ChannelOperation;
import org.jetbrains.annotations.NotNull;

public final class FixtureChannels {
	public static final ChannelOperation<String, String> ECHO = channel(FixtureOperations.ECHO);
	public static final ChannelOperation<String, Void> SET_PREFIX = channel(FixtureOperations.SET_PREFIX);
	public static final ChannelOperation<Void, String> GET_PREFIX = channel(FixtureOperations.GET_PREFIX);
	public static final ChannelOperation<Long, Void> HOLD = channel(FixtureOperations.HOLD);

	private static <Q, R> @NotNull ChannelOperation<Q, R> channel(@NotNull AgentOperation<Q, R> operation) {
		return new ChannelOperation<>(operation.name(), operation.requestType(), operation.responseType(),
				operation.timeout());
	}
}
