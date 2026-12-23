package me.whereareiam.anvil.platform.bungeecord;

import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftProxy;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BungeeCordPlatformProviderTest {
	@TempDir
	Path temporary;

	@Test
	void resolvesLocalArtifactAndGeneratesLegacyNetwork() throws Exception {
		Path jar = Files.writeString(temporary.resolve("bungee.jar"), "jar");
		Path work = Files.createDirectory(temporary.resolve("proxy"));
		Files.writeString(work.resolve("config.yml"), "custom: retained\nservers:\n  stale: {address: 'localhost:1'}\n");
		MinecraftServer server = MinecraftServer.builder()
				.name("lobby")
				.platform(Platforms.PAPER)
				.distribution(Distribution.remote("1.21.11", "132"))
				.build();
		MinecraftProxy proxy = MinecraftProxy.builder()
				.name("proxy's \"quoted\" name")
				.platform(Platforms.BUNGEECORD)
				.distribution(Distribution.local(jar))
				.server(server.name())
				.defaultServer(server.name())
				.build();
		AnvilScenario scenario = AnvilScenario.builder()
				.name("bungee")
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
				.port(25565)
				.processAddresses(Map.of(
						"proxy", new InetSocketAddress("127.0.0.1", 25565),
						"lobby", new InetSocketAddress("127.0.0.1", 25566)
				))
				.eulaAccepted(true)
				.artifactSource(new TestPlatformArtifactSource())
				.forwarding(ForwardingConfiguration.builder().mode(ForwardingMode.LEGACY).build())
				.build();

		BungeeCordPlatformProvider provider = new BungeeCordPlatformProvider();
		assertTrue(provider.jvmArguments(proxy, false).isEmpty(), "Ordinary engine runs retain native console defaults");
		assertEquals(List.of("-Dorg.jline.terminal.dumb.color=true"),
				provider.jvmArguments(proxy, true));
		assertEquals(jar.toAbsolutePath(), provider.resolve(proxy, context).jar());
		provider.configure(proxy, context);

		var config = new YAMLMapper().readTree(work.resolve("config.yml").toFile());
		assertTrue(config.path("ip_forward").asBoolean());
		assertEquals("127.0.0.1:25566", config.at("/servers/lobby/address").asText());
		assertTrue(config.at("/servers/stale").isMissingNode());
		assertEquals("Anvil: " + proxy.name(), config.at("/listeners/0/motd").asText());
		assertEquals("retained", config.path("custom").asText());
		provider.configure(proxy, context);
	}

	@Test
	void refusesAPinThatIsNoReleasedBuildWhenTheDeclarationIsValidated() {
		assertEquals("BungeeCord build must be a positive build number: latest", refusal("latest"));
		assertTrue(refusal("2085").startsWith("BungeeCord build 2085 predates the GitHub releases"), refusal("2085"));
	}

	@Test
	void leavesBuildsUnversionedAndPackagesItsVersionData() {
		BungeeCordPlatformProvider provider = new BungeeCordPlatformProvider();
		MinecraftProxy proxy = MinecraftProxy.builder().name("proxy").platform(Platforms.BUNGEECORD)
				.distribution(Distribution.remote("BungeeCord", "2119")).server("server").defaultServer("server").build();

		assertNull(provider.platformVersion(proxy), "BungeeCord builds carry no release version");
		assertNotNull(provider.versionData(), "bungeecord-versions.toml is packaged with the provider");
	}

	private String refusal(String pin) {
		MinecraftProxy proxy = MinecraftProxy.builder().name("proxy").platform(Platforms.BUNGEECORD)
				.distribution(Distribution.remote("BungeeCord", pin)).server("server").defaultServer("server").build();

		return assertThrows(PlatformException.class, () -> new BungeeCordPlatformProvider().validateDistribution(proxy)).getMessage();
	}
}
