package me.whereareiam.anvil.platform.velocity;

import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import me.whereareiam.anvil.api.exception.ProvisioningException;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Obtain;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource.Read;
import me.whereareiam.anvil.platform.api.distribution.model.ResolvedDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VelocityPlatformProviderTest {
	private static final String CHECKSUM = "3c5465b7800e6be44837450d57684c2f48c9fcb8f30be168d57b9f128704bfbb";

	@TempDir
	Path temporary;

	@Test
	void generatesModernForwardingAndProtectsRuntimeSettings() throws Exception {
		Path jar = Files.writeString(temporary.resolve("velocity.jar"), "jar");
		Path run = Files.createDirectory(temporary.resolve("run"));
		Path work = Files.createDirectory(run.resolve("proxy"));
		Files.writeString(work.resolve("velocity.toml"), "custom = 'retained'\n[advanced]\nexisting = true\n");
		MinecraftServer server = MinecraftServer.builder()
				.name("server")
				.platform(Platforms.PAPER)
				.distribution(Distribution.remote("1.21.11", "132"))
				.build();
		MinecraftProxy proxy = proxy(jar, server.name()).toBuilder()
				.setting("advanced.compression-threshold", "128")
				.setting("custom-list", "[1, 2, 3]")
				.setting("custom-string", "'value with \"quotes\"'")
				.build();
		AnvilScenario scenario = scenario(proxy, server);
		PlatformContext context = context(scenario, work);

		VelocityPlatformProvider provider = new VelocityPlatformProvider();
		assertTrue(provider.jvmArguments(proxy, false).isEmpty(), "Ordinary engine runs retain native console defaults");
		assertEquals(List.of("-Dterminal.ansi=true", "-Dterminal.jline=false"),
				provider.jvmArguments(proxy, true));
		assertEquals(jar.toAbsolutePath(), provider.resolve(proxy, context).jar());
		provider.configure(proxy, context);
		var config = new TomlMapper().readTree(work.resolve("velocity.toml").toFile());
		assertEquals("modern", config.path("player-info-forwarding-mode").asText());
		assertEquals("2.8", config.path("config-version").asText());
		assertEquals("127.0.0.1:25566", config.at("/servers/server").asText());
		assertEquals("test-secret", Files.readString(work.resolve("forwarding.secret")));
		assertEquals("retained", config.path("custom").asText());
		assertEquals(128, config.at("/advanced/compression-threshold").asInt());
		assertTrue(config.at("/advanced/existing").asBoolean());
		assertEquals(3, config.path("custom-list").size());
		assertEquals("value with \"quotes\"", config.path("custom-string").asText());
		provider.configure(proxy, context);

		MinecraftProxy invalid = proxy.toBuilder().setting("bind", "0.0.0.0:1").build();
		assertThrows(PlatformException.class, () -> provider.configure(invalid, context));
		assertThrows(
				PlatformException.class,
				() -> provider.configure(proxy.toBuilder().setting("custom", "unquoted text").build(), context)
		);
		assertThrows(
				PlatformException.class,
				() -> provider.configure(proxy.toBuilder().setting("servers.fake", "'localhost:1'").build(), context)
		);
	}

	@Test
	void keepsTheConfigurationVersionVelocityMigratedTo() throws Exception {
		Path run = Files.createDirectory(temporary.resolve("run"));
		Path work = Files.createDirectory(run.resolve("proxy"));
		Files.writeString(work.resolve("velocity.toml"), "config-version = '3.0'\n[ping-passthrough]\nmode = 'disabled'\n");
		MinecraftServer server = MinecraftServer.builder()
				.name("server")
				.platform(Platforms.PAPER)
				.distribution(Distribution.remote("1.21.11", "132"))
				.build();
		MinecraftProxy proxy = proxy(temporary.resolve("velocity.jar"), server.name());

		new VelocityPlatformProvider().configure(proxy, context(scenario(proxy, server), work));

		var config = new TomlMapper().readTree(work.resolve("velocity.toml").toFile());
		assertEquals("3.0", config.path("config-version").asText());
		assertEquals("disabled", config.at("/ping-passthrough/mode").asText());
	}

	@Test
	void findsAPinnedBuildThatCameOutAfterTheKeptBuildList() throws Exception {
		String builds = "https://fill.papermc.io/v3/projects/velocity/versions/4.3.1/builds";
		URI jar = URI.create("https://fill-data.papermc.io/v1/objects/" + CHECKSUM + "/velocity-4.3.1-45.jar");
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
				.document(URI.create(builds), "[" + build(44) + "]")
				.document(URI.create(builds + "/45"), build(45))
				.artifact(jar, "jar");
		Path destination = temporary.resolve("cache/distributions/velocity/4.3.1/45/velocity-4.3.1-45.jar");

		ResolvedDistribution resolved = resolve("45", artifacts);

		assertEquals(destination, resolved.jar());
		assertEquals("Velocity 4.3.1 build 45", resolved.description());
		assertEquals(List.of(new Read(URI.create(builds + "/45")), new Obtain(jar, destination, CHECKSUM)), artifacts.requests());
	}

	@Test
	void namesThePinnedBuildThatDoesNotExist() {
		URI missing = URI.create("https://fill.papermc.io/v3/projects/velocity/versions/4.3.1/builds/999999");
		TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
				.failure(missing, new ProvisioningException("Download failed with HTTP 404: " + missing));

		PlatformException failure = assertThrows(PlatformException.class, () -> resolve("999999", artifacts));

		assertEquals("Could not read Velocity 4.3.1 build 999999 from PaperMC: Download failed with HTTP 404: " + missing,
				failure.getMessage());
	}

	@ParameterizedTest
	@CsvSource({
			"3.3.0,          3.3.0",
			"3.4.0-SNAPSHOT, 3.4.0",
			"3.5.0-SNAPSHOT, 3.5.0",
			"3.5.1,          3.5.1",
			"4.1.1,          4.1.1"
	})
	void keysVersionDataByVelocityReleaseWithoutItsQualifier(String version, String release) {
		MinecraftProxy proxy = proxy(Path.of("velocity.jar"), "server").toBuilder()
				.distribution(Distribution.remote(version, "1")).build();

		assertEquals(MinecraftVersion.parse(release), new VelocityPlatformProvider().platformVersion(proxy));
	}

	@Test
	void verifiesLoginsAgainstTheDeclaredSessionServer() {
		MinecraftProxy proxy = proxy(Path.of("velocity.jar"), "server");

		assertEquals(List.of("-Dmojang.sessionserver=http://127.0.0.1:25580/session/minecraft/hasJoined"),
				new VelocityPlatformProvider().sessionServerArguments(proxy,
						URI.create("http://127.0.0.1:25580/session/minecraft")));
	}

	@Test
	void leavesAJarWithoutReleaseUnversionedAndRejectsUnreadableVersions() {
		VelocityPlatformProvider provider = new VelocityPlatformProvider();
		MinecraftProxy local = proxy(Path.of("velocity.jar"), "server");

		assertNull(provider.platformVersion(local));
		assertThrows(PlatformException.class, () -> provider.platformVersion(local.toBuilder()
				.distribution(Distribution.remote("latest-velocity", "1")).build()));
		assertNotNull(provider.versionData(), "velocity-versions.toml is packaged with the provider");
	}

	private ResolvedDistribution resolve(String build, TestPlatformArtifactSource artifacts) throws IOException {
		MinecraftServer server = MinecraftServer.builder().name("server").platform(Platforms.PAPER)
				.distribution(Distribution.remote("1.21.11", "132")).build();
		MinecraftProxy proxy = proxy(temporary.resolve("velocity.jar"), server.name()).toBuilder()
				.distribution(Distribution.remote("4.3.1", build)).build();
		PlatformContext context = context(scenario(proxy, server), temporary.resolve("proxy")).toBuilder()
				.artifactSource(artifacts).build();

		return new VelocityPlatformProvider().resolve(proxy, context);
	}

	private String build(int id) {
		return """
				{"id": %1$d, "channel": "STABLE", "downloads": {"server:default": {
				  "name": "velocity-4.3.1-%1$d.jar",
				  "checksums": {"sha256": "%2$s"},
				  "url": "https://fill-data.papermc.io/v1/objects/%2$s/velocity-4.3.1-%1$d.jar"
				}}}
				""".formatted(id, CHECKSUM);
	}

	private MinecraftProxy proxy(Path jar, String server) {
		return MinecraftProxy.builder()
				.name("proxy")
				.platform(Platforms.VELOCITY)
				.distribution(Distribution.local(jar))
				.server(server)
				.defaultServer(server)
				.build();
	}

	private AnvilScenario scenario(MinecraftProxy proxy, MinecraftServer server) {
		return AnvilScenario.builder()
				.name("velocity")
				.entrypoint(proxy.name())
				.server(server)
				.proxy(proxy)
				.build();
	}

	private PlatformContext context(AnvilScenario scenario, Path work) {
		return PlatformContext.builder()
				.scenario(scenario)
				.cacheDirectory(temporary.resolve("cache"))
				.workDirectory(work)
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.bindAddress("127.0.0.1")
				.port(25565)
				.processAddresses(Map.of(
						"proxy", new InetSocketAddress("127.0.0.1", 25565),
						"server", new InetSocketAddress("127.0.0.1", 25566)
				))
				.eulaAccepted(true)
				.artifactSource(new TestPlatformArtifactSource())
				.forwarding(ForwardingConfiguration.builder().mode(ForwardingMode.MODERN).secret("test-secret").build())
				.build();
	}
}
