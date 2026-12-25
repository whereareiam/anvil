package me.whereareiam.anvil.platform.planning.topology;

import lombok.RequiredArgsConstructor;
import me.whereareiam.anvil.api.network.type.ForwardingMode;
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
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ForwardingNegotiatorTest {
	private final ForwardingNegotiator planner = new ForwardingNegotiator();
	private final Map<String, PlatformProvider> providers = Map.of(
			"dual-server", new TestProvider(MinecraftServer.class, List.of(ForwardingMode.MODERN, ForwardingMode.LEGACY)),
			"plain-server", new TestProvider(MinecraftServer.class, List.of(ForwardingMode.NONE)),
			"legacy-server", new TestProvider(MinecraftServer.class, List.of(ForwardingMode.LEGACY)),
			"dual-proxy", new TestProvider(MinecraftProxy.class, List.of(ForwardingMode.MODERN, ForwardingMode.LEGACY)),
			"legacy-proxy", new TestProvider(MinecraftProxy.class, List.of(ForwardingMode.LEGACY)),
			"modern-proxy", new TestProvider(MinecraftProxy.class, List.of(ForwardingMode.MODERN))
	);

	@Test
	void negotiatesDeterministicGroupsWithoutProvisioningOrCredentials() {
		var scenario = AnvilScenario.builder().name("negotiation").entrypoint("proxy")
				.server(server("server", "dual-server")).server(server("direct", "legacy-server"))
				.proxy(proxy("proxy", "dual-proxy", "server")).build();
		var plan = planner.negotiate(ProcessTopology.from(scenario), providers);
		var forwarding = plan.groups().stream().filter(group -> group.processes().contains("proxy")).findFirst().orElseThrow();
		assertEquals(ForwardingMode.MODERN, forwarding.mode());
		assertEquals(Set.of("proxy", "server"), forwarding.processes());
		assertEquals(ForwardingMode.NONE, plan.groups().stream().filter(group -> group.processes().contains("direct"))
				.findFirst().orElseThrow().mode());
		assertEquals(plan.groups(), planner.negotiate(ProcessTopology.from(scenario), providers).groups());
		assertThrows(UnsupportedOperationException.class, () -> forwarding.processes().clear());
	}

	@Test
	void negotiatesOneModeForOverlappingProxyRoutes() {
		var scenario = AnvilScenario.builder().name("shared").entrypoint("first")
				.server(server("lobby", "dual-server")).server(server("game", "legacy-server"))
				.proxy(proxy("first", "dual-proxy", "lobby"))
				.proxy(proxy("second", "dual-proxy", "lobby").toBuilder().server("game").build()).build();
		var plan = planner.negotiate(ProcessTopology.from(scenario), providers);
		assertEquals(1, plan.groups().size());
		assertEquals(4, plan.groups().getFirst().processes().size());
		assertTrue(plan.groups().stream().allMatch(config -> config.mode() == ForwardingMode.LEGACY));
	}

	@Test
	void rejectsIncompatibleModesBeforeProvisioning() {
		var scenario = AnvilScenario.builder().name("incompatible").entrypoint("proxy")
				.server(server("server", "legacy-server"))
				.proxy(proxy("proxy", "modern-proxy", "server")).build();
		ProcessTopology topology = ProcessTopology.from(scenario);

		String refusal = assertThrows(ScenarioValidationException.class,
				() -> planner.negotiate(topology, providers)).getMessage();

		assertTrue(refusal.contains("server (legacy-server 1.21.11) [LEGACY]"), refusal);
		assertTrue(refusal.contains("proxy (modern-proxy 1) [MODERN]"), refusal);
		assertTrue(refusal.contains("forwarding(...)"), refusal);
	}

	@Test
	void takesTheModeAServersScenarioSetsUpInsteadOfItsPlatforms() {
		MinecraftServer declared = server("server", "plain-server").toBuilder().forwarding(ForwardingMode.MODERN).build();
		var scenario = AnvilScenario.builder().name("declared").entrypoint("proxy")
				.server(declared).server(declared.toBuilder().name("direct").build())
				.proxy(proxy("proxy", "dual-proxy", "server")).build();

		var groups = planner.negotiate(ProcessTopology.from(scenario), providers).groups();

		assertEquals(ForwardingMode.MODERN, groups.stream().filter(group -> group.processes().contains("server"))
				.findFirst().orElseThrow().mode());
		assertEquals(ForwardingMode.NONE, groups.stream().filter(group -> group.processes().contains("direct"))
				.findFirst().orElseThrow().mode(), "No proxy hands a direct server an identity");
	}

	@Test
	void refusesADeclaredModeTheProxyDoesNotSend() {
		var scenario = AnvilScenario.builder().name("mismatch").entrypoint("proxy")
				.server(server("server", "dual-server").toBuilder().forwarding(ForwardingMode.LEGACY).build())
				.proxy(proxy("proxy", "modern-proxy", "server")).build();
		assertThrows(ScenarioValidationException.class, () -> planner.negotiate(ProcessTopology.from(scenario), providers));
	}

	@Test
	void rejectsConflictingModernAuthenticationForASharedBackend() {
		var scenario = AnvilScenario.builder().name("authentication").entrypoint("first")
				.server(server("server", "dual-server"))
				.proxy(proxy("first", "modern-proxy", "server"))
				.proxy(proxy("second", "modern-proxy", "server").toBuilder().onlineMode(true).build()).build();
		assertThrows(ScenarioValidationException.class, () -> planner.negotiate(ProcessTopology.from(scenario), providers));
	}

	private MinecraftServer server(String name, String platform) {
		return MinecraftServer.builder().name(name).platform(platform).distribution(Distribution.remote("1.21.11", "1")).build();
	}

	@Test
	void rejectsOnlineAuthenticationOnAForwardedBackend() {
		var scenario = AnvilScenario.builder().name("backend-authentication").entrypoint("proxy")
				.server(server("server", "dual-server").toBuilder().onlineMode(true).build())
				.proxy(proxy("proxy", "dual-proxy", "server").toBuilder().onlineMode(true).build()).build();
		assertThrows(ScenarioValidationException.class, () -> planner.negotiate(ProcessTopology.from(scenario), providers));
	}

	private MinecraftProxy proxy(String name, String platform, String server) {
		return MinecraftProxy.builder().name(name).platform(platform).distribution(Distribution.remote("1", "1"))
				.server(server).defaultServer(server).build();
	}

	@RequiredArgsConstructor
	private static final class TestProvider implements PlatformProvider {
		private final Class<? extends MinecraftProcess> type;
		private final List<ForwardingMode> modes;

		@Override
		public @NotNull String id() {
			return "test";
		}

		@Override
		public @NotNull Class<? extends MinecraftProcess> configurationType() {
			return type;
		}

		@Override
		public @NotNull List<ForwardingMode> forwardingModes() {
			return modes;
		}

		@Override
		public @NotNull RemoteDistribution locate(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
			throw new AssertionError("Negotiation must not locate builds");
		}

		@Override
		public void configure(@NotNull MinecraftProcess process, @NotNull PlatformContext context) {
			throw new AssertionError("Negotiation must not configure processes");
		}

		@Override
		public @NotNull Pattern readinessPattern() {
			return Pattern.compile("ready");
		}

		@Override
		public @NotNull URL versionData() {
			throw new AssertionError("Negotiation must not plan Java");
		}
	}
}
