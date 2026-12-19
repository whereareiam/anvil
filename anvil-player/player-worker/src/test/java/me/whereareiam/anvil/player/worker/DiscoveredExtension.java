package me.whereareiam.anvil.player.worker;

import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

/**
 * An extension the test class path declares as a service, which discovery finds.
 */
public final class DiscoveredExtension implements WorkerExtension<NoNativeSession> {
	static final String ID = "test.discovered";

	@Override
	public @NotNull String id() {
		return ID;
	}

	@Override
	public @NotNull Class<NoNativeSession> nativeSessionType() {
		return NoNativeSession.class;
	}

	@Override
	public @NotNull WorkerBinding bind(
			@NotNull PlayerBindingContext<NoNativeSession> player,
			@NotNull OperationRegistry operations
	) {
		return () -> { };
	}
}
