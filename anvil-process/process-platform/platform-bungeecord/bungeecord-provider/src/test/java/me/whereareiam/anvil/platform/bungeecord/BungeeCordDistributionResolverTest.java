package me.whereareiam.anvil.platform.bungeecord;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Read;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BungeeCordDistributionResolverTest {
	private static final URI LATEST = URI.create(BungeeCordDistributionResolver.LATEST);
	private static final URI JAR_2119 = URI.create("https://github.com/SpigotMC/BungeeCord/releases/download/build/b2119/BungeeCord.jar");
	private static final String CHECKSUM = "3c5465b7800e6be44837450d57684c2f48c9fcb8f30be168d57b9f128704bfbb";

	@TempDir
	Path temporary;

	@Test
	void locatesAPinnedBuildInItsReleaseWithoutReadingTheApi() throws Exception {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource();

		assertEquals(build2119(null), locate(Distribution.remote("BungeeCord", "2119"), artifacts));
		assertEquals(List.of(), artifacts.requests());
	}

	@Test
	void locatesLatestThroughTheLatestReleaseWithItsDigest() throws Exception {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
				.document(LATEST, """
						{"tag_name": "build/b2119", "assets": [
						  {"name": "BungeeCord.jar", "digest": "sha256:%s"}
						]}
						""".formatted(CHECKSUM));

		assertEquals(build2119(CHECKSUM), locate(Distribution.latest("BungeeCord"), artifacts));
		assertEquals(List.of(new Read(LATEST)), artifacts.requests());
	}

	private RemoteDistribution build2119(@Nullable String sha256) {
		return RemoteDistribution.builder()
				.uri(JAR_2119)
				.destination(temporary.resolve("cache/distributions/bungeecord/2119/BungeeCord.jar"))
				.sha256(sha256)
				.description("BungeeCord build 2119")
				.build();
	}

	@Test
	void refusesBuildsThatPredateTheReleasesBeforeDownloading() {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource();

		PlatformException refused = assertThrows(PlatformException.class,
				() -> locate(Distribution.remote("BungeeCord", "2085"), artifacts));

		assertTrue(refused.getMessage().contains("2112"), refused.getMessage());
		assertEquals(List.of(), artifacts.requests());
	}

	@ParameterizedTest
	@ValueSource(strings = {"lastStableBuild", "02119"})
	void refusesSelectorsThatAreNotBuildNumbers(String build) {
		Distribution distribution = Distribution.remote("BungeeCord", build);

		PlatformException declared = assertThrows(PlatformException.class,
				() -> new BungeeCordDistributionResolver().validate(proxy(distribution)));
		PlatformException located = assertThrows(PlatformException.class,
				() -> locate(distribution, new TestPlatformArtifactSource()));

		assertEquals("BungeeCord build must be a positive build number: " + build, declared.getMessage());
		assertEquals(declared.getMessage(), located.getMessage());
	}

	@Test
	void requiresABuildOfARemoteDeclaration() {
		MinecraftProxy proxy = proxy(Distribution.builder().version("BungeeCord").build());

		PlatformException refused = assertThrows(PlatformException.class, () -> new BungeeCordDistributionResolver().validate(proxy));

		assertEquals("BungeeCord build is required for a remote distribution", refused.getMessage());
	}

	@ParameterizedTest
	@MethodSource("selections")
	void acceptsEveryWayToSelectAJar(Distribution distribution) {
		assertDoesNotThrow(() -> new BungeeCordDistributionResolver().validate(proxy(distribution)));
	}

	private static Stream<Distribution> selections() {
		return Stream.of(Distribution.remote("BungeeCord", "2112"), Distribution.latest("BungeeCord"),
				Distribution.local(Path.of("BungeeCord.jar")), Distribution.artifact("proxy"));
	}

	@Test
	void refusesALatestReleaseWithoutTheProxyJar() {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
				.document(LATEST, "{\"tag_name\": \"build/b2120\", \"assets\": []}");

		assertThrows(PlatformException.class, () -> locate(Distribution.latest("BungeeCord"), artifacts));
	}

	private RemoteDistribution locate(Distribution distribution, TestPlatformArtifactSource artifacts) throws Exception {
		MinecraftProxy proxy = proxy(distribution);
		Path work = temporary.resolve("proxy");
		PlatformContext context = PlatformContext.builder()
				.scenario(AnvilScenario.builder().name("bungee").entrypoint(proxy.name()).proxy(proxy).build())
				.cacheDirectory(temporary.resolve("cache"))
				.workDirectory(work)
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.bindAddress("127.0.0.1")
				.port(25565)
				.eulaAccepted(true)
				.artifactSource(artifacts)
				.build();

		return new BungeeCordDistributionResolver().locate(proxy, context);
	}

	private MinecraftProxy proxy(Distribution distribution) {
		return MinecraftProxy.builder().name("proxy").platform(Platforms.BUNGEECORD)
				.distribution(distribution).server("server").defaultServer("server").build();
	}
}
