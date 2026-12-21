package me.whereareiam.anvil.platform.spigot;

import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import me.whereareiam.anvil.api.model.process.Distribution;
import me.whereareiam.anvil.api.model.process.MinecraftProxy;
import me.whereareiam.anvil.api.model.process.MinecraftServer;
import me.whereareiam.anvil.api.model.scenario.AnvilScenario;
import me.whereareiam.anvil.api.type.Platforms;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.PlatformArtifactSource;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.model.PlatformInstallerCommand;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpigotPlatformProviderTest {
	@TempDir
	Path temporary;

	@Test
	void configuresLegacyForwardingForProxy() throws Exception {
		Path jar = Files.writeString(temporary.resolve("spigot.jar"), "jar");
		Path work = Files.createDirectory(temporary.resolve("server"));
		Files.writeString(work.resolve("spigot.yml"), "settings:\n  bungeecord: false\n  sample: retained\n");
		MinecraftServer server = MinecraftServer.builder()
				.name("server")
				.platform(Platforms.SPIGOT)
				.minecraftVersion("1.21.11")
				.distribution(Distribution.local(jar))
				.build();
		MinecraftProxy proxy = MinecraftProxy.builder()
				.name("proxy")
				.platform(Platforms.BUNGEECORD)
				.distribution(Distribution.remote("BungeeCord", "1"))
				.server(server.name())
				.defaultServer(server.name())
				.build();
		AnvilScenario scenario = AnvilScenario.builder()
				.name("spigot")
				.entrypoint(proxy.name())
				.server(server)
				.proxy(proxy)
				.build();
		PlatformContext context = PlatformContext.builder()
				.scenario(scenario)
				.cacheDirectory(temporary.resolve("cache"))
				.workDirectory(work)
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.bindAddress("127.0.0.1")
				.port(25566)
				.processAddresses(Map.of(
						"proxy", new InetSocketAddress("127.0.0.1", 25565),
						"server", new InetSocketAddress("127.0.0.1", 25566)
				))
				.eulaAccepted(true)
				.artifactSource(artifactSource())
				.forwarding(ForwardingConfiguration.builder().mode(ForwardingMode.LEGACY).build())
				.build();

		SpigotPlatformProvider provider = new SpigotPlatformProvider();
		assertTrue(provider.jvmArguments(server, false).isEmpty(), "Ordinary engine runs retain native console defaults");
		assertEquals(List.of("-Dorg.jline.terminal.dumb.color=true"),
				provider.jvmArguments(server, true));
		assertEquals(jar.toAbsolutePath(), provider.resolve(server, context).jar());
		provider.configure(server, context);

		assertTrue(Files.readString(work.resolve("spigot.yml")).contains("bungeecord: true"));
		assertTrue(Files.readString(work.resolve("server.properties")).contains("server-port=25566"));
		assertTrue(Files.readString(work.resolve("server.properties")).contains("white-list=false"));
		provider.configure(server, context);
		assertEquals("retained", new YAMLMapper().readTree(work.resolve("spigot.yml").toFile()).at("/settings/sample").asText());
		provider.configure(server, context.toBuilder().forwarding(ForwardingConfiguration.builder().build()).build());
		assertEquals(false, new YAMLMapper().readTree(work.resolve("spigot.yml").toFile()).at("/settings/bungeecord").asBoolean());
	}

	@Test
	void packagesItsVersionDataBesideTheProvider() {
		var data = new SpigotPlatformProvider().versionData();

		assertNotNull(data, "spigot-versions.toml is packaged with the provider");
		assertTrue(data.getPath().endsWith("me/whereareiam/anvil/platform/spigot/spigot-versions.toml"), data.toString());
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
