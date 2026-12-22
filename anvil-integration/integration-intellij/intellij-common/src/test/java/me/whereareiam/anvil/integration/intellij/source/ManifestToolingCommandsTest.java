package me.whereareiam.anvil.integration.intellij.source;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManifestToolingCommandsTest {
	private final ManifestToolingCommands commands = new ManifestToolingCommands();

	@TempDir Path directory;

	@Test
	void buildsArgumentVectorWithoutShellExpansionOrClasspathGuessing() throws Exception {
		Path manifest = directory.resolve("tooling.json");
		new ObjectMapper()
				.writeValue(
						manifest.toFile(),
						Map.of(
								"schemaVersion", 1,
								"toolingJavaExecutable", "/jdks/java 21/bin/java",
								"classpath", List.of("/libs/project classes", "/libs/dependency.jar"),
								"properties", Map.of("anvil.workspace", "/project/$(do-not-expand)"),
								"definitions", List.of("example.AuthenticationScenario")));

		assertEquals(
				List.of(
						"/jdks/java 21/bin/java",
						"-Danvil.workspace=/project/$(do-not-expand)",
						"-cp",
						"/libs/project classes" + File.pathSeparator + "/libs/dependency.jar",
						"me.whereareiam.anvil.tooling.launcher.AnvilTooling",
						"example.AuthenticationScenario"),
				commands.runner(manifest, null));
	}

	@Test
	void forwardsTheProjectProtocolLibraryToAccountSignIn() throws Exception {
		Path manifest = directory.resolve("tooling.json");
		new ObjectMapper()
				.writeValue(
						manifest.toFile(),
						Map.of(
								"schemaVersion", 1,
								"toolingJavaExecutable", "java",
								"classpath", List.of("/libs/runtime.jar"),
								"properties", Map.of("anvil.protocolLibrary", "mcprotocol"),
								"definitions", List.of()));
		Path accounts = directory.resolve("accounts");

		List<String> command = commands.authentication(manifest, accounts, "alice");

		assertEquals(
				List.of(
						"java",
						"-cp",
						"/libs/runtime.jar",
						"me.whereareiam.anvil.tooling.launcher.AnvilAuthentication",
						"--accounts-dir",
						accounts.toAbsolutePath().toString(),
						"--account-id",
						"alice",
						"--library",
						"mcprotocol"),
				command);
	}

	@Test
	void passesStagedAccountsToTheRunner() throws Exception {
		Path manifest = directory.resolve("tooling.json");
		Files.writeString(manifest, "{\"schemaVersion\":1,\"toolingJavaExecutable\":\"java\","
				+ "\"classpath\":[\"runtime.jar\"],\"definitions\":[]}");
		Path accounts = directory.resolve("staged");

		List<String> command = commands.runner(manifest, accounts);

		assertTrue(command.contains("-Danvil.accountsDir=" + accounts.toAbsolutePath()));
	}

	@Test
	void rejectsUnknownSchemaBeforeStartingProjectCode() throws Exception {
		Path manifest = directory.resolve("tooling.json");
		Files.writeString(manifest, "{\"schemaVersion\":3}");
		assertThrows(IOException.class, () -> commands.runner(manifest, null));
	}

	@Test
	void rejectsMissingRuntimeClasspath() throws Exception {
		Path manifest = directory.resolve("tooling.json");
		Files.writeString(
				manifest,
				"{\"schemaVersion\":1,\"toolingJavaExecutable\":\"java\",\"classpath\":[],\"definitions\":[]}");
		assertThrows(IOException.class, () -> commands.runner(manifest, null));
	}
}
