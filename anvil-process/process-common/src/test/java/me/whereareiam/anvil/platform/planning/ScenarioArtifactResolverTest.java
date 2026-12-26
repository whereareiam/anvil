package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.exception.AnvilException;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.workspace.model.AssetSource;
import me.whereareiam.anvil.api.workspace.model.WorkspaceAsset;
import me.whereareiam.anvil.api.workspace.model.WorkspacePlan;
import me.whereareiam.anvil.platform.api.PlatformAgentSource;
import me.whereareiam.anvil.platform.api.model.PlatformAgentDescriptor;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioArtifactResolverTest {
	@TempDir
	Path temporary;

	@Test
	void resolvesDistributionsAndAssetsWithoutChangingScenarioDeclarations() throws Exception {
		Path jar = Files.createFile(temporary.resolve("test.jar"));
		ScenarioArtifactResolver resolver = new ScenarioArtifactResolver(Map.of("test", jar), name -> jar);
		WorkspacePlan workspace = WorkspacePlan.builder().asset(WorkspaceAsset.builder()
				.source(AssetSource.artifact("test")).target(Path.of("plugins/test.jar")).build()).build();
		MinecraftServer server = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.artifact("test")).workspace(workspace).build();
		AnvilScenario scenario = AnvilScenario.builder().name("test").entrypoint("server").server(server).build();

		MinecraftServer resolved = resolver.resolve(scenario).servers().getFirst();

		assertEquals(jar, resolved.distribution().localJar());
		assertEquals(jar, resolved.workspace().assets().getFirst().source().path());
		assertTrue(server.distribution().isArtifact());
		assertTrue(workspace.assets().getFirst().source().isArtifact());
		WorkspacePlan installed = resolver.installAgent(resolved.workspace(), "test", PlatformAgentDescriptor.builder()
				.entrypointClassName("test.Agent").build());
		assertEquals(2, installed.assets().size());
		assertEquals(1, resolved.workspace().assets().size());
	}

	@Test
	void resolvesADirectoryAsAnAssetButNotAsAServer() throws Exception {
		Path libraries = Files.createDirectory(temporary.resolve("libraries"));
		ScenarioArtifactResolver resolver = new ScenarioArtifactResolver(Map.of("libraries", libraries), name -> libraries);
		MinecraftServer server = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.remote("1.21.11", "1"))
				.workspace(WorkspacePlan.builder().asset(WorkspaceAsset.builder()
						.source(AssetSource.artifact("libraries")).target(Path.of("plugins/libraries")).build()).build())
				.build();
		AnvilScenario scenario = AnvilScenario.builder().name("test").entrypoint("server").server(server).build();

		assertEquals(libraries, resolver.resolve(scenario).servers().getFirst().workspace().assets().getFirst().source().path());

		MinecraftServer started = server.toBuilder().distribution(Distribution.artifact("libraries")).build();
		AnvilException failure = assertThrows(AnvilException.class,
				() -> resolver.resolve(scenario.toBuilder().clearServers().server(started).build()));
		assertTrue(failure.getMessage().contains("is no server JAR but a directory"), failure.getMessage());
	}

	@Test
	void installsThePlatformsAgentExtensionsWhereTheAgentLoadsThem() throws Exception {
		Path agent = Files.createFile(temporary.resolve("agent.jar"));
		Path extension = Files.createFile(temporary.resolve("echo-agent-bukkit.jar"));
		ScenarioArtifactResolver resolver = new ScenarioArtifactResolver(Map.of(), new PlatformAgentSource() {
			@Override
			public @NotNull Path locate(@NotNull PlatformAgentDescriptor descriptor) {
				return agent;
			}

			@Override
			public @NotNull List<Path> extensions(@NotNull String platformId) {
				return platformId.equals("paper") ? List.of(extension) : List.of();
			}
		});
		PlatformAgentDescriptor descriptor = PlatformAgentDescriptor.builder().entrypointClassName("test.Agent").build();

		WorkspacePlan paper = resolver.installAgent(WorkspacePlan.builder().build(), "paper", descriptor);
		WorkspacePlan velocity = resolver.installAgent(WorkspacePlan.builder().build(), "velocity", descriptor);

		assertEquals(List.of(Path.of("plugins", "anvil-platform-agent.jar"),
						Path.of("plugins", "anvil-agent-extensions", "echo-agent-bukkit.jar")),
				paper.assets().stream().map(WorkspaceAsset::target).toList());
		assertEquals(extension, paper.assets().get(1).source().path());
		assertEquals(1, velocity.assets().size());
	}

	@Test
	void keepsAnInlineTextAssetUnchanged() {
		ScenarioArtifactResolver resolver = new ScenarioArtifactResolver(Map.of(), name -> {
			throw new AssertionError("An inline text asset needs no artifact lookup");
		});
		WorkspaceAsset asset = WorkspaceAsset.builder()
				.source(AssetSource.text("level: 1")).target(Path.of("config.yml")).build();
		MinecraftServer server = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.remote("1.21.11", "1"))
				.workspace(WorkspacePlan.builder().asset(asset).build())
				.build();

		MinecraftServer resolved = resolver
				.resolve(AnvilScenario.builder().name("test").entrypoint("server").server(server).build())
				.servers().getFirst();

		assertEquals(asset, resolved.workspace().assets().getFirst());
	}

	@Test
	void rejectsAnUnresolvedAssetBeforeAnyAgentLookup() {
		ScenarioArtifactResolver resolver = new ScenarioArtifactResolver(Map.of(), name -> {
			throw new AssertionError("Agent lookup must happen after artifact validation");
		});
		MinecraftServer server = MinecraftServer.builder().name("server").platform("test")
				.distribution(Distribution.remote("1.21.11", "1"))
				.workspace(WorkspacePlan.builder().asset(WorkspaceAsset.builder()
						.source(AssetSource.artifact("missing")).target(Path.of("plugins/test.jar")).build()).build())
				.build();
		AnvilException failure = assertThrows(AnvilException.class,
				() -> resolver.resolve(AnvilScenario.builder().name("test").entrypoint("server").server(server).build()));
		assertTrue(failure.getMessage().contains("No artifact named 'missing'"));
	}
}
