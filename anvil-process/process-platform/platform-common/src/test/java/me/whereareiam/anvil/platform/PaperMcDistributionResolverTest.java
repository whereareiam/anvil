package me.whereareiam.anvil.platform;

import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.BuildSelector;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Obtain;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Read;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Store;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaperMcDistributionResolverTest {
	private final PaperMcDistributionResolver distributions = new PaperMcDistributionResolver("paper", "Paper");
	private final TestPaperMcBuilds builds = new TestPaperMcBuilds("paper", "1.21.11");
	private final TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource();

	@TempDir
	Path temporary;

	@Test
	void readsAPinnedBuildFromItsOwnAddressAndVerifiesItsChecksum() throws IOException {
		artifacts.document(builds.address("133"), builds.document(133)).artifact(builds.jar(133), "jar");
		Path destination = temporary.resolve("cache/distributions/paper/1.21.11/133/paper-1.21.11-133.jar");

		ResolvedDistribution resolved = resolve(Distribution.remote("1.21.11", "133"));

		assertEquals(destination, resolved.jar());
		assertEquals("Paper 1.21.11 build 133", resolved.description());
		assertEquals(List.of(new Read(builds.address("133")),
				new Obtain(builds.jar(133), destination, TestPaperMcBuilds.CHECKSUM)), artifacts.requests());
	}

	@Test
	void keepsTheLatestBuildUnderItsNumber() throws IOException {
		artifacts.document(builds.address("latest"), builds.document(133)).artifact(builds.jar(133), "jar");

		ResolvedDistribution resolved = resolve(Distribution.latest("1.21.11"));

		assertEquals(temporary.resolve("cache/distributions/paper/1.21.11/133/paper-1.21.11-133.jar"), resolved.jar());
		assertEquals("Paper 1.21.11 build 133", resolved.description());
	}

	@ParameterizedTest
	@ValueSource(strings = {"Download failed with HTTP 404", "Resolution metadata is unavailable offline"})
	void namesABuildThatDoesNotExistOrIsNotKeptOffline(String reason) {
		artifacts.failure(builds.address("999999"), new ProvisioningException(reason));

		PlatformException failure = assertThrows(PlatformException.class, () -> resolve(Distribution.remote("1.21.11", "999999")));

		assertEquals("Could not read Paper 1.21.11 build 999999 from PaperMC: " + reason, failure.getMessage());
	}

	@ParameterizedTest
	@ValueSource(strings = {"latest", "0133", "133/.."})
	void refusesAPinThatIsNoBuildNumberWithoutAskingPaperMc(String pin) {
		Distribution distribution = Distribution.remote("1.21.11", pin);

		PlatformException declared = assertThrows(PlatformException.class, () -> distributions.validate(distribution));
		PlatformException resolved = assertThrows(PlatformException.class, () -> resolve(distribution));

		assertEquals("Paper build must be a positive build number: " + pin, declared.getMessage());
		assertEquals(declared.getMessage(), resolved.getMessage());
		assertEquals(List.of(), artifacts.requests());
	}

	@Test
	void requiresAVersionAndABuildOfARemoteDeclaration() {
		Distribution build = Distribution.builder().build(BuildSelector.build("133")).build();
		Distribution version = Distribution.builder().version("1.21.11").build();

		PlatformException versionless = assertThrows(PlatformException.class, () -> distributions.validate(build));
		PlatformException buildless = assertThrows(PlatformException.class, () -> distributions.validate(version));

		assertEquals("Paper version is required for a remote distribution", versionless.getMessage());
		assertEquals("Paper build is required for a remote distribution", buildless.getMessage());
	}

	@ParameterizedTest
	@MethodSource("selections")
	void acceptsEveryWayToSelectAJarBeforeItIsResolved(Distribution distribution) {
		assertDoesNotThrow(() -> distributions.validate(distribution));
	}

	private static Stream<Distribution> selections() {
		return Stream.of(Distribution.remote("1.21.11", "133"), Distribution.latest("1.21.11"),
				Distribution.local(Path.of("paper.jar")), Distribution.artifact("paper"));
	}

	@Test
	void refusesAFileNameThatLeavesTheFolderOfTheBuild() {
		artifacts.document(builds.address("133"), builds.document(133).replace("paper-1.21.11-133.jar", "../paper.jar"));

		PlatformException failure = assertThrows(PlatformException.class, () -> resolve(Distribution.remote("1.21.11", "133")));

		assertEquals("Invalid Paper artifact filename: ../paper.jar", failure.getMessage());
	}

	@Test
	void storesALocalJar() throws IOException {
		Path jar = Files.writeString(temporary.resolve("paper.jar"), "jar");

		ResolvedDistribution resolved = resolve(Distribution.local(jar));

		assertEquals(jar, resolved.jar());
		assertEquals("local Paper", resolved.description());
		assertEquals(List.of(new Store(jar)), artifacts.requests());
	}

	@Test
	void namesALocalJarThatDoesNotExist() {
		Path jar = temporary.resolve("missing.jar");

		PlatformException failure = assertThrows(PlatformException.class, () -> resolve(Distribution.local(jar)));

		assertEquals("Paper JAR does not exist: " + jar, failure.getMessage());
	}

	private ResolvedDistribution resolve(Distribution distribution) throws IOException {
		MinecraftServer server = MinecraftServer.builder().name("server").platform(Platforms.PAPER).distribution(distribution).build();
		Path work = temporary.resolve("server");

		return distributions.resolve(distribution, PlatformContext.builder()
				.scenario(AnvilScenario.builder().name("distribution").entrypoint(server.name()).server(server).build())
				.cacheDirectory(temporary.resolve("cache"))
				.workDirectory(work)
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.bindAddress("127.0.0.1")
				.port(25566)
				.eulaAccepted(true)
				.artifactSource(artifacts)
				.build());
	}
}
