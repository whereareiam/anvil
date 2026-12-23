package me.whereareiam.anvil.platform.planning;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Obtain;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Store;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DistributionJarsTest {
	private static final URI ADDRESS = URI.create("https://example.org/builds/42/example.jar");
	private static final String FIXTURE = "f16d05ec6b29248d2c61adb1e9263f78e4f7bace1b955014a2d17872cfe4064d";
	private static final String OTHER = "ab".repeat(32);

	private final TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource().artifact(ADDRESS, "fixture");
	private final DistributionJars jars = new DistributionJars(artifacts);

	@TempDir
	Path directory;

	@ParameterizedTest
	@NullSource
	@MethodSource("spellings")
	void handsALocalJarWithTheDeclaredContentToTheWorkbench(@Nullable String declared) throws IOException {
		Path jar = Files.writeString(directory.resolve("server.jar"), "fixture");
		Path copy = directory.resolve("workbench/server.jar");
		artifacts.stored(jar, copy);

		Path stored = jars.stored(server(Distribution.local(directory.resolve("build/../server.jar")), declared));

		assertEquals(copy, stored);
		assertEquals(List.of(new Store(jar)), artifacts.requests());
	}

	private static Stream<String> spellings() {
		return Stream.of(FIXTURE, FIXTURE.toUpperCase());
	}

	@Test
	void refusesALocalJarWithOtherContentThanDeclared() throws IOException {
		Path jar = Files.writeString(directory.resolve("server.jar"), "fixture");

		PlatformException refused = assertThrows(PlatformException.class,
				() -> jars.stored(server(Distribution.local(jar), OTHER)));

		assertEquals("The JAR of process 'server' has SHA-256 " + FIXTURE + ", not the declared " + OTHER + ": " + jar,
				refused.getMessage());
		assertEquals(List.of(), artifacts.requests(), "A JAR with other content is not handed over");
	}

	@Test
	void namesTheProcessWhoseLocalJarDoesNotExist() {
		Path jar = directory.resolve("missing.jar");

		PlatformException refused = assertThrows(PlatformException.class,
				() -> jars.stored(server(Distribution.local(jar), FIXTURE)));

		assertEquals("The JAR of process 'server' does not exist: " + jar, refused.getMessage());
		assertEquals(List.of(), artifacts.requests(), "A JAR that does not exist is not handed over");
	}

	@ParameterizedTest(name = "declared {0}, published {1}")
	@MethodSource("expectations")
	void checksADownloadAgainstTheDeclaredContentOrElseThePublished(
			@Nullable String declared,
			@Nullable String published,
			@Nullable String expected
	) {
		RemoteDistribution build = build(published);

		Path downloaded = jars.downloaded(server(Distribution.remote("1.21.11", "42"), declared), build);

		assertEquals(build.destination(), downloaded);
		assertEquals(List.of(new Obtain(ADDRESS, build.destination(), expected)), artifacts.requests());
	}

	private static Stream<Arguments> expectations() {
		return Stream.of(
				Arguments.of(null, null, null),
				Arguments.of(null, FIXTURE.toUpperCase(), FIXTURE),
				Arguments.of(FIXTURE.toUpperCase(), null, FIXTURE),
				Arguments.of(FIXTURE.toUpperCase(), FIXTURE, FIXTURE)
		);
	}

	@Test
	void refusesADeclaredChecksumThatThePublisherContradicts() {
		MinecraftServer server = server(Distribution.remote("1.21.11", "42"), OTHER);

		PlatformException refused = assertThrows(PlatformException.class, () -> jars.downloaded(server, build(FIXTURE)));

		assertEquals("Example build 42 is published with SHA-256 " + FIXTURE + ", but process 'server' declares " + OTHER,
				refused.getMessage());
		assertEquals(List.of(), artifacts.requests(), "No JAR satisfies both, so none is downloaded");
	}

	@ParameterizedTest
	@NullSource
	@MethodSource("spellings")
	void refusesABuildWhosePublisherNamesNoValidChecksum(@Nullable String declared) {
		MinecraftServer server = server(Distribution.remote("1.21.11", "42"), declared);

		PlatformException refused = assertThrows(PlatformException.class, () -> jars.downloaded(server, build("<html>")));

		assertEquals("Example build 42 is published with an invalid SHA-256", refused.getMessage());
		assertInstanceOf(IllegalArgumentException.class, refused.getCause());
		assertEquals(List.of(), artifacts.requests());
	}

	private MinecraftServer server(Distribution distribution, @Nullable String sha256) {
		return MinecraftServer.builder().name("server").platform("test")
				.distribution(distribution.toBuilder().sha256(sha256).build()).build();
	}

	private RemoteDistribution build(@Nullable String sha256) {
		return RemoteDistribution.builder().uri(ADDRESS).destination(directory.resolve("cache/42/example.jar"))
				.sha256(sha256).description("Example build 42").build();
	}
}
