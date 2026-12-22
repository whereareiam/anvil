package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessDebuggingTest {
	private final AnvilScenario scenario = AnvilScenario.builder()
			.name("network")
			.entrypoint("proxy")
			.server(MinecraftServer.builder().name("lobby").platform("paper").distribution(Distribution.remote("1.21.11", "132")).build())
			.proxy(MinecraftProxy.builder().name("proxy").platform("velocity").distribution(Distribution.remote("3.5.1", "615"))
					.server("lobby").defaultServer("lobby").build())
			.build();

	@Test
	void leavesAScenarioAloneWhenNothingIsDebugged() {
		assertSame(scenario, ProcessDebugging.apply(scenario, EngineOptions.builder().build()));
		assertSame(scenario, ProcessDebugging.apply(scenario, EngineOptions.builder().debugProcess("elsewhere").build()));
	}

	@Test
	void givesANamedProcessADebugListenerAndAgent() {
		AnvilScenario debugged = ProcessDebugging.apply(scenario, EngineOptions.builder().debugProcess("proxy").build());

		MinecraftProxy proxy = debugged.proxies().getFirst();
		assertEquals(List.of("debug"), proxy.listeners());
		assertEquals(List.of("-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:${anvil.process.proxy.listener.debug}"),
				proxy.jvmArguments());
		assertEquals(scenario.servers(), debugged.servers());
		assertEquals(scenario.processTimeouts(), debugged.processTimeouts());
	}

	@Test
	void waitsLongEnoughForADebuggerToAttachWhenEveryProcessSuspends() {
		AnvilScenario debugged = ProcessDebugging.apply(scenario, EngineOptions.builder().debugProcess("*").debugSuspend(true).build());

		assertTrue(debugged.servers().getFirst().jvmArguments().getFirst().contains("suspend=y"));
		assertTrue(debugged.proxies().getFirst().jvmArguments().getFirst().contains("suspend=y"));
		assertEquals(Duration.ofMinutes(30), debugged.processTimeouts().startup());
	}
}
