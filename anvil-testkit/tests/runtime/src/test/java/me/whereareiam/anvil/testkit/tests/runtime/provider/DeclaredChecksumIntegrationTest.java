package me.whereareiam.anvil.testkit.tests.runtime.provider;

import me.whereareiam.anvil.api.engine.config.EngineOptions;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.exception.ScenarioValidationException;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.TestPaperMcBuilds;
import me.whereareiam.anvil.platform.api.PlatformProvider;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Obtain;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Store;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformPlan;
import me.whereareiam.anvil.platform.api.model.PlatformRequest;
import me.whereareiam.anvil.platform.planning.DefaultPlatformPlanner;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.ServiceLoader;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Prepares processes whose declaration names a SHA-256 with the real providers, through the planner embedded in the
 * launcher. The tests run for every provider on the class path, so a platform added later is held to them as well, once
 * {@link #BUILDS} names one of its builds.
 */
@Tag("integration")
class DeclaredChecksumIntegrationTest {
	private static final Map<String, PlatformProvider> PROVIDERS = ServiceLoader.load(PlatformProvider.class).stream()
			.map(ServiceLoader.Provider::get)
			.collect(Collectors.toMap(PlatformProvider::id, Function.identity()));
	private static final Map<String, Distribution> BUILDS = Map.of(
			Platforms.PAPER, Distribution.remote("1.21.11", "133"),
			Platforms.SPIGOT, Distribution.builder().version("1.21.11").build(),
			Platforms.NEOFORGE, Distribution.remote("1.21.1", "21.1.256"),
			Platforms.VELOCITY, Distribution.remote("3.4.0", "559"),
			Platforms.BUNGEECORD, Distribution.remote("BungeeCord", "2119"));
	private static final TestPaperMcBuilds PAPER = new TestPaperMcBuilds("paper", "1.21.11");
	private static final TestPaperMcBuilds VELOCITY = new TestPaperMcBuilds("velocity", "3.4.0");

	/**
	 * The SHA-256 that PaperMC publishes for its builds here, and GitHub for BungeeCord's newest one.
	 */
	private static final String PUBLISHED = TestPaperMcBuilds.CHECKSUM;
	private static final String OTHER = "ab".repeat(32);

	@TempDir
	Path temporary;

	@ParameterizedTest(name = "{0}")
	@MethodSource("platforms")
	void refusesAMalformedChecksumBeforeAnythingIsDownloaded(String platform) {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource();
		AnvilScenario scenario = scenario(platform, pinned(platform, "abc"));

		ScenarioValidationException refused = assertThrows(ScenarioValidationException.class, () -> planner(artifacts).plan(scenario));

		assertEquals("Invalid distribution for process 'lobby': a SHA-256 has 64 hexadecimal digits: abc", refused.getMessage());
		assertEquals(List.of(), artifacts.requests());
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("platforms")
	void checksTheDownloadAgainstTheDeclaredChecksum(String platform) throws IOException {
		TestPlatformArtifactSource artifacts = published();

		prepare(scenario(platform, pinned(platform, PUBLISHED)), artifacts);

		assertEquals(List.of(PUBLISHED), artifacts.requests().stream()
				.filter(Obtain.class::isInstance).map(request -> ((Obtain) request).sha256()).toList());
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("publishedBuilds")
	void refusesADownloadWhosePublisherNamesAnotherChecksum(String platform, String build, Distribution distribution) {
		TestPlatformArtifactSource artifacts = published();
		AnvilScenario scenario = scenario(platform, distribution.toBuilder().sha256(OTHER).build());

		PlatformException refused = assertThrows(PlatformException.class, () -> prepare(scenario, artifacts));

		assertEquals(build + " is published with SHA-256 " + PUBLISHED + ", but process 'lobby' declares " + OTHER, refused.getMessage());
		assertEquals(List.of(), artifacts.requests().stream().filter(Obtain.class::isInstance).toList());
	}

	private static Stream<Arguments> publishedBuilds() {
		return Stream.of(
				arguments(Platforms.PAPER, "Paper 1.21.11 build 133", BUILDS.get(Platforms.PAPER)),
				arguments(Platforms.VELOCITY, "Velocity 3.4.0 build 559", BUILDS.get(Platforms.VELOCITY)),
				arguments(Platforms.BUNGEECORD, "BungeeCord build 2119", Distribution.latest("BungeeCord")));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("platforms")
	void refusesALocalJarWithOtherContentThanDeclared(String platform) throws IOException {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource();
		Path jar = Files.writeString(temporary.resolve("lobby.jar"), "jar");
		AnvilScenario scenario = scenario(platform, Distribution.local(jar).toBuilder().sha256(OTHER).build());

		PlatformException refused = assertThrows(PlatformException.class, () -> prepare(scenario, artifacts));

		assertEquals("The JAR of process 'lobby' has SHA-256 0163f1eea7894350060624d315234d40c508ab251ba121714e234503045faadd, "
				+ "not the declared " + OTHER + ": " + jar, refused.getMessage());
		assertEquals(List.of(), artifacts.requests().stream().filter(Store.class::isInstance).toList());
	}

	private static List<String> platforms() {
		return PROVIDERS.keySet().stream().sorted().toList();
	}

	private static Distribution pinned(String platform, String sha256) {
		Distribution build = BUILDS.get(platform);
		assertNotNull(build, "BUILDS names no build of '" + platform + "', so nothing checks its declared SHA-256");

		return build.toBuilder().sha256(sha256).build();
	}

	private AnvilScenario scenario(String platform, Distribution distribution) {
		var scenario = AnvilScenario.builder().name("checksum").entrypoint("lobby").manual(true);
		if (PROVIDERS.get(platform).configurationType() == MinecraftProxy.class)
			return scenario.proxy(MinecraftProxy.builder().name("lobby").platform(platform).distribution(distribution)
							.server("server").defaultServer("server").build())
					.server(MinecraftServer.builder().name("server").platform(Platforms.PAPER)
							.distribution(BUILDS.get(Platforms.PAPER)).build())
					.build();

		return scenario.server(MinecraftServer.builder().name("lobby").platform(platform).distribution(distribution)
				.minecraftVersion(distribution.isLocal() ? "1.21.11" : null).build()).build();
	}

	/**
	 * Answers what the publisher of every build of {@link #BUILDS} does, with the installation of NeoForge's done.
	 */
	private TestPlatformArtifactSource published() {
		return new TestPlatformArtifactSource()
				.document(PAPER.address("133"), PAPER.document(133)).artifact(PAPER.jar(133), "jar")
				.document(VELOCITY.address("559"), VELOCITY.document(559)).artifact(VELOCITY.jar(559), "jar")
				.document(URI.create("https://api.github.com/repos/SpigotMC/BungeeCord/releases/latest"), """
						{"tag_name": "build/b2119", "assets": [{"name": "BungeeCord.jar", "digest": "sha256:%s"}]}
						""".formatted(PUBLISHED))
				.artifact(URI.create("https://github.com/SpigotMC/BungeeCord/releases/download/build/b2119/BungeeCord.jar"), "jar")
				.artifact(URI.create("https://cdn.getbukkit.org/spigot/spigot-1.21.11.jar"), "jar")
				.artifact(URI.create("https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.256/"
						+ "neoforge-21.1.256-installer.jar"), "jar")
				.installation(temporary.resolve("cache/distributions/neoforge/21.1.256").resolve(PUBLISHED).resolve("server"));
	}

	private void prepare(AnvilScenario scenario, TestPlatformArtifactSource artifacts) throws IOException {
		DefaultPlatformPlanner planner = planner(artifacts);
		PlatformPlan plan = planner.plan(scenario);
		Path work = temporary.resolve("work/lobby");

		planner.resolve(plan.processes().get("lobby"), PlatformRequest.builder().scenario(plan.scenario())
				.workDirectory(work).workspaceGroupDirectory(work.getParent())
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.cacheDirectory(temporary.resolve("cache"))
				.bindAddress("127.0.0.1").port(25565).build());
	}

	private DefaultPlatformPlanner planner(TestPlatformArtifactSource artifacts) {
		return new DefaultPlatformPlanner(EngineOptions.builder().build(), PROVIDERS, artifacts,
				agent -> Path.of("agent.jar"), source -> OptionalInt.empty());
	}
}
