package me.whereareiam.anvil.platform.neoforge;

import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.process.model.Distribution;
import me.whereareiam.anvil.api.process.model.MinecraftServer;
import me.whereareiam.anvil.api.process.type.Platforms;
import me.whereareiam.anvil.api.scenario.model.AnvilScenario;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceFiles;
import me.whereareiam.anvil.environment.provisioning.workspace.directory.WorkspaceProcessFiles;
import me.whereareiam.anvil.platform.api.TestPlatformArtifactSource;
import me.whereareiam.anvil.platform.api.distribution.model.PlatformInstallerCommand;
import me.whereareiam.anvil.platform.api.distribution.model.RemoteDistribution;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import me.whereareiam.anvil.platform.api.model.PlatformContext;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NeoForgePlatformProviderTest {
	private static final String CHECKSUM = "a".repeat(64);
	private static final URI INSTALLER = URI.create(
			"https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.256/neoforge-21.1.256-installer.jar");

	@TempDir
	Path temporary;

	private final NeoForgePlatformProvider provider = new NeoForgePlatformProvider();
	private final TestPlatformArtifactSource artifacts = new TestPlatformArtifactSource()
			.document(URI.create(INSTALLER + ".sha256"), CHECKSUM + "\n");

	@ParameterizedTest(name = "NeoForge {1} is a release for Minecraft {0}")
	@CsvSource({"1.21.1, 21.1.256", "1.21, 21.0.167", "1.21.11, 21.11.45", "26.1.2, 26.1.2.114", "26.1, 26.1.0.5-beta"})
	void acceptsTheNeoForgeReleasesOfTheMinecraftVersion(String version, String release) {
		assertDoesNotThrow(() -> provider.validateDistribution(server(Distribution.remote(version, release))));
	}

	@Test
	void refusesSelectorsThatDoNotNameOneReleaseOfTheMinecraftVersion() {
		assertEquals("NeoForge release 21.11.45 is not a release for Minecraft 1.21.1, whose releases start with 21.1.",
				refusal(Distribution.remote("1.21.1", "21.11.45")));
		assertTrue(refusal(Distribution.latest("1.21.1")).startsWith("NeoForge requires an exact NeoForge release"));
		assertTrue(refusal(Distribution.pinned("1.21.1", CHECKSUM)).startsWith("NeoForge requires an exact NeoForge release"));
		assertEquals("NeoForge requires an exact numeric Minecraft version", refusal(Distribution.remote("latest", "21.1.256")));
	}

	@Test
	void locatesTheInstallerOfAReleaseWithTheChecksumItsRepositoryNames() throws IOException {
		MinecraftServer server = server(Distribution.remote("1.21.1", "21.1.256"));

		assertEquals(installer("", CHECKSUM), provider.locate(server, context(server, ForwardingMode.NONE)));
		assertEquals(List.of(new TestPlatformArtifactSource.Read(URI.create(INSTALLER + ".sha256"))), artifacts.requests());
	}

	@Test
	void asksTheRepositoryForNothingWhenTheDeclarationNamesTheChecksum() throws IOException {
		MinecraftServer server = server(Distribution.remote("1.21.1", "21.1.256").toBuilder().sha256(CHECKSUM).build());

		assertEquals(installer(CHECKSUM + "/", null), provider.locate(server, context(server, ForwardingMode.NONE)));
		assertEquals(List.of(), artifacts.requests(), "An offline run has no kept answer to a request of its own");
	}

	private RemoteDistribution installer(String directory, @Nullable String sha256) {
		return RemoteDistribution.builder()
				.uri(INSTALLER)
				.destination(temporary.resolve("cache/distributions/neoforge/21.1.256/" + directory + "neoforge-21.1.256-installer.jar"))
				.sha256(sha256)
				.description("NeoForge 21.1.256 for Minecraft 1.21.1")
				.build();
	}

	@Test
	void launchesTheServerThatTheInstallerOfAReleaseInstalls() throws IOException {
		MinecraftServer server = server(Distribution.remote("1.21.1", "21.1.256"));
		Path installation = temporary.resolve("cache/distributions/neoforge/21.1.256");
		Path installer = installation.resolve("neoforge-21.1.256-installer.jar");

		Path launched = provider.executable(server, installer, context(server, ForwardingMode.NONE));

		assertEquals(installation.resolve("server/server.jar"), launched);
		assertEquals(List.of(new TestPlatformArtifactSource.Install(installation.resolve("server"), PlatformInstallerCommand.builder()
				.name("NeoForge installer")
				.installer(installer)
				.argument("--install-server").argument(PlatformInstallerCommand.STAGING)
				.argument("--server-starter")
				.product("server.jar")
				.build())), artifacts.requests());
	}

	@Test
	void startsNoServerOfAnotherInstallerForADeclaredChecksum() throws IOException {
		Path other = installed("21.1.256");
		Files.writeString(other.resolve("server/run.sh"), "another installer's");
		Path installation = installed("21.1.256/" + CHECKSUM);
		artifacts.installation(installation.resolve("server"));
		MinecraftServer server = server(Distribution.remote("1.21.1", "21.1.256").toBuilder()
				.sha256(CHECKSUM.toUpperCase(Locale.ROOT)).build());
		PlatformContext context = context(server, ForwardingMode.NONE);

		Path launched = provider.executable(server, installation.resolve("neoforge-21.1.256-installer.jar"), context);
		provider.configure(server, context);

		assertEquals(installation.resolve("server/server.jar"), launched);
		assertEquals("run", Files.readString(context.workDirectory().resolve("run.sh")));
	}

	@Test
	void installsALocalInstallerByItsContentAndLinksThatServer() throws IOException {
		Path declared = Files.writeString(temporary.resolve("installer.jar"), "installer");
		Path handedOver = temporary.resolve("workbench/installer.jar");
		Path installation = installed("local/9c0d294c05fc1d88d698034609bb81c0c69196327594e4c69d2915c80fd9850c");
		artifacts.installation(installation.resolve("server"));
		MinecraftServer server = server(Distribution.local(declared));
		PlatformContext context = context(server, ForwardingMode.NONE);

		Path launched = provider.executable(server, handedOver, context);
		provider.configure(server, context);

		assertEquals(installation.resolve("server/server.jar"), launched);
		assertEquals(List.of(handedOver), artifacts.installerCommands().stream().map(PlatformInstallerCommand::installer).toList());
		assertEquals("library", Files.readString(context.workDirectory().resolve("libraries/net/neoforged/library.jar")));
	}

	@Test
	void linksTheInstalledServerIntoTheWorkspaceAndKeepsUnrelatedProperties() throws IOException {
		installed("21.1.256");
		MinecraftServer server = server(Distribution.remote("1.21.1", "21.1.256"));
		PlatformContext context = context(server, ForwardingMode.NONE);
		Path work = context.workDirectory();
		Files.writeString(work.resolve("server.properties"), "level-name=retained\nserver-port=1\n");

		provider.configure(server, context);
		provider.configure(server, context);

		assertEquals("library", Files.readString(work.resolve("libraries/net/neoforged/library.jar")));
		assertEquals("run", Files.readString(work.resolve("run.sh")));
		assertFalse(Files.exists(work.resolve("server.jar")), "The starter JAR is launched from the cache");
		assertFalse(Files.exists(work.resolve("installer.jar.log")));
		String properties = Files.readString(work.resolve("server.properties"));
		assertTrue(properties.contains("server-port=25566"), properties);
		assertTrue(properties.contains("level-name=retained"), properties);
		assertEquals("eula=true\n", Files.readString(work.resolve("eula.txt")));
	}

	@Test
	void leavesIdentityForwardingToTheScenario() throws IOException {
		installed("21.1.256");
		MinecraftServer server = server(Distribution.remote("1.21.1", "21.1.256")).toBuilder()
				.forwarding(ForwardingMode.MODERN).build();
		PlatformContext context = context(server, ForwardingMode.MODERN);
		Path settings = context.workDirectory().resolve("config/forwarding.toml");
		Files.createDirectories(settings.getParent());
		Files.writeString(settings, "the scenario's");

		provider.configure(server, context);

		assertEquals(List.of(ForwardingMode.NONE), provider.forwardingModes(), "NeoForge has no forwarding of its own");
		assertEquals("the scenario's", Files.readString(settings));
	}

	@Test
	void declaresItsAgentAsAMod() {
		MinecraftServer server = server(Distribution.remote("1.21.1", "21.1.256"));

		assertEquals(Path.of("mods", "anvil-platform-agent.jar"), provider.platformAgent().target());
		assertEquals(List.of("nogui"), provider.programArguments(server));
	}

	@Test
	void packagesItsVersionDataBesideTheProvider() {
		var data = provider.versionData();

		assertNotNull(data, "neoforge-versions.toml is packaged with the provider");
		assertTrue(data.getPath().endsWith("me/whereareiam/anvil/platform/neoforge/neoforge-versions.toml"), data.toString());
	}

	private String refusal(Distribution distribution) {
		return assertThrows(PlatformException.class, () -> provider.validateDistribution(server(distribution))).getMessage();
	}

	private MinecraftServer server(Distribution distribution) {
		return MinecraftServer.builder().name("server").platform(Platforms.NEOFORGE).distribution(distribution).build();
	}

	/**
	 * Creates the cache content a finished installation leaves behind, so that no installer runs.
	 */
	private Path installed(String release) throws IOException {
		Path installation = temporary.resolve("cache/distributions/neoforge").resolve(release);
		Path server = installation.resolve("server");
		Files.createDirectories(server.resolve("libraries/net/neoforged"));
		Files.writeString(server.resolve("libraries/net/neoforged/library.jar"), "library");
		Files.writeString(server.resolve("run.sh"), "run");
		Files.writeString(server.resolve("server.jar"), "starter");
		Files.writeString(server.resolve("installer.jar.log"), "log");
		return installation;
	}

	private PlatformContext context(MinecraftServer server, ForwardingMode forwarding) throws IOException {
		Path work = Files.createDirectories(temporary.resolve("server"));
		return PlatformContext.builder()
				.scenario(AnvilScenario.builder().name("neoforge").entrypoint(server.name()).server(server).build())
				.cacheDirectory(temporary.resolve("cache"))
				.workDirectory(work)
				.files(new WorkspaceProcessFiles(work, new WorkspaceFiles()))
				.bindAddress("127.0.0.1")
				.port(25566)
				.eulaAccepted(true)
				.artifactSource(artifacts.installation(temporary.resolve("cache/distributions/neoforge/21.1.256/server")))
				.forwarding(ForwardingConfiguration.builder().mode(forwarding).build())
				.build();
	}
}
