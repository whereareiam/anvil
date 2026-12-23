package me.whereareiam.anvil.platform.bungeecord;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Obtain;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Read;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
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
	void downloadsAPinnedBuildFromItsReleaseWithoutReadingTheApi() throws Exception {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource().artifact(JAR_2119, "jar");
		Path destination = temporary.resolve("cache/distributions/bungeecord/2119/BungeeCord.jar");

		ResolvedDistribution resolved = resolve(Distribution.remote("BungeeCord", "2119"), artifacts);

		assertEquals(destination, resolved.jar());
		assertEquals("BungeeCord build 2119", resolved.description());
		assertEquals(List.of(new Obtain(JAR_2119, destination, null)), artifacts.requests());
	}

	@Test
	void verifiesAPinnedBuildAgainstTheChecksumTheScenarioPins() throws Exception {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource().artifact(JAR_2119, "jar");
		Path destination = temporary.resolve("cache/distributions/bungeecord/2119/BungeeCord.jar");

		resolve(Distribution.remote("BungeeCord", "2119").toBuilder().sha256(CHECKSUM).build(), artifacts);

		assertEquals(List.of(new Obtain(JAR_2119, destination, CHECKSUM)), artifacts.requests());
	}

	@Test
	void resolvesLatestThroughTheLatestReleaseAndVerifiesItsDigest() throws Exception {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
				.document(LATEST, """
						{"tag_name": "build/b2119", "assets": [
						  {"name": "BungeeCord.jar", "digest": "sha256:%s"}
						]}
						""".formatted(CHECKSUM))
				.artifact(JAR_2119, "jar");
		Path destination = temporary.resolve("cache/distributions/bungeecord/2119/BungeeCord.jar");

		ResolvedDistribution resolved = resolve(Distribution.latest("BungeeCord"), artifacts);

		assertEquals(destination, resolved.jar());
		assertEquals(List.of(new Read(LATEST), new Obtain(JAR_2119, destination, CHECKSUM)), artifacts.requests());
	}

	@Test
	void refusesBuildsThatPredateTheReleasesBeforeDownloading() {
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource();

		PlatformException refused = assertThrows(PlatformException.class,
				() -> resolve(Distribution.remote("BungeeCord", "2085"), artifacts));

		assertTrue(refused.getMessage().contains("2112"), refused.getMessage());
		assertEquals(List.of(), artifacts.requests());
	}

	@ParameterizedTest
	@ValueSource(strings = {"lastStableBuild", "02119"})
	void refusesSelectorsThatAreNotBuildNumbers(String build) {
		Distribution distribution = Distribution.remote("BungeeCord", build);

		PlatformException declared = assertThrows(PlatformException.class,
				() -> new BungeeCordDistributionResolver().validate(proxy(distribution)));
		PlatformException resolved = assertThrows(PlatformException.class,
				() -> resolve(distribution, new TestPlatformArtifactSource()));

		assertEquals("BungeeCord build must be a positive build number: " + build, declared.getMessage());
		assertEquals(declared.getMessage(), resolved.getMessage());
	}

	@Test
	void requiresABuildOfARemoteDeclaration() {
		MinecraftProxy proxy = proxy(Distribution.builder().version("BungeeCord").build());

		PlatformException refused = assertThrows(PlatformException.class, () -> new BungeeCordDistributionResolver().validate(proxy));

		assertEquals("BungeeCord build is required for a remote distribution", refused.getMessage());
	}

	@ParameterizedTest
	@MethodSource("selections")
	void acceptsEveryWayToSelectAJarBeforeItIsResolved(Distribution distribution) {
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

		assertThrows(PlatformException.class, () -> resolve(Distribution.latest("BungeeCord"), artifacts));
	}

	private ResolvedDistribution resolve(Distribution distribution, TestPlatformArtifactSource artifacts) throws Exception {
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

		return new BungeeCordDistributionResolver().resolve(proxy, context);
	}

	private MinecraftProxy proxy(Distribution distribution) {
		return MinecraftProxy.builder().name("proxy").platform(Platforms.BUNGEECORD)
				.distribution(distribution).server("server").defaultServer("server").build();
	}
}
