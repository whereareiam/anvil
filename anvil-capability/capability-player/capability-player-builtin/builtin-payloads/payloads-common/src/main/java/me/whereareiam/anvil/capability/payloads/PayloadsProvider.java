package me.whereareiam.anvil.capability.payloads;

import me.whereareiam.anvil.capability.api.model.CapabilityDescriptor;
import me.whereareiam.anvil.capability.payloads.channel.PayloadsChannel;
import me.whereareiam.anvil.capability.protocol.api.player.ProtocolPlayerCapabilityContext;
import me.whereareiam.anvil.capability.protocol.api.player.ProtocolPlayerCapabilityProvider;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/**
 * Host-side provider for the player's custom payloads over its typed channel, for the libraries the payloads family
 * has a worker side for. Composition creates it only for players whose worker installed the payloads extension.
 */
public final class PayloadsProvider implements ProtocolPlayerCapabilityProvider<Payloads> {
	@Override
	public @NotNull CapabilityDescriptor descriptor() {
		return CapabilityDescriptor.builder()
				.id(PayloadsChannel.ID)
				.build();
	}

	@Override
	public @NotNull Set<Class<?>> requiredProtocols() {
		return Set.of(JavaProtocol.class);
	}

	@Override
	public @NotNull Class<Payloads> capability() {
		return Payloads.class;
	}

	@Override
	public @NotNull Payloads create(@NotNull ProtocolPlayerCapabilityContext context) {
		return new ChannelPayloads(context.channel());
	}
}
