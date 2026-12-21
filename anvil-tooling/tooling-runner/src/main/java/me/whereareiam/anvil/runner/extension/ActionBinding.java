package me.whereareiam.anvil.runner.extension;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionAvailability;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.definition.ActionDefinition;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionRequest;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionResult;
import me.whereareiam.anvil.tooling.extension.api.action.ToolingAction;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Binds one validated tooling action to the targets of its scope.
 */
@RequiredArgsConstructor
final class ActionBinding<T> {
	private final @NotNull TargetScope<T> scope;
	private final @NotNull ActionDefinition definition;
	private final @NotNull ToolingAction<T> handler;

	/**
	 * Describes supported targets. A failing support check is shown as an unavailable action rather
	 * than propagated, so one contribution cannot break snapshots or the environment lifecycle.
	 */
	@NotNull List<ActionDescriptor> describe(@NotNull ScenarioContext context) {
		List<ActionDescriptor> described = new ArrayList<>();
		for (T target : scope.targets(context)) {
			ActionAvailability availability;
			try {
				if (!handler.supports(target)) continue;
				availability = availability(target);
			} catch (RuntimeException failure) {
				availability = ActionAvailability.builder().enabled(false)
						.reason("Support check failed: " + failure).build();
			}

			described.add(ActionDescriptor.builder()
					.definition(definition)
					.target(scope.descriptor(target))
					.availability(availability)
					.build());
		}

		return described;
	}

	@NotNull ActionResult invoke(@NotNull ScenarioContext context, @NotNull ActionRequest request) {
		if (scope.type() != request.target().type()) throw new IllegalArgumentException("Action target type does not match");
		T target = scope.targets(context).stream().filter(value -> scope.name(value).equals(request.target().name()))
				.findFirst()
				.orElseThrow(() -> new NoSuchElementException("Action target no longer exists: " + request.target().name()));
		if (!handler.supports(target)) throw new IllegalStateException("Target no longer supports this action");
		ActionAvailability availability = availability(target);
		if (!availability.enabled())
			throw new IllegalStateException(availability.reason() == null ? "Action is unavailable" : availability.reason());

		return handler.execute(target, ToolingDefinitionValidator.arguments(definition, request.arguments()));
	}

	private @NotNull ActionAvailability availability(@NotNull T target) {
		if (!scope.ready(target)) return ActionAvailability.builder().enabled(false).reason("Target is not ready").build();
		try {
			return Objects.requireNonNull(handler.availability(target), "Action returned no availability");
		} catch (RuntimeException failure) {
			return ActionAvailability.builder().enabled(false).reason("Availability check failed: " + failure).build();
		}
	}
}
