package me.whereareiam.anvil.workbench.server.config;

import me.whereareiam.anvil.workbench.api.exception.WorkbenchException;
import me.whereareiam.anvil.workbench.api.model.DownloadPolicy;
import me.whereareiam.anvil.workbench.server.type.DownloadLimit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ServerSettingsTest {
	private static final DownloadPolicy MISSING = DownloadPolicy.builder().java(false).build();
	private static final DownloadPolicy REFRESHING = DownloadPolicy.builder().refresh(true).build();
	private static final DownloadPolicy OFFLINE = DownloadPolicy.builder().offline(true).build();

	@TempDir
	Path directory;

	@Test
	void letsEnginesDecideWhatIsDownloadedUnlessTheOperatorLimitsIt() throws IOException {
		assertEquals(DownloadLimit.REFRESH, ServerSettings.read(directory).downloads());
		assertEquals(DownloadLimit.REFRESH, read("execution = [\"local\"]").downloads());

		for (DownloadPolicy policy : new DownloadPolicy[]{MISSING, REFRESHING, OFFLINE})
			assertEquals(policy, ServerSettings.read(directory).restrict(policy));
	}

	@ParameterizedTest
	@EnumSource(DownloadLimit.class)
	void readsTheOperatorsLimitByItsWord(DownloadLimit limit) throws IOException {
		assertEquals(limit, read("downloads = \"" + limit.word() + "\"").downloads());
	}

	@Test
	void namesTheKnownWordsWhenTheOperatorWritesAnother() {
		var failure = assertThrows(IllegalArgumentException.class, () -> read("downloads = \"never\""));

		assertEquals("The policy sets downloads = \"never\", which is none of refresh, missing, none", failure.getMessage());
	}

	@Test
	void downloadsWhatIsMissingButRefusesToRefreshWhereTheOperatorAllowsNoMore() throws IOException {
		ServerSettings settings = read("downloads = \"missing\"");

		assertEquals(MISSING, settings.restrict(MISSING));
		assertEquals(OFFLINE, settings.restrict(OFFLINE));
		assertEquals("Workbench 'workstation' refreshes no downloads: its operator set downloads = \"missing\". Run without anvil.refresh.",
				assertThrows(WorkbenchException.class, () -> settings.restrict(REFRESHING)).getMessage());
	}

	@Test
	void keepsEveryEngineOfflineWhereTheOperatorAllowsNoDownloads() throws IOException {
		ServerSettings settings = read("downloads = \"none\"");

		assertEquals(MISSING.toBuilder().offline(true).build(), settings.restrict(MISSING));
		assertEquals(OFFLINE, settings.restrict(OFFLINE));
		assertEquals("Workbench 'workstation' refreshes no downloads: its operator set downloads = \"none\". Run without anvil.refresh.",
				assertThrows(WorkbenchException.class, () -> settings.restrict(REFRESHING)).getMessage());
	}

	@Test
	void readsTheImageOfEachJavaVersion() throws IOException {
		assertEquals(Map.of(), ServerSettings.read(directory).images());

		ServerSettings settings = read("""
				execution = ["docker"]

				[images]
				"temurin:21" = "example/jdk:21"
				"temurin:25" = "example/jdk:25"
				""");
		assertEquals(Map.of("temurin:21", "example/jdk:21", "temurin:25", "example/jdk:25"), settings.images());
	}

	private ServerSettings read(String policy) throws IOException {
		Files.writeString(directory.resolve("workbench.toml"), "name = \"workstation\"\n\n[policy]\n" + policy + "\n");

		return ServerSettings.read(directory);
	}
}
