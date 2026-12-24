package me.whereareiam.anvil.testkit.tests.runtime.provider;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.player.PlayerCapability;
import me.whereareiam.anvil.api.player.PlayerManager;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.player.config.PlayerOptions;
import me.whereareiam.anvil.api.player.model.PlayerProfile;
import me.whereareiam.anvil.api.player.model.PlayerState;
import me.whereareiam.anvil.api.process.ProcessConsole;
import me.whereareiam.anvil.api.process.ProcessFiles;
import me.whereareiam.anvil.api.process.RunningProcess;
import me.whereareiam.anvil.api.process.ScenarioProcesses;
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.process.type.ProcessState;
import me.whereareiam.anvil.api.process.type.RunningContainer;
import me.whereareiam.anvil.api.process.type.RunningProxy;
import me.whereareiam.anvil.api.process.type.RunningServer;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.wait.model.Expectation;
import me.whereareiam.anvil.capability.api.exception.CapabilityException;
import me.whereareiam.anvil.launcher.AnvilLauncher;
import me.whereareiam.anvil.player.DefaultPlayerService;
import me.whereareiam.anvil.player.api.ProtocolPlayerComposer;
import me.whereareiam.anvil.player.api.library.ProtocolArtifactResolver;
import me.whereareiam.anvil.player.api.library.ProtocolLibraryRegistry;
import me.whereareiam.anvil.player.model.PlayerEnvironment;
import me.whereareiam.anvil.testkit.support.FixtureArtifacts;
import me.whereareiam.anvil.testkit.support.TestExtensionLoader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies external protocol-library selection and capability validation without launching Minecraft.
 */
@Tag("integration")
class ExternalProviderDiscoveryIntegrationTest {
	@TempDir
	Path temporary;

	@Test
	void installsSeveralLibrariesWithoutCreatingThem() throws Exception {
		try (var fixture = new TestExtensionLoader(FixtureArtifacts.extension(), true)) {
			try (var ignored = AnvilLauncher.create(options())) {
				assertEquals(List.of("mcprotocol", "fixture"), List.copyOf(ProtocolLibraryRegistry.discover().ids()));
			}
			assertEquals(List.of(), libraryLifecycle(fixture));
		}
	}

	@Test
	void explicitPlayerScenarioAndEngineChoicesSelectALibraryWhileAnUndeclaredTieIsRefused() throws Exception {
		try (var fixture = new TestExtensionLoader(FixtureArtifacts.extension(), true)) {
			List<String> composed = new ArrayList<>();
			try (var players = new DefaultPlayerService(
					ProtocolLibraryRegistry.discover(),
					options(),
					options().cacheDirectory(),
					artifacts()
			)) {
				AnvilScenario scenario = scenario();
				players.prepare(scenario);
				PlayerManager manager = players.open(scenario, new Processes(), composer(composed), environment());

				var tie = assertThrows(ScenarioValidationException.class, () -> manager.create("Undeclared"));
				assertTrue(tie.getMessage().contains("[mcprotocol, fixture]"), tie.getMessage());
				assertTrue(tie.getMessage().contains("set protocolLibrary"), tie.getMessage());

				manager.create(PlayerOptions.builder().name("Declared").protocolLibrary("fixture").build());
				var unknown = assertThrows(ScenarioValidationException.class,
						() -> manager.create(PlayerOptions.builder().name("Unknown").protocolLibrary("missing").build()));
				assertTrue(unknown.getMessage().contains("Installed: [mcprotocol, fixture]"), unknown.getMessage());

				PlayerManager scoped = players.open(scenario.toBuilder().protocolLibrary("fixture").build(), new Processes(),
						composer(composed), environment());
				scoped.create("ScenarioChoice");
			}

			try (var players = new DefaultPlayerService(ProtocolLibraryRegistry.discover(),
					options().toBuilder().protocolLibrary("fixture").build(), options().cacheDirectory(), artifacts())) {
				players.open(scenario(), new Processes(), composer(composed), environment()).create("EngineChoice");
			}

			assertEquals(List.of("Declared:fixture", "ScenarioChoice:fixture", "EngineChoice:fixture"), composed);
			assertEquals(List.of("created", "created", "closed", "closed", "created", "closed"),
					libraryLifecycle(fixture));
		}
	}

	@Test
	void reportsMissingCapabilitiesBeforeCreatingTheLibrary() throws Exception {
		try (var fixture = new TestExtensionLoader(FixtureArtifacts.brokenExtension(), false);
		     var engine = AnvilLauncher.create(options().toBuilder().eulaAccepted(true).build())) {
			var failure = assertThrows(
					CapabilityException.class,
					() -> engine.start(scenario().toBuilder().name("missing-capability").build())
			);
			assertTrue(failure.getMessage().contains("missing capabilities"));
			assertEquals(List.of(), libraryLifecycle(fixture));
		}
	}

	@Test
	void offlineLibraryHasNoAuthenticationRequirement() throws Exception {
		try (var ignored = new TestExtensionLoader(FixtureArtifacts.extension(), false)) {
			assertTrue(ProtocolLibraryRegistry.discover().require("fixture").authentication(temporary).isEmpty());
		}
	}

