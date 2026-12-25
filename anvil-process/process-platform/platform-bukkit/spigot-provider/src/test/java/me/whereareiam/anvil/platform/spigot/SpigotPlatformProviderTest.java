package me.whereareiam.anvil.platform.spigot;

import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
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
		Path work = Files.createDirectory(temporary.resolve("server"));
		Files.writeString(work.resolve("spigot.yml"), "settings:\n  bungeecord: false\n  sample: retained\n");
		MinecraftServer server = MinecraftServer.builder()
				.name("server")
				.platform(Platforms.SPIGOT)
				.distribution(Distribution.pinned("1.21.11", "a".repeat(64)))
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
				.artifactSource(new TestPlatformArtifactSource())
				.forwarding(ForwardingConfiguration.builder().mode(ForwardingMode.LEGACY).build())
				.build();

		SpigotPlatformProvider provider = new SpigotPlatformProvider();
		assertTrue(provider.jvmArguments(server, false).isEmpty(), "Ordinary engine runs retain native console defaults");
		assertEquals(List.of("-Dorg.jline.terminal.dumb.color=true"),
				provider.jvmArguments(server, true));
		provider.configure(server, context);

		assertTrue(Files.readString(work.resolve("spigot.yml")).contains("bungeecord: true"));
		assertTrue(Files.readString(work.resolve("server.properties")).contains("server-port=25566"));
		assertTrue(Files.readString(work.resolve("server.properties")).contains("white-list=false"));
		provider.configure(server, context);
		assertEquals("retained", new YAMLMapper().readTree(work.resolve("spigot.yml").toFile()).at("/settings/sample").asText());
		provider.configure(server, context.toBuilder().forwarding(ForwardingConfiguration.builder().build()).build());
		assertEquals(false, new YAMLMapper().readTree(work.resolve("spigot.yml").toFile()).at("/settings/bungeecord").asBoolean());

		provider.configure(server, context);
		provider.configure(server, context.toBuilder()
				.forwarding(ForwardingConfiguration.builder().mode(ForwardingMode.MODERN).secret("run").build()).build());
		assertEquals(false, new YAMLMapper().readTree(work.resolve("spigot.yml").toFile()).at("/settings/bungeecord").asBoolean(),
				"A plugin of the scenario takes modern forwarding, so Spigot's own stays off");
	}

	@Test
	void packagesItsVersionDataBesideTheProvider() {
		var data = new SpigotPlatformProvider().versionData();

		assertNotNull(data, "spigot-versions.toml is packaged with the provider");
		assertTrue(data.getPath().endsWith("me/whereareiam/anvil/platform/spigot/spigot-versions.toml"), data.toString());
	}
}
