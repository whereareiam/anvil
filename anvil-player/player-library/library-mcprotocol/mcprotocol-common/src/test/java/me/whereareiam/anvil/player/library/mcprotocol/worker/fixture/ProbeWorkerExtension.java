package me.whereareiam.anvil.player.library.mcprotocol.worker.fixture;

import me.whereareiam.anvil.player.api.model.channel.OperationDescriptor;
import me.whereareiam.anvil.player.api.worker.NoNativeSession;
import me.whereareiam.anvil.player.api.worker.OperationRegistry;
import me.whereareiam.anvil.player.api.worker.PlayerBindingContext;
import me.whereareiam.anvil.player.api.worker.WorkerBinding;
import me.whereareiam.anvil.player.api.worker.WorkerExtension;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * Capability wiring that takes its port's adapter from the worker the way built-in capabilities do, while binding
 * a player, and answers with the adapter's name.
 */
public final class ProbeWorkerExtension implements WorkerExtension<NoNativeSession> {
	public static final String ID = "test.probe";
	public static final OperationDescriptor<Void, String> NAME = new OperationDescriptor<>("test.probe.name", Void.class, String.class);

	public @NotNull String id() { return ID; }
	public @NotNull Optional<String> libraryId() { return Optional.of("mcprotocol"); }
	public @NotNull Class<NoNativeSession> nativeSessionType() { return NoNativeSession.class; }
	public @NotNull WorkerBinding bind(@NotNull PlayerBindingContext<NoNativeSession> player, @NotNull OperationRegistry operations) {
		ProbePackets packets = player.adapter(ProbePackets.class);
		operations.register(NAME, ignored -> packets.name());
		return () -> { };
	}
}
