package me.whereareiam.anvil.runner.extension;

import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionDescriptor;
import me.whereareiam.anvil.tooling.api.model.action.definition.ActionDefinition;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionRequest;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionResult;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationDefinition;
import me.whereareiam.anvil.tooling.api.model.action.observation.ObservationDescriptor;
import me.whereareiam.anvil.tooling.extension.api.ToolingExtension;
import me.whereareiam.anvil.tooling.extension.api.ToolingRegistration;
import me.whereareiam.anvil.tooling.extension.api.ToolingRegistry;
import me.whereareiam.anvil.tooling.extension.api.action.ToolingAction;
import me.whereareiam.anvil.tooling.extension.api.action.scoped.ScenarioAction;
import me.whereareiam.anvil.tooling.extension.api.action.scoped.player.PlayerAction;
import me.whereareiam.anvil.tooling.extension.api.action.scoped.process.ProcessAction;
import me.whereareiam.anvil.tooling.extension.api.observation.ToolingObservation;
import me.whereareiam.anvil.tooling.extension.api.observation.scoped.ScenarioObservation;
import me.whereareiam.anvil.tooling.extension.api.observation.scoped.player.PlayerObservation;
import me.whereareiam.anvil.tooling.extension.api.observation.scoped.process.ProcessObservation;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.ServiceLoader;

/**
 * Validates and owns tooling contributions, then binds them to current runtime targets.
 */
public final class ToolingExtensionRegistry implements ToolingRegistry {
	private final Map<String, ActionBinding<?>> actions = new LinkedHashMap<>();
	private final Map<String, ObservationBinding<?>> observations = new LinkedHashMap<>();

	/**
	 * Registers extensions synchronously. Each extension receives a registration object that closes
	 * as soon as its callback returns.
	 *
	 * @param extensions extension implementations discovered on the project runtime
	 */
	public ToolingExtensionRegistry(@NotNull Iterable<ToolingExtension> extensions) {
		for (ToolingExtension extension : extensions)
			try (Registration registration = new Registration()) {
				extension.register(registration);
			}
	}

	/**
	 * Discovers extensions through the current context classloader.
	 *
	 * @return validated registry
	 */
	public static @NotNull ToolingExtensionRegistry discover() {
		ClassLoader loader = Thread.currentThread().getContextClassLoader();
		return new ToolingExtensionRegistry(ServiceLoader.load(ToolingExtension.class,
				loader == null ? ToolingExtensionRegistry.class.getClassLoader() : loader));
	}

	/**
	 * Describes currently applicable actions.
	 *
	 * @param context borrowed scenario context
	 * @return action descriptors
	 */
	@Override
	public @NotNull List<ActionDescriptor> actions(@NotNull ScenarioContext context) {
		return actions.values().stream().flatMap(action -> action.describe(context).stream()).toList();
	}

	/**
	 * Evaluates currently applicable observations.
	 *
	 * @param context borrowed scenario context
	 * @return observation descriptors
	 */
	@Override
	public @NotNull List<ObservationDescriptor> observations(@NotNull ScenarioContext context) {
		return observations.values().stream().flatMap(observation -> observation.describe(context).stream()).toList();
	}

	/**
	 * Resolves, validates, and invokes one current action target.
	 *
	 * @param context borrowed scenario context
	 * @param request request belonging to the active tooling session
	 * @return validated portable result
	 */
	@Override
	public @NotNull ActionResult invoke(@NotNull ScenarioContext context, @NotNull ActionRequest request) {
		ActionBinding<?> action = actions.get(request.actionId());
		if (action == null) throw new NoSuchElementException("Unknown tooling action: " + request.actionId());

		ActionResult supplied = Objects.requireNonNull(action.invoke(context, request), "Action returned no result");
		ActionResult result = supplied.toBuilder().clearRows().rows(supplied.rows().stream().map(List::copyOf).toList()).build();
		if (result.rows().stream().anyMatch(row -> row.size() != result.columns().size()))
			throw new IllegalStateException("Action result row does not match its columns: " + request.actionId());

		return result;
	}

	private void addAction(@NotNull ToolingAction<?> contribution) {
		ActionDefinition definition = ToolingDefinitionValidator.action(contribution.definition());
		ActionBinding<?> bound = switch (contribution) {
			case ScenarioAction action -> new ActionBinding<>(TargetScope.SCENARIO, definition, action);
			case ProcessAction action -> new ActionBinding<>(TargetScope.PROCESS, definition, action);
			case PlayerAction action -> new ActionBinding<>(TargetScope.PLAYER, definition, action);
			default -> throw new IllegalArgumentException(
					"Unsupported tooling action scope; extend ScenarioAction, PlayerAction or ProcessAction.");
		};

		if (actions.putIfAbsent(definition.id(), bound) != null)
			throw new IllegalArgumentException("Duplicate tooling action: " + definition.id());
	}

	private void addObservation(@NotNull ToolingObservation<?> contribution) {
		ObservationDefinition definition = contribution.definition();
		ToolingDefinitionValidator.observation(definition.id());
		ObservationBinding<?> bound = switch (contribution) {
			case ScenarioObservation observation -> new ObservationBinding<>(TargetScope.SCENARIO, definition, observation);
			case ProcessObservation observation -> new ObservationBinding<>(TargetScope.PROCESS, definition, observation);
			case PlayerObservation observation -> new ObservationBinding<>(TargetScope.PLAYER, definition, observation);
			default -> throw new IllegalArgumentException(
					"Unsupported tooling observation scope; extend ScenarioObservation, PlayerObservation or ProcessObservation.");
		};

		if (observations.putIfAbsent(definition.id(), bound) != null)
			throw new IllegalArgumentException("Duplicate tooling observation: " + definition.id());
	}

	private final class Registration implements ToolingRegistration, AutoCloseable {
		private final Thread owner = Thread.currentThread();
		private boolean open = true;

		@Override
		public void action(@NotNull ToolingAction<?> action) {
			ensureOpen();
			addAction(action);
		}

		@Override
		public void observation(@NotNull ToolingObservation<?> observation) {
			ensureOpen();
			addObservation(observation);
		}

		@Override
		public void close() {
			open = false;
		}

		private void ensureOpen() {
			if (!open || Thread.currentThread() != owner)
				throw new IllegalStateException("Tooling registration is closed or accessed from another thread");
		}
	}
}
