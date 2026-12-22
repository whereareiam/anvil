package me.whereareiam.anvil.capability.dialogs.java;

import me.whereareiam.anvil.capability.dialogs.click.model.DialogValue;
import me.whereareiam.anvil.capability.dialogs.input.model.DialogInputValue;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtByte;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtFloat;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtInt;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtList;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClickPayloadTest {
	private static final NbtList LIST = new NbtList(List.of(new NbtInt(1), new NbtInt(2)));

	@Test
	void putsEachValueIntoTheDeclaredPayloadTypedByItsKind() {
		NbtCompound payload = ClickPayload.of(NbtCompound.builder()
				.put("source", new NbtString("dialog"))
				.put("password", new NbtString("old"))
				.build(), List.of(
				new DialogValue("password", DialogInputValue.text("secret")),
				new DialogValue("remember", DialogInputValue.toggle(true)),
				new DialogValue("hidden", DialogInputValue.toggle(false)),
				new DialogValue("amount", DialogInputValue.number(2.5F)),
				new DialogValue("mode", DialogInputValue.choice("hard"))
		));

		assertEquals(NbtCompound.builder()
				.put("source", new NbtString("dialog"))
				.put("password", new NbtString("secret"))
				.put("remember", new NbtByte((byte) 1))
				.put("hidden", new NbtByte((byte) 0))
				.put("amount", new NbtFloat(2.5F))
				.put("mode", new NbtString("hard"))
				.build(), payload);
	}

	@Test
	void startsFromAnEmptyCompoundWhenTheActionDeclaredNone() {
		assertEquals(NbtCompound.EMPTY.with("amount", new NbtFloat(1F)),
				ClickPayload.of(null, List.of(new DialogValue("amount", DialogInputValue.number(1)))));
		assertEquals(NbtCompound.EMPTY, ClickPayload.of(null, List.of()));
	}

	@Test
	void keepsTheDeclaredPayloadOfAStaticClick() {
		assertEquals(NbtCompound.builder().put("source", new NbtString("dialog")).put("page", new NbtInt(2)).build(),
				ClickPayload.of(NbtCompound.builder().put("source", new NbtString("dialog")).put("page", new NbtInt(2)).build(),
						List.of()));
	}

	@Test
	void refusesADeclaredPayloadThatIsNotACompound() {
		assertThrows(IllegalArgumentException.class, () -> ClickPayload.of(LIST,
				List.of(new DialogValue("mode", DialogInputValue.text("hard")))));
		assertThrows(IllegalArgumentException.class, () -> ClickPayload.of(LIST, List.of()));
	}
}
