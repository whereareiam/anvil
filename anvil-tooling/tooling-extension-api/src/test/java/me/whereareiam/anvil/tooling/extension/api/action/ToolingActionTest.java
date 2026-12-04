package me.whereareiam.anvil.tooling.extension.api.action;

import me.whereareiam.anvil.tooling.api.model.action.binding.ActionAvailability;
import me.whereareiam.anvil.tooling.api.model.action.definition.ActionDefinition;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionResult;
import me.whereareiam.anvil.tooling.extension.api.model.ToolingArguments;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolingActionTest {
	private static final ActionDefinition GREET = ActionDefinition.builder()
			.id("example.greet")
			.displayName("Greet")
			.build();

	private final Greet action = new Greet();

	@Test
	void keepsTheDefinitionItWasRegisteredWith() {
		assertSame(GREET, action.definition());
	}

	@Test
	void appliesToEveryTargetAndIsReadyUnlessItSaysOtherwise() {
		ActionAvailability availability = action.availability("lobby");

		assertTrue(action.supports("lobby"));
		assertTrue(availability.enabled());
		assertNull(availability.reason());
	}

	@Test
	void runsWithTheValidatedArguments() {
		ActionResult result = action.execute("lobby", new ToolingArguments(Map.of("name", "Alice")));

		assertTrue(result.successful());
		assertEquals("Hello, Alice, from lobby", result.message());
	}

	private static final class Greet extends ToolingAction<String> {
		private Greet() {
			super(GREET);
		}

		@Override
		public @NotNull ActionResult execute(@NotNull String target, @NotNull ToolingArguments arguments) {
			return ActionResult.builder().message("Hello, " + arguments.text("name") + ", from " + target).build();
		}
	}
}
