package me.whereareiam.anvil.runner.extension;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.scenario.ScenarioAccess;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionTarget;
import me.whereareiam.anvil.tooling.api.type.action.ActionTargetType;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Resolves one typed tooling target family from a live scenario context.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class TargetScope<T> {
	static final TargetScope<ScenarioAccess> SCENARIO = new TargetScope<>(
			ActionTargetType.SCENARIO,
			List::of, context -> context.definition().name(), target -> true);
	static final TargetScope<RunningProcess> PROCESS = new TargetScope<>(
			ActionTargetType.PROCESS,
			context -> List.copyOf(context.processes().all()), RunningProcess::name,
			target -> target.state() == ProcessState.READY);
	static final TargetScope<SimulatedPlayer> PLAYER = new TargetScope<>(
			ActionTargetType.PLAYER,
			context -> List.copyOf(context.players().all()), SimulatedPlayer::name,
			target -> !target.state().destroyed());

	@Getter(AccessLevel.PACKAGE)
	private final @NotNull ActionTargetType type;
	private final @NotNull Function<ScenarioContext, List<T>> targets;
	private final @NotNull Function<T, String> name;
	private final @NotNull Predicate<T> ready;

	@NotNull List<T> targets(@NotNull ScenarioContext context) {
		return targets.apply(context);
	}

	@NotNull String name(@NotNull T target) {
		return name.apply(target);
	}

	boolean ready(@NotNull T target) {
		return ready.test(target);
	}

	@NotNull ActionTarget descriptor(@NotNull T target) {
		return ActionTarget.builder().type(type).name(name(target)).build();
	}
}
