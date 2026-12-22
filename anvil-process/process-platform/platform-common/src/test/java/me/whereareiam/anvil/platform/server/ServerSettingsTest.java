package me.whereareiam.anvil.platform.server;

import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import me.whereareiam.anvil.platform.api.type.ForwardingMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServerSettingsTest {
	private final ServerSettings settings = new ServerSettings();

	@TempDir
	Path work;

	@Test
	void keepsTheWhitelistOfANewServerOff() throws IOException {
		assertEquals("false", written(server().build()).getProperty("white-list"));
	}

	@Test
	void keepsTheWhitelistTheServerDeclares() throws IOException {
		assertEquals("true", written(server().setting("white-list", "true").build()).getProperty("white-list"));
	}

	@Test
	void keepsTheWhitelistOfTheServersOwnFile() throws IOException {
		Files.writeString(work.resolve("server.properties"), "white-list=true\n");

		assertEquals("true", written(server().build()).getProperty("white-list"));
	}

	@Test
	void appliesRuntimeValuesOverDeclaredSettingsAndKeepsOtherEntries() throws IOException {
		Files.writeString(work.resolve("server.properties"), "level-name=retained\nserver-port=1\n");

		Properties properties = written(server().setting("server-port", "2").setting("declared-value", "present").build());

		assertEquals("25566", properties.getProperty("server-port"));
		assertEquals("127.0.0.1", properties.getProperty("server-ip"));
		assertEquals("Anvil: server", properties.getProperty("motd"));
		assertEquals("false", properties.getProperty("enable-rcon"));
		assertEquals("retained", properties.getProperty("level-name"));
		assertEquals("present", properties.getProperty("declared-value"));
		assertEquals("eula=true\n", Files.readString(work.resolve("eula.txt")));
	}

	private MinecraftServer.MinecraftServerBuilder server() {
		return MinecraftServer.builder().name("server").platform(Platforms.NEOFORGE)
				.distribution(Distribution.remote("26.3", "26.3.0.119"));
	}

	private Properties written(MinecraftServer server) throws IOException {
		settings.write(server, PlatformContext.builder()
				.scenario(AnvilScenario.builder().name("settings").entrypoint(server.name()).server(server).build())
				.cacheDirectory(work.resolve("cache"))
				.workDirectory(work)
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.bindAddress("127.0.0.1")
				.port(25566)
				.eulaAccepted(true)
				.artifactSource(new TestPlatformArtifactSource())
				.forwarding(ForwardingConfiguration.builder().mode(ForwardingMode.NONE).build())
				.build());

		Properties properties = new Properties();
		properties.load(new StringReader(Files.readString(work.resolve("server.properties"))));
		return properties;
	}
}
