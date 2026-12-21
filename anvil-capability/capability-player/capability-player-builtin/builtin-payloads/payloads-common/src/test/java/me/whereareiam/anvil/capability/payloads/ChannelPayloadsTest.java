package me.whereareiam.anvil.capability.payloads;

import me.whereareiam.anvil.capability.payloads.channel.PayloadsChannel;
import me.whereareiam.anvil.capability.payloads.model.ChannelPayload;
import me.whereareiam.anvil.player.api.channel.TestProtocolChannel;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelPayloadsTest {
	private static final Key ACTION = Key.of("example", "action");
	private static final Key RESULT = Key.of("example", "result");
	private static final byte[] PAYLOAD = {1, 42};
	private static final Duration WAIT = Duration.ofSeconds(1);

	@Test
	void sendsACopyOfThePayloadOnItsChannel() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(PayloadsChannel.ID));
		channel.answer(PayloadsChannel.SEND, payload -> null);
		Payloads payloads = new ChannelPayloads(channel);
		byte[] payload = PAYLOAD.clone();

		payloads.send(ACTION, payload);
		payload[0] = 7;

		assertEquals(List.of(PayloadsChannel.SEND.id()), channel.requests());
		ChannelPayload sent = (ChannelPayload) channel.payloads().getFirst();
		assertEquals(ACTION, sent.channel());
		assertArrayEquals(PAYLOAD, sent.payload());
	}

	@Test
	void refusesAPayloadLargerThanAServerAcceptsWithoutSendingIt() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(PayloadsChannel.ID));
		channel.answer(PayloadsChannel.SEND, payload -> null);
		Payloads payloads = new ChannelPayloads(channel);

		assertThrows(IllegalArgumentException.class, () -> payloads.send(ACTION, new byte[Payloads.MAX_PAYLOAD + 1]));
		assertEquals(List.of(), channel.requests());

		payloads.send(ACTION, new byte[Payloads.MAX_PAYLOAD]);
		assertEquals(List.of(PayloadsChannel.SEND.id()), channel.requests());
	}

	@Test
	void reportsTheWorkersRefusalToSend() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(PayloadsChannel.ID));
		channel.answer(PayloadsChannel.SEND, payload -> {
			throw new IllegalStateException("Player 'Alice' did not claim the payload channel 'example:action'");
		});
		Payloads payloads = new ChannelPayloads(channel);

		IllegalStateException refused = assertThrows(IllegalStateException.class, () -> payloads.send(ACTION, PAYLOAD));

		assertTrue(refused.getMessage().contains("did not claim"), refused.getMessage());
	}

	@Test
	void keepsEveryReceivedPayloadInOrder() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(PayloadsChannel.ID));
		Payloads payloads = new ChannelPayloads(channel);

		channel.publish(PayloadsChannel.RECEIVED, new ChannelPayload(RESULT, PAYLOAD));
		channel.publish(PayloadsChannel.RECEIVED, new ChannelPayload(ACTION, new byte[0]));

		assertEquals(List.of(RESULT, ACTION), payloads.received().stream().map(ChannelPayload::channel).toList());
		assertArrayEquals(PAYLOAD, payloads.received().getFirst().payload());
	}

	@Test
	void watchesOnlyPayloadsReceivedSinceItAndContinuesAfterEachMatch() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(PayloadsChannel.ID));
		Payloads payloads = new ChannelPayloads(channel);
		channel.publish(PayloadsChannel.RECEIVED, new ChannelPayload(RESULT, PAYLOAD));
		PayloadWatch answers = payloads.watch();

		assertThrows(IllegalStateException.class, () -> answers.received(RESULT, WAIT));
		assertFalse(answers.expectReceived(RESULT).met());
		answers.neverReceived(RESULT, WAIT);

		channel.publish(PayloadsChannel.RECEIVED, new ChannelPayload(ACTION, new byte[0]));
		channel.publish(PayloadsChannel.RECEIVED, new ChannelPayload(RESULT, new byte[]{9}));

		assertTrue(answers.expectReceived(RESULT).met());
		assertThrows(IllegalStateException.class, () -> answers.neverReceived(RESULT, WAIT));
		assertArrayEquals(new byte[]{9}, answers.received(RESULT, WAIT).payload());
		assertEquals(List.of(), answers.unread());
		assertThrows(IllegalStateException.class, () -> answers.received(RESULT, WAIT));
		answers.neverReceived(RESULT, WAIT);
	}

	@Test
	void waitsForAPayloadTheServerSendsWhileItWaits() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(PayloadsChannel.ID));
		Payloads payloads = new ChannelPayloads(channel);
		PayloadWatch answers = payloads.watch();

		channel.meanwhile(() -> channel.publish(PayloadsChannel.RECEIVED, new ChannelPayload(RESULT, PAYLOAD)));

		assertArrayEquals(PAYLOAD, answers.received(RESULT, WAIT).payload());
		assertEquals(List.of("receive a payload on 'example:result'"), channel.waits());
	}
}
