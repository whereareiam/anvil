package me.whereareiam.anvil.runner.extension;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationDefinition;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationValue;
import me.whereareiam.anvil.tooling.api.type.ObservationTone;
import me.whereareiam.anvil.tooling.extension.api.observation.ToolingObservation;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Binds one validated tooling observation to the targets of its scope.
 */
@RequiredArgsConstructor
final class ObservationBinding<T> {
	private final @NotNull TargetScope<T> scope;
	private final @NotNull ObservationDefinition definition;
	private final @NotNull ToolingObservation<T> handler;

	/**
	 * Describes supported targets. Support and observation failures remain visible as error values.
	 */
	@NotNull List<ObservationDescriptor> describe(@NotNull ScenarioContext context) {
		List<ObservationDescriptor> described = new ArrayList<>();
		for (T target : scope.targets(context)) {
			ObservationValue value;
			try {
				if (!handler.supports(target)) continue;
				value = scope.ready(target)
						? Objects.requireNonNull(handler.observe(target), "Observation returned no value")
						: ObservationValue.builder().text("Target is not ready").build();
			} catch (RuntimeException failure) {
				value = ObservationValue.builder().text(failure.toString())
						.tone(ObservationTone.ERROR).build();
			}

			described.add(ObservationDescriptor.builder()
					.definition(definition)
					.target(scope.descriptor(target))
					.value(value)
					.build());
		}

		return described;
	}
}
