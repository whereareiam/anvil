package me.whereareiam.anvil.capability.dialogs.model;

import me.whereareiam.anvil.capability.dialogs.model.dialog.Dialog;
import me.whereareiam.anvil.capability.dialogs.model.dialog.RegistryDialog;
import me.whereareiam.anvil.capability.dialogs.type.DialogAfterAction;
import me.whereareiam.anvil.capability.dialogs.type.DialogType;
import me.whereareiam.anvil.player.api.model.Key;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DialogRegistryTest {
	private static final Dialog RULES = Dialog.builder()
			.type(DialogType.NOTICE)
			.typeKey(Key.minecraft("notice"))
			.title("Rules")
			.externalTitle("Rules")
			.closeWithEscape(true)
			.afterAction(DialogAfterAction.CLOSE)
			.build();
	private static final DialogRegistry REGISTRY = new DialogRegistry(List.of(
			new RegistryDialog(Key.minecraft("server_links"), null),
			new RegistryDialog(Key.of("example", "rules"), RULES)
	));

	@Test
	void resolvesARegistryIdToTheDialogTheServerSent() {
		assertEquals(RULES.toBuilder().registryId(1).registryName(Key.of("example", "rules")).build(),
				REGISTRY.resolve(reference(1)));
	}

	@Test
	void namesADialogTheServerLeftOutAndKeepsAnUnknownReference() {
		assertEquals(reference(0).toBuilder().registryName(Key.minecraft("server_links")).build(),
				REGISTRY.resolve(reference(0)));
		assertEquals(reference(7), REGISTRY.resolve(reference(7)));
	}

	@Test
	void findsDialogsByNameOnlyWhenTheServerSentThem() {
		assertEquals(RULES.toBuilder().registryId(1).registryName(Key.of("example", "rules")).build(),
				REGISTRY.find(Key.of("example", "rules")));
		assertNull(REGISTRY.find(Key.minecraft("server_links")));
		assertNull(REGISTRY.find(Key.of("example", "missing")));
	}

	private static Dialog reference(int id) {
		return Dialog.builder()
				.registryId(id)
				.title("")
				.externalTitle("")
				.afterAction(DialogAfterAction.CLOSE)
				.build();
	}
}
