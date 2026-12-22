package me.whereareiam.anvil.launcher;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.exception.scenario.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.ScenarioEngine;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnvilLauncherTest {
	@Test
	void createsAnApiEngineWithoutStartingAScenarioOrMutatingOptions() {
		EngineOptions options = EngineOptions.builder().protocolLibrary("mcprotocol").build();
		AnvilScenario invalid = AnvilScenario.builder().name("empty").entrypoint("missing").build();
		ScenarioEngine engine = AnvilLauncher.create(options);
		try (engine) {
			assertNull(options.cacheDirectory());
			assertNull(options.javaSelection().requirement().featureVersion());
			assertThrows(ScenarioValidationException.class, () -> engine.start(invalid));
		}

		engine.close();
		assertThrows(IllegalStateException.class, () -> engine.start(invalid));
	}

	@Test
	void assemblesServicesBeforeInstallingCallerExtensions() {
		List<String> installed = new ArrayList<>();
		var builder = AnvilLauncher.builder()
				.options(EngineOptions.builder().protocolLibrary("missing-test-provider").build())
				.extension(registration -> installed.add("installed"));

		assertThrows(IllegalArgumentException.class, builder::build);
		assertTrue(installed.isEmpty());
		assertThrows(IllegalStateException.class, builder::build);
	}

	@Test
	void rollsBackCallerResourcesOnceAndPreservesTheInstallationFailure() {
		List<String> closed = new ArrayList<>();
		var installation = new IllegalStateException("Caller extension failed");
		var cleanup = new IllegalArgumentException("Caller resource cleanup failed");
		var builder = AnvilLauncher.builder()
				.options(EngineOptions.builder().protocolLibrary("mcprotocol").build())
				.extension(registration -> registration.own(() -> closed.add("first")))
				.extension(registration -> {
					registration.own(() -> { closed.add("second"); throw cleanup; });
					throw installation;
				});

		assertSame(installation, assertThrows(IllegalStateException.class, builder::build));
		assertArrayEquals(new Throwable[]{cleanup}, installation.getSuppressed());
		assertEquals(List.of("second", "first"), closed);
		assertThrows(IllegalStateException.class, builder::build);
		assertEquals(List.of("second", "first"), closed);
	}
}
