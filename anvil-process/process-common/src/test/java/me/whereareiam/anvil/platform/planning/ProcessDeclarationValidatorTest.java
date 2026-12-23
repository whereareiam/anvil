package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProcess;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.net.URL;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessDeclarationValidatorTest {
	private final ProcessDeclarationValidator validator = new ProcessDeclarationValidator();
	private final Map<String, PlatformProvider> providers = Map.of(
			"server", new StubProvider("server", MinecraftServer.class),
			"proxy", new StubProvider("proxy", MinecraftProxy.class)
	);

	@Test
	void acceptsPinnedDirectScenario() {
		assertDoesNotThrow(() -> validator.validate(direct(Distribution.remote("1.21.11", "1")), providers));
	}

	@Test
	void delegatesChecksumSelectionValidationToTheOwningProvider() {
		var server = server("server", Distribution.remote("1.21.11", "1")).toBuilder()
				.distribution(Distribution.pinned("1.21.11", "a".repeat(64))).build();
		var scenario = direct(Distribution.remote("1.21.11", "1")).toBuilder().clearServers().server(server).build();
		assertThrows(ScenarioValidationException.class, () -> validator.validate(scenario, providers));
		AtomicBoolean validated = new AtomicBoolean();
		PlatformProvider supplier = new StubProvider("server", MinecraftServer.class) {
			@Override
			public void validateDistribution(@NotNull MinecraftProcess process) {
				validated.set(true);
			}
		};
		assertDoesNotThrow(() -> validator.validate(scenario, Map.of("server", supplier)));
		assertTrue(validated.get());
	}

	@ParameterizedTest
	@MethodSource("selections")
	void refusesAMalformedChecksumOfAnySelectionBeforeAskingThePlatform(Distribution selection) {
		PlatformProvider provider = new StubProvider("server", MinecraftServer.class) {
			@Override
			public void validateDistribution(@NotNull MinecraftProcess process) {
				throw new AssertionError("The checksum of '" + process.name() + "' is malformed for every platform");
			}
		};
		AnvilScenario scenario = direct(selection.toBuilder().sha256("abc").build());

		ScenarioValidationException refused = assertThrows(ScenarioValidationException.class,
				() -> validator.validate(scenario, Map.of("server", provider)));

		assertEquals("Invalid distribution for process 'server': a SHA-256 has 64 hexadecimal digits: abc", refused.getMessage());
	}

	private static Stream<Distribution> selections() {
		return Stream.of(Distribution.remote("1.21.11", "1"), Distribution.builder().version("1.21.11").build(),
				Distribution.local(Path.of("server.jar")), Distribution.artifact("custom-server"));
	}

	@Test
	void rejectsPlatformConfigurationMismatch() {
		MinecraftServer server = server("server", Distribution.remote("1.21.11", "1")).toBuilder().platform("proxy").build();
		AnvilScenario scenario = AnvilScenario.builder()
				.name("mismatch")
				.entrypoint(server.name())
				.server(server)
				.build();

		assertThrows(ScenarioValidationException.class, () -> validator.validate(scenario, providers));
	}

	@Test
	void requiresNativeVersionForLocalAndArtifactServers() {
		MinecraftServer local = server("server", Distribution.remote("1.21.11", "1")).toBuilder()
				.distribution(Distribution.local(Path.of("server.jar")))
				.minecraftVersion(null)
				.build();
		AnvilScenario scenario = AnvilScenario.builder()
				.name("local")
				.entrypoint(local.name())
				.server(local)
				.build();

		assertThrows(ScenarioValidationException.class, () -> validator.validate(scenario, providers));
		assertDoesNotThrow(() -> validator.validate(
				scenario.toBuilder()
						.clearServers()
						.server(local.toBuilder().minecraftVersion("1.21.11").build())
						.build(),
				providers
		));

		MinecraftServer artifact = local.toBuilder()
				.distribution(Distribution.artifact("custom-server"))
				.minecraftVersion(null)
				.build();
		assertThrows(ScenarioValidationException.class, () -> validator.validate(
				scenario.toBuilder().clearServers().server(artifact).build(),
				providers
		));
	}

	@Test
	void rejectsMovingBuildsForAutomatedScenarios() {
		assertThrows(ScenarioValidationException.class, () -> validator.validate(direct(Distribution.latest("1.21.11")), providers));
		assertDoesNotThrow(() -> validator.validate(direct(Distribution.latest("1.21.11")).toBuilder().manual(true).build(), providers));
	}

	private AnvilScenario direct(Distribution distribution) {
		MinecraftServer server = server("server", distribution);
		return AnvilScenario.builder()
				.name("direct")
				.entrypoint(server.name())
				.server(server)
				.build();
	}

	private MinecraftServer server(String name, Distribution distribution) {
		return MinecraftServer.builder()
				.name(name)
				.platform("server")
				.distribution(distribution)
				.build();
	}

	private static class StubProvider implements PlatformProvider {
		private final String id;
		private final Class<? extends MinecraftProcess> type;

		private StubProvider(String id, Class<? extends MinecraftProcess> type) {
			this.id = id;
			this.type = type;
		}

		@Override
		public @NotNull String id() {
			return id;
		}

		@Override
		public @NotNull Class<? extends MinecraftProcess> configurationType() {
			return type;
		}

		@Override
		public @NotNull RemoteDistribution locate(@NonNull MinecraftProcess process, @NonNull PlatformContext context) {
			throw new UnsupportedOperationException();
		}

		@Override
		public void configure(@NonNull MinecraftProcess process, @NonNull PlatformContext context) {
			throw new UnsupportedOperationException();
		}

		@Override
		public @NotNull Pattern readinessPattern() {
			return Pattern.compile("ready");
		}

		@Override
		public @NotNull URL versionData() {
			throw new AssertionError("Declaration validation must not plan Java");
		}
	}
}
