package me.whereareiam.anvil.capability.cookies;

import me.whereareiam.anvil.capability.cookies.channel.CookiesChannel;
import me.whereareiam.anvil.capability.cookies.model.CookieKey;
import me.whereareiam.anvil.capability.cookies.model.CookieRequest;
import me.whereareiam.anvil.capability.cookies.model.HeldCookies;
import me.whereareiam.anvil.capability.cookies.model.StoredCookie;
import me.whereareiam.anvil.player.api.channel.TestProtocolChannel;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelCookiesTest {
	private static final byte[] TICKET = "ticket".getBytes(StandardCharsets.UTF_8);
	private static final Duration WAIT = Duration.ofSeconds(1);

	@Test
	void keepsEveryRequestInOrderWithItsAnswer() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(CookiesChannel.ID));
		Cookies cookies = new ChannelCookies(channel);

		channel.publish(CookiesChannel.REQUESTED, new CookieRequest(Key.of("example", "ticket"), TICKET));
		channel.publish(CookiesChannel.REQUESTED, new CookieRequest(Key.of("example", "ticket"), null));

		List<CookieRequest> requests = cookies.requests();
		assertEquals(2, requests.size());
		assertArrayEquals(TICKET, requests.get(0).answer());
		assertNull(requests.get(1).answer());
	}

	@Test
	void watchesOnlyRequestsMadeSinceItAndContinuesAfterEachMatch() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(CookiesChannel.ID));
		Cookies cookies = new ChannelCookies(channel);
		channel.publish(CookiesChannel.REQUESTED, new CookieRequest(Key.of("example", "ticket"), TICKET));
		CookieWatch asked = cookies.watch();

		assertThrows(IllegalStateException.class, () -> asked.requested(Key.of("example", "ticket"), WAIT));
		assertFalse(asked.expectRequested(Key.of("example", "ticket")).met());
		asked.neverRequested(Key.of("example", "ticket"), WAIT);

		channel.publish(CookiesChannel.REQUESTED, new CookieRequest(Key.of("example", "ticket"), null));

		assertTrue(asked.expectRequested(Key.of("example", "ticket")).met());
		assertThrows(IllegalStateException.class, () -> asked.neverRequested(Key.of("example", "ticket"), WAIT));
		assertNull(asked.requested(Key.of("example", "ticket"), WAIT).answer());
		assertEquals(List.of(), asked.unread());
		assertThrows(IllegalStateException.class, () -> asked.requested(Key.of("example", "ticket"), WAIT));
		asked.neverRequested(Key.of("example", "ticket"), WAIT);
	}

	@Test
	void readsAKeyWithoutANamespaceAsAMinecraftKey() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(CookiesChannel.ID));
		Cookies cookies = new ChannelCookies(channel);
		channel.publish(CookiesChannel.HELD, new HeldCookies(1, Map.of(Key.minecraft("ticket"), TICKET)));

		CookieWatch asked = cookies.watch();
		channel.publish(CookiesChannel.REQUESTED, new CookieRequest(Key.minecraft("ticket"), TICKET));

		assertArrayEquals(TICKET, asked.requested(Key.minecraft("ticket"), WAIT).answer());
		assertArrayEquals(TICKET, cookies.stored(Key.minecraft("ticket"), WAIT));
	}

	@Test
	void keepsTheLatestHeldCookiesWhicheverWayTheyArrive() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(CookiesChannel.ID));
		Cookies cookies = new ChannelCookies(channel);
		channel.answer(CookiesChannel.STORE, cookie -> new HeldCookies(3, Map.of(Key.of("example", "ticket"), TICKET)));

		cookies.store(Key.of("example", "ticket"), TICKET);
		channel.publish(CookiesChannel.HELD, new HeldCookies(2, Map.of()));

		assertArrayEquals(TICKET, cookies.stored().get(Key.of("example", "ticket")));
		channel.publish(CookiesChannel.HELD, new HeldCookies(4, Map.of()));
		assertEquals(Map.of(), cookies.stored());
	}

	@Test
	void sendsNormalizedKeysAndCopiesOfPayloads() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(CookiesChannel.ID));
		channel.answer(CookiesChannel.STORE, cookie -> new HeldCookies(1, Map.of()));
		channel.answer(CookiesChannel.REMOVE, key -> new HeldCookies(2, Map.of()));
		Cookies cookies = new ChannelCookies(channel);
		byte[] payload = TICKET.clone();

		cookies.store(Key.minecraft("ticket"), payload);
		payload[0] = 'X';
		cookies.remove(Key.of("example", "ticket"));

		assertEquals(List.of(CookiesChannel.STORE.id(), CookiesChannel.REMOVE.id()), channel.requests());
		StoredCookie stored = (StoredCookie) channel.payloads().get(0);
		assertEquals(Key.minecraft("ticket"), stored.key());
		assertArrayEquals(TICKET, stored.payload());
		assertEquals(new CookieKey(Key.of("example", "ticket")), channel.payloads().get(1));
	}

	@Test
	void returnsCopiesOfTheHeldPayloads() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(CookiesChannel.ID));
		Cookies cookies = new ChannelCookies(channel);
		channel.publish(CookiesChannel.HELD, new HeldCookies(1, Map.of(Key.of("example", "ticket"), TICKET.clone())));

		cookies.stored().get(Key.of("example", "ticket"))[0] = 'X';
		cookies.stored(Key.of("example", "ticket"), WAIT)[1] = 'X';

		assertArrayEquals(TICKET, cookies.stored().get(Key.of("example", "ticket")));
	}

	@Test
	void refusesAPayloadLargerThanACookieHolds() {
		TestProtocolChannel channel = new TestProtocolChannel(Set.of(CookiesChannel.ID));
		channel.answer(CookiesChannel.STORE, cookie -> new HeldCookies(1, Map.of()));
		Cookies cookies = new ChannelCookies(channel);

		assertThrows(IllegalArgumentException.class,
				() -> cookies.store(Key.of("example", "ticket"), new byte[Cookies.MAX_PAYLOAD + 1]));

		cookies.store(Key.of("example", "ticket"), new byte[Cookies.MAX_PAYLOAD]);
		assertEquals(List.of(CookiesChannel.STORE.id()), channel.requests());
	}

	@Test
	void holdsNoCookiesBeforeTheWorkerReportsAny() {
		Cookies cookies = new ChannelCookies(new TestProtocolChannel(Set.of(CookiesChannel.ID)));

		assertEquals(Map.of(), cookies.stored());
		assertEquals(List.of(), cookies.requests());
		assertThrows(IllegalStateException.class, () -> cookies.stored(Key.of("example", "ticket"), WAIT));
	}
}
