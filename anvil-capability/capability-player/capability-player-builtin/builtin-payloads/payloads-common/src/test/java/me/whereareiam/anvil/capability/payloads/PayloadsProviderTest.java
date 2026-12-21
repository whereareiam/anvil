package me.whereareiam.anvil.capability.payloads;

import me.whereareiam.anvil.capability.payloads.channel.PayloadsChannel;
import me.whereareiam.anvil.capability.protocol.api.player.TestProtocolPlayerCapabilityContext;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.player.api.channel.TestProtocolChannel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PayloadsProviderTest {
	@Test
	void describesThePayloadsCapabilityForTheLibrariesWithAWorkerSide() {
		PayloadsProvider provider = new PayloadsProvider();

		assertEquals("me.whereareiam.anvil.payloads", PayloadsChannel.ID);
		assertEquals(PayloadsChannel.ID, provider.descriptor().id());
		assertTrue(provider.descriptor().requiredCapabilities().isEmpty());
		assertEquals(Set.of(JavaProtocol.class), provider.requiredProtocols());
		assertEquals(Payloads.class, provider.capability());
	}

	@Test
	void observesReceivedPayloadsWithoutRequestingOnCreation() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(PayloadsChannel.ID));
		new PayloadsProvider().create(new TestProtocolPlayerCapabilityContext(channel));

		assertEquals(List.of(PayloadsChannel.RECEIVED.id()), channel.subscriptions());
		assertTrue(channel.requests().isEmpty());
	}
}
