package me.whereareiam.anvil.launcher.adapter.execution.platform;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import org.jetbrains.annotations.NotNull;

import java.util.function.UnaryOperator;

/**
 * Fills the placeholders of a server's or proxy's text assets and arguments: the addresses of the scenario's processes
 * and the forwarding secret of the run, for a mod or plugin that takes players' identities from a proxy; see
 * {@link MinecraftServer#forwarding()}.
 */
@RequiredArgsConstructor
final class ProcessPlaceholders implements UnaryOperator<String> {
	private static final String FORWARDING_SECRET = "${anvil.forwarding.secret}";

	private final @NotNull ProcessAddresses addresses;
	private final @NotNull ForwardingConfiguration forwarding;

	@Override
	public @NotNull String apply(@NotNull String text) {
		String addressed = addresses.resolve(text);
		if (!addressed.contains(FORWARDING_SECRET)) return addressed;
		if (forwarding.secret() == null)
			throw new IllegalArgumentException(FORWARDING_SECRET + " needs a proxy in front of the server, which has none");

		return addressed.replace(FORWARDING_SECRET, forwarding.secret());
	}
}
