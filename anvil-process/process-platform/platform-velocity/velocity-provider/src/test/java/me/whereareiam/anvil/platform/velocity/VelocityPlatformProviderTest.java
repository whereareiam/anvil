package me.whereareiam.anvil.platform.velocity;

import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import me.whereareiam.anvil.api.model.MinecraftVersion;
import me.whereareiam.anvil.api.model.process.Distribution;
import me.whereareiam.anvil.api.model.process.MinecraftProxy;
import me.whereareiam.anvil.api.model.process.MinecraftServer;
import me.whereareiam.anvil.api.model.scenario.AnvilScenario;
import me.whereareiam.anvil.api.type.Platforms;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.model.PlatformInstallerCommand;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
				.artifactSource(artifactSource())
				.forwarding(ForwardingConfiguration.builder().mode(ForwardingMode.MODERN).secret("test-secret").build())
				.build();
	}

	private PlatformArtifactSource artifactSource() {
		return new PlatformArtifactSource() {
			@Override
			public @NotNull Path install(@NotNull Path destination, @NotNull PlatformInstallerCommand command) {
				throw new AssertionError("No installation expected");
			}

			@Override
			public @NotNull Path obtain(@NotNull URI uri, @NotNull Path destination, String expectedSha256) {
				throw new AssertionError("No remote artifact expected");
			}

			@Override
			public @NotNull String read(@NotNull URI uri) {
				throw new AssertionError("No remote resource expected");
			}
		};
	}
}
