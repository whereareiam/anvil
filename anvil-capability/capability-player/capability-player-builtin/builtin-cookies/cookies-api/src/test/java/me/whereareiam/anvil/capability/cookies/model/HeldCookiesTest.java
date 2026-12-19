package me.whereareiam.anvil.capability.cookies.model;

import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HeldCookiesTest {
	@Test
	void keepsACopyOfTheCookiesItWasHanded() {
		Map<Key, byte[]> cookies = new HashMap<>(Map.of(Key.of("example", "session"), new byte[]{1, 2}));
		HeldCookies held = new HeldCookies(3, cookies);
		cookies.put(Key.of("example", "other"), new byte[]{3});
		cookies.remove(Key.of("example", "session"));

		assertEquals(3, held.version());
		assertEquals(Map.of(Key.of("example", "session"), held.cookies().get(Key.of("example", "session"))), held.cookies());
		assertArrayEquals(new byte[]{1, 2}, held.cookies().get(Key.of("example", "session")));
	}

	@Test
	void refusesChangesToTheCookiesItHolds() {
		HeldCookies held = new HeldCookies(1, Map.of());

		assertThrows(UnsupportedOperationException.class, () -> held.cookies().put(Key.of("example", "session"), new byte[0]));
	}
}
