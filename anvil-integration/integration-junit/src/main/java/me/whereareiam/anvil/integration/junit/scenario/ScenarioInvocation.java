package me.whereareiam.anvil.integration.junit.scenario;

import lombok.Builder;
import lombok.Getter;
import lombok.Value;
import me.whereareiam.anvil.api.player.account.AccountPool;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.exception.ScenarioRequirementsException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.integration.junit.requirement.AccountRequirement;
import me.whereareiam.anvil.integration.junit.requirement.RequirementMode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.opentest4j.TestAbortedException;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Owns one JUnit invocation's scenario from its preparation until ownership transfers to its extension store.
 * The engine is borrowed: it serves every invocation of the test run.
 */
public final class ScenarioInvocation implements AutoCloseable {
	@Getter
	private final @NotNull ScenarioContext context;
	/**
	 * What ended the test, as JUnit records it: empty when the test passed.
	 */
	private final @NotNull Supplier<Optional<Throwable>> outcome;
	@Getter
	private final @Nullable AccountPool accounts;
	private final @NotNull OwnedResources resources;

	private boolean registrationFailed;
	private boolean closed;

	/**
	 * Prepares the scenario, checks the account requirement against the prepared context and only then
	 * starts the scenario's processes, so a test that lacks accounts is skipped without launching them.
	 *
	 * @param start the scenario, its engine, the test's outcome and what the invocation owns besides
	 */
	public ScenarioInvocation(@NotNull Start start) {
		this.outcome = start.outcome();
		this.resources = start.resources();

		ScenarioContext prepared = CleanupFailures.undoing(resources::close,
				() -> prepare(start.engine(), start.scenario(), start.requirements()));
		// A scenario that failed to start has finished itself; one that was never started ends normally.
		CleanupFailures.Cleanup abandon = () -> close(prepared, resources);
		AccountRequirement requirement = start.requirement();
		accounts = requirement == null ? null : CleanupFailures.undoing(abandon, () -> requirement.satisfy(prepared.accounts()));
		CleanupFailures.undoing(abandon, prepared::start);
		context = prepared;
	}

	private static ScenarioContext prepare(ScenarioEngine engine, AnvilScenario scenario, RequirementMode requirements) {
		try {
			return engine.prepare(scenario);
		} catch (ScenarioRequirementsException refused) {
			throw requirements.refuse(refused);
		}
	}

	/**
	 * Finishes a scenario that failed to start, then the objects its factory handed over, each even when the other
	 * fails.
	 */
	private static void close(ScenarioContext prepared, OwnedResources resources) {
		Throwable failure = CleanupFailures.attempt(prepared::close, null);
		failure = CleanupFailures.attempt(resources::close, failure);
		CleanupFailures.rethrow(failure);
	}

	/**
	 * Returns the object of a type that the scenario owns.
	 *
	 * @param type the type, which the object is an instance of
	 * @param <T> the type
	 * @return the object, or null when the scenario owns none of the type
	 */
	public <T> @Nullable T resource(@NotNull Class<T> type) {
		return resources.find(type);
	}

	public void register(@NotNull Consumer<ScenarioInvocation> registration) {
		CleanupFailures.undoing(() -> {
			registrationFailed = true;
			close();
		}, () -> registration.accept(this));
	}

	@Override
	public void close() {
		if (closed) return;
		closed = true;
		try (resources) {
			try {
				if (accounts != null) accounts.close();
			} finally {
				context.finish(!registrationFailed && passed());
			}
		}
	}

	/**
	 * A test that aborted, as one does when an assumption does not hold, was skipped rather than failed: its
	 * scenario ends normally, so the engine keeps its processes for the next test and keeps no failed workspace.
	 */
	private boolean passed() {
		return outcome.get().filter(failure -> !(failure instanceof TestAbortedException)).isEmpty();
	}

	/**
	 * What an invocation starts: the scenario on its borrowed engine, and what it owns and checks besides.
	 */
	@Value
	@Builder
	public static class Start {
		/**
		 * The engine of the test run, which the invocation borrows.
		 */
		@NotNull ScenarioEngine engine;

		/**
		 * The scenario to prepare and start.
		 */
		@NotNull AnvilScenario scenario;

		/**
		 * What ended the test, as JUnit records it: empty when the test passed.
		 */
		@NotNull Supplier<Optional<Throwable>> outcome;

		/**
		 * The accounts the test requires, checked against the prepared context, or null when it requires none.
		 */
		@Nullable AccountRequirement requirement;

		/**
		 * The objects the scenario's factory handed over. They outlive the scenario's processes and are closed last,
		 * also when the scenario fails to start.
		 */
		@NotNull
		@Builder.Default
		OwnedResources resources = new OwnedResources();

		/**
		 * How the test ends when the workbench refuses the scenario for unmet requirements; nothing of the scenario
		 * was prepared then.
		 */
		@NotNull
		@Builder.Default
		RequirementMode requirements = RequirementMode.SKIP;
	}
}
