package me.whereareiam.anvil.integration.junit;

import me.whereareiam.anvil.api.player.account.AccountPool;
import me.whereareiam.anvil.api.scenario.ScenarioContext;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.engine.config.EnginePropertiesMapper;
import me.whereareiam.anvil.integration.junit.requirement.AccountRequirement;
import me.whereareiam.anvil.integration.junit.requirement.RequirementMode;
import me.whereareiam.anvil.integration.junit.scenario.CleanupFailures;
import me.whereareiam.anvil.integration.junit.scenario.OwnedResources;
import me.whereareiam.anvil.integration.junit.scenario.ScenarioInvocation;
import me.whereareiam.anvil.integration.junit.scenario.ScenarioSelection;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;

import java.lang.reflect.Method;

/**
 * JUnit lifecycle and parameter resolver used by {@link AnvilTest} and {@link AnvilEnvironment} annotations.
 * Every test gets its own scenario from one engine that lives for the test run.
 */
public final class AnvilExtension implements BeforeEachCallback, ParameterResolver {
	private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(AnvilExtension.class);
	private static final String STATE_KEY = "state";
	private static final String ENGINE_KEY = "engine";

	@Override
	public void beforeEach(@NotNull ExtensionContext context) {
		OwnedResources resources = new OwnedResources();
		// A failed invocation has closed the resources already; closing again finds none left.
		ScenarioInvocation invocation = CleanupFailures.undoing(resources::close, () -> {
			Method method = context.getRequiredTestMethod();
			AnvilScenario scenario = ScenarioSelection.scenario(method, context.getRequiredTestClass(), resources);
			AccountRequirement accounts = AccountRequirement.of(method, context.getRequiredTestClass());

			return new ScenarioInvocation(ScenarioInvocation.Start.builder()
					.engine(engine(context))
					.scenario(scenario)
					.outcome(context::getExecutionException)
					.requirement(accounts)
					.resources(resources)
					.requirements(RequirementMode.fromSystemProperties())
					.build());
		});

		invocation.register(registered -> context.getStore(NAMESPACE).put(STATE_KEY, registered));
	}

	/**
	 * Returns the engine of the test run, created by the first Anvil test and closed by JUnit after the last
	 * one. Sharing it lets processes with the engine lifetime serve one test after another.
	 */
	private static ScenarioEngine engine(ExtensionContext context) {
		return context.getRoot().getStore(NAMESPACE).computeIfAbsent(ENGINE_KEY,
				key -> AnvilLauncher.create(EnginePropertiesMapper.fromSystemProperties()), ScenarioEngine.class);
	}

	@Override
	public boolean supportsParameter(ParameterContext parameterContext, @NotNull ExtensionContext context) {
		Class<?> type = parameterContext.getParameter().getType();
		if (type.equals(ScenarioContext.class) || type.equals(AccountPool.class)) return true;

		ScenarioInvocation state = context.getStore(NAMESPACE).get(STATE_KEY, ScenarioInvocation.class);

		return state != null && state.resource(type) != null;
	}

	@Override
	public Object resolveParameter(@NotNull ParameterContext parameterContext, ExtensionContext context) {
		ScenarioInvocation state = context.getStore(NAMESPACE).get(STATE_KEY, ScenarioInvocation.class);
		if (state == null)
			throw new ExtensionConfigurationException(parameterContext.getParameter().getType().getSimpleName()
					+ " requested outside an Anvil test lifecycle");

		Class<?> type = parameterContext.getParameter().getType();
		if (type.equals(ScenarioContext.class)) return state.context();
		if (!type.equals(AccountPool.class)) return state.resource(type);
		if (state.accounts() == null)
			throw new ExtensionConfigurationException("An AccountPool parameter requires @AnvilAccounts on the test or its class");

		return state.accounts();
	}
}
