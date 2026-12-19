package me.whereareiam.anvil.capability.dialogs.type;

import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DialogTypeTest {
	@Test
	void findsATypeByItsKey() {
		assertEquals(DialogType.NOTICE, DialogType.of(Key.minecraft("notice")));
		assertEquals(DialogType.MULTI_ACTION, DialogType.of(Key.parse("multi_action")));
		assertEquals(Key.minecraft("dialog_list"), DialogType.DIALOG_LIST.key());
	}

	@Test
	void readsATypeItDoesNotKnowAsOtherWithoutAKey() {
		assertEquals(DialogType.OTHER, DialogType.of(Key.of("example", "wizard")));
		assertNull(DialogType.OTHER.key());
	}
}
