package me.whereareiam.anvil.platform.spigot;

import me.whereareiam.anvil.api.model.process.Distribution;
import me.whereareiam.anvil.api.model.process.MinecraftServer;
import me.whereareiam.anvil.api.model.scenario.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpigotDistributionResolverTest {
	@TempDir
	Path temporary;

	@ParameterizedTest
	@ValueSource(strings = {"1.21.11", "26.1.2"})
	void downloadsTheContentPinnedSupplierArtifactWithoutRunningJava(String version) throws Exception {
		String checksum = "AB".repeat(32);
		var server = server(Distribution.pinned(version, checksum));
		URI supplied = URI.create("https://cdn.getbukkit.org/spigot/spigot-" + version + ".jar");
		var artifacts = new TestPlatformArtifactSource().artifact(supplied, "test artifact");

		var result = new SpigotDistributionResolver().resolve(server, context(server, artifacts));

		assertTrue(Files.isRegularFile(result.jar()));
		assertTrue(result.description().startsWith("GetBukkit Spigot " + version));
		assertEquals(List.of(new TestPlatformArtifactSource.Obtain(supplied, temporary.resolve("distributions/getbukkit/spigot")
				.resolve(version).resolve(checksum.toLowerCase()).resolve("spigot-" + version + ".jar"), checksum.toLowerCase())),
				artifacts.requests(), "The supplier needs no BuildTools metadata request and no installer");
	}

	@Test
	void rejectsUnpinnedAndLegacyBuildSelectorsBeforeDownloading() {
		var artifacts = new TestPlatformArtifactSource();
		for (Distribution distribution : List.of(
				Distribution.remote("1.21.11", "200"),
				Distribution.latest("1.21.11"),
				Distribution.builder().version("1.21.11").build(),
				Distribution.pinned("1.21.11", "invalid"),
				Distribution.pinned("../other", "a".repeat(64)))) {
			MinecraftServer server = server(distribution);
			assertThrows(PlatformException.class, () -> new SpigotPlatformProvider().validateDistribution(server));
			assertThrows(PlatformException.class, () -> new SpigotDistributionResolver().resolve(server, context(server, artifacts)));
		}
		assertEquals(List.of(), artifacts.requests(), "Invalid selectors fail before any download or metadata lookup");
	}

	private MinecraftServer server(Distribution distribution) {
		return MinecraftServer.builder().name("server").platform("spigot").distribution(distribution).build();
	}

	private PlatformContext context(MinecraftServer server, PlatformArtifactSource artifacts) {
		return PlatformContext.builder()
				.scenario(AnvilScenario.builder().name("supplier").entrypoint("server").server(server).build())
				.cacheDirectory(temporary).workDirectory(temporary.resolve("work"))
				.files(new WorkspaceProcessFiles(temporary.resolve("work"), new WorkspaceFiles()))
				.bindAddress("127.0.0.1").port(25565)

				.artifactSource(artifacts).build();
	}
}
