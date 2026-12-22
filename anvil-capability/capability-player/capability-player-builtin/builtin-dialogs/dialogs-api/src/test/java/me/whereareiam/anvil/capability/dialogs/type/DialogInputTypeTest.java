package me.whereareiam.anvil.capability.dialogs.type;

import me.whereareiam.anvil.capability.dialogs.input.model.DialogInputValue;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class DialogInputTypeTest {
	private static final Map<DialogInputType, DialogInputValue> VALUES = Map.of(
			DialogInputType.TEXT, DialogInputValue.text("Alice"),
			DialogInputType.BOOLEAN, DialogInputValue.toggle(true),
			DialogInputType.SINGLE_OPTION, DialogInputValue.choice("red"),
			DialogInputType.NUMBER_RANGE, DialogInputValue.number(4.5F)
	);

	@Test
	void holdsOnlyTheKindOfValueOfItsInputs() {
		for (DialogInputType type : DialogInputType.values()) {
			for (Map.Entry<DialogInputType, DialogInputValue> value : VALUES.entrySet())
				assertEquals(type == value.getKey(), type.holds(value.getValue()), type + " holding " + value.getValue());
		}
	}

	@Test
	void holdsNoValueForAnInputTypeItDoesNotKnow() {
		for (DialogInputValue value : VALUES.values())
			assertFalse(DialogInputType.OTHER.holds(value), value.toString());
	}
}