	private static PlayerEnvironment environment() {
		return PlayerEnvironment.builder()
				.workers(launch -> { throw new AssertionError("No worker starts before a player connects"); })
				.workerAddresses(name -> InetSocketAddress.createUnresolved("127.0.0.1", 25565))
				.sourceAddressesPreserved(true)
				.machineLoopbackShared(true)
				.build();
	}

	private EngineOptions options() {
		return EngineOptions.builder()
				.cacheDirectory(temporary.resolve("cache"))
				.accountsDirectory(temporary.resolve("accounts"))
				.build();
	}

	private AnvilScenario scenario() {
		return AnvilScenario.builder().name("library-selection").entrypoint("server")
				.server(MinecraftServer.builder().name("server").platform(Platforms.PAPER)
						.distribution(Distribution.remote("1.21.11", "132")).build())
				.build();
	}

	private static ProtocolArtifactResolver artifacts() {
		return (uri, destination, sha256) -> { throw new AssertionError("Selection must not resolve " + uri); };
	}

	private static ProtocolPlayerComposer composer(List<String> composed) {
		return (player, connection, metadata, onDestroyed) -> {
			composed.add(player.name() + ":" + player.libraryId());
			return new SimulatedPlayer() {
				@Override
				public @NotNull String name() {
					return player.name();
				}

				@Override
				public @NotNull MinecraftVersion clientVersion() {
					return player.clientVersion();
				}

				@Override
				public @NotNull PlayerProfile requestedProfile() {
					return player.requestedProfile();
				}

				@Override
				public @Nullable PlayerProfile grantedProfile() {
					return player.grantedProfile();
				}

				@Override
				public @NotNull <C extends PlayerCapability> C capability(@NotNull Class<C> type) {
					throw new UnsupportedOperationException();
				}

				@Override
				public boolean hasCapability(@NotNull Class<? extends PlayerCapability> type) {
					return false;
				}

				@Override
				public int awaitFirst(@NotNull Duration timeout, @NotNull Expectation... expectations) {
					throw new UnsupportedOperationException();
				}

				@Override
				public @NotNull PlayerState state() {
					return PlayerState.builder().destroyed(player.destroyed()).build();
				}

				@Override
				public void destroy() {
					player.destroy();
					onDestroyed.accept(this);
				}
			};
		};
	}


	private static final class Processes implements ScenarioProcesses {
		private final RunningServer server = new Server();

		@Override
		public @NotNull Collection<RunningProcess> all() {
			return List.of(server);
		}

		@Override
		public @NotNull RunningProcess get(@NotNull String name) {
			return server(name);
		}

		@Override
		public @NotNull Collection<RunningServer> servers() {
			return List.of(server);
		}

		@Override
		public @NotNull RunningServer server(@NotNull String name) {
			if (!server.name().equals(name)) throw new NoSuchElementException(name);
			return server;
		}

		@Override
		public @NotNull Collection<RunningProxy> proxies() {
			return List.of();
		}

		@Override
		public @NotNull RunningProxy proxy(@NotNull String name) {
			throw new NoSuchElementException(name);
		}

		@Override
		public @NotNull Collection<RunningContainer> containers() {
			return List.of();
		}

		@Override
		public @NotNull RunningContainer container(@NotNull String name) {
			throw new NoSuchElementException(name);
		}

		@Override
		public @NotNull RunningProcess start(@NotNull String name) {
			return get(name);
		}

		@Override
		public void stop(@NotNull String name) {
			get(name);
		}

		@Override
		public void kill(@NotNull String name) {
			get(name);
		}

		@Override
		public void freeze(@NotNull String name) {
			get(name);
		}

		@Override
		public void thaw(@NotNull String name) {
			get(name);
		}

		@Override
		public @NotNull String dump(@NotNull String name, @NotNull DumpKind kind) {
			return get(name).name() + ".dump";
		}

		@Override
		public @NotNull RunningProcess restart(@NotNull String name) {
			return get(name);
		}
	}

	private static final class Server implements RunningServer {
		private final UUID executionId = UUID.randomUUID();

		@Override
		public @NotNull UUID executionId() {
			return executionId;
		}

		@Override
		public @NotNull String name() {
			return "server";
		}

		@Override
		public @NotNull InetSocketAddress address() {
			return new InetSocketAddress("127.0.0.1", 25565);
		}

		@Override
		public @NotNull ProcessFiles files() {
			throw new UnsupportedOperationException("The fixture process has no files");
		}

		@Override
		public @NotNull ProcessState state() {
			return ProcessState.READY;
		}

		@Override
		public @NotNull ProcessConsole console() {
			throw new UnsupportedOperationException();
		}
	}

	/**
	 * What happened to the fixture's protocol libraries, on whichever machine the scenarios ran.
	 */
	private static List<?> libraryLifecycle(TestExtensionLoader fixture) throws ReflectiveOperationException {
		return (List<?>) fixture.load("external.fixture.protocol.FixtureLibraryProvider").getMethod("lifecycle").invoke(null);
	}
}
