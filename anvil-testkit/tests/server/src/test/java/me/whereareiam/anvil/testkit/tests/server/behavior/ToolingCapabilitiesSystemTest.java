package me.whereareiam.anvil.testkit.tests.server.behavior;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.capability.messages.Messages;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import me.whereareiam.anvil.runner.RunnerSession;
import me.whereareiam.anvil.runner.scenario.ScenarioRepository;
import me.whereareiam.anvil.testkit.tests.server.scenario.CompatibilityScenarioFactory;
import me.whereareiam.anvil.tooling.api.model.action.binding.ActionTarget;
import me.whereareiam.anvil.tooling.api.model.action.invocation.ActionRequest;
import me.whereareiam.anvil.tooling.api.type.action.ActionTargetType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolingCapabilitiesSystemTest {
	@ParameterizedTest
	@ValueSource(strings = {"1.21.11", "26.1.2"})
	void discoversBuiltinControlsAndObservesNativeConnectionChanges(String version) {
		var scenario = CompatibilityScenarioFactory.releaseScenario(MinecraftVersion.parse(version));
		AtomicReference<Session> connection = new AtomicReference<>();
		AtomicReference<Messages> messages = new AtomicReference<>();
		scenario = scenario.toBuilder().setupHook(context -> {
			var player = context.players().create("ToolingProbe");
			Session session = player.capability(Session.class);
			Messages channel = player.capability(Messages.class);
			session.connect();
			session.connected();
			channel.received("anvil:welcome");
			connection.set(session);
			messages.set(channel);
		}).build();
		var options = EngineOptions.builder().eulaAccepted(true).workDirectory(Path.of("build", "tooling-actions-live")).build();
		String identity = "embedded:" + scenario.name();
		try (RunnerSession runner = new RunnerSession(() -> AnvilLauncher.create(options),
				ScenarioRepository.fromScenarios(List.of(scenario)))) {
			runner.start(identity, null);
			assertEquals("Connected", runner.snapshot().observations().stream()
					.filter(value -> value.definition().id().equals("anvil.session.connection"))
					.findFirst()
					.orElseThrow()
					.value()
					.text());
			assertTrue(runner.invoke(request(runner, "anvil.messages.command", "anvil-fixture ping")).successful());
			messages.get().received("anvil:pong", Duration.ofSeconds(10));
			assertTrue(runner.invoke(request(runner, "anvil.messages.chat", "tooling-extension-chat")).successful());
			messages.get().received("tooling-extension-chat", Duration.ofSeconds(10));
			connection.get().disconnect();
			connection.get().disconnected();
			assertEquals("Disconnected", runner.snapshot().observations().stream()
					.filter(value -> value.definition().id().equals("anvil.session.connection"))
					.findFirst()
					.orElseThrow()
					.value()
					.text());
			assertTrue(runner.snapshot().actions().stream().noneMatch(action -> action.availability().enabled()));
			assertThrows(IllegalStateException.class, () -> runner.invoke(request(runner, "anvil.messages.command", "anvil-fixture ping")));
		}
	}

	private ActionRequest request(RunnerSession runner, String id, String text) {
		return ActionRequest.builder().sessionId(runner.snapshot().sessionId()).actionId(id)
				.target(ActionTarget.builder().type(ActionTargetType.PLAYER).name("ToolingProbe").build())
				.argument("text", text).build();
	}
}
