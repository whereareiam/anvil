package me.whereareiam.anvil.platform.planning.version;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.api.version.type.SupportLevel;
import me.whereareiam.anvil.platform.api.exception.PlatformException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformVersionsTest {
	private static final PlatformVersionsReader READER = new PlatformVersionsReader();
	private static final PlatformVersions SAMPLE = READER.read("sample",
			PlatformVersionsTest.class.getResource("sample-versions.toml"));

	@TempDir
	Path directory;

	@ParameterizedTest
	@CsvSource({
			"1.16.5, 1.16.5",
			"1.17.1, 1.16.5",
			"1.18, 1.18",
			"1.19.4, 1.18",
			"1.20.4, 1.18",
			"1.20.5, 1.20.5",
			"26.1.2, 1.20.5"
	})
	void selectsTheRowWithTheGreatestStartNotNewerThanTheVersion(String version, String since) {
		JavaCompatibility row = SAMPLE.javaCompatibility(MinecraftVersion.parse(version)).orElseThrow();

		assertEquals(MinecraftVersion.parse(since), row.since());
	}

	@Test
	void readsRowsInVersionOrderWithOptionalMaximumBypassAndAgent() {
		JavaCompatibility legacy = SAMPLE.javaCompatibilities().getFirst();

		assertEquals(3, SAMPLE.javaCompatibilities().size());
		assertEquals(MinecraftVersion.parse("1.16.5"), SAMPLE.firstVersion());
		assertEquals(11, SAMPLE.agentMinimumJava());
		assertEquals(11, legacy.minimum());
		assertEquals(16, legacy.maximum());
		assertEquals(11, legacy.preferred());
		assertEquals("Sample.IgnoreJavaVersion", legacy.maximumBypassProperty());
		assertTrue(legacy.exceedsMaximum(17));
		assertFalse(legacy.exceedsMaximum(16));
		JavaCompatibility modern = SAMPLE.javaCompatibilities().getLast();
		assertNull(modern.maximum());
		assertNull(modern.maximumBypassProperty());
		assertFalse(modern.exceedsMaximum(29));
	}

	@Test
	void usesTheNewestRowForAProcessWithoutVersionAndNoRowBeforeTheFirst() {
		assertEquals(MinecraftVersion.parse("1.20.5"), SAMPLE.javaCompatibility(null).orElseThrow().since());
		assertEquals(Optional.empty(), SAMPLE.javaCompatibility(MinecraftVersion.parse("1.16.4")));
	}

	@Test
	void appliesAFirstRowWithoutStartToEveryVersion() throws IOException {
		PlatformVersions unversioned = read("""
				[[java]]
				minimum = 17
				preferred = 21
				""");

		assertNull(unversioned.firstVersion());
		assertNull(unversioned.agentMinimumJava());
		assertEquals(21, unversioned.javaCompatibility(null).orElseThrow().preferred());
		assertEquals(17, unversioned.javaCompatibility(MinecraftVersion.parse("1.8.8")).orElseThrow().minimum());
		assertEquals(SupportLevel.UNTESTED, unversioned.support(MinecraftVersion.parse("1.8.8")));
		assertEquals(Set.of(), unversioned.verifiedJava(null));
	}

	@ParameterizedTest
	@CsvSource({
			"1.16.5, VERIFIED",
			"1.20.6, VERIFIED",
			"1.17.1, COMPATIBLE",
			"1.20.4, COMPATIBLE",
			"1.19.2, UNTESTED",
			"26.2, UNTESTED",
			"1.16.4, UNSUPPORTED",
			"1.12.2, UNSUPPORTED"
	})
	void assessesThePlatformVersionItself(String version, SupportLevel expected) {
		assertEquals(expected, SAMPLE.support(MinecraftVersion.parse(version)));
	}

	@Test
	void reportsVerifiedJavaAndTheNewestKnownVersion() {
		assertEquals(Set.of(11, 17), SAMPLE.verifiedJava(MinecraftVersion.parse("1.16.5")));
		assertEquals(Set.of(), SAMPLE.verifiedJava(MinecraftVersion.parse("1.17.1")));
		assertEquals(Set.of(), SAMPLE.verifiedJava(null));
		assertEquals(MinecraftVersion.parse("1.20.6"), SAMPLE.newestKnownVersion().orElseThrow());
	}

	@ParameterizedTest
	@CsvSource({
			"8, false", "11, true", "16, false", "17, true", "21, true", "22, false",
			"25, true", "26, false", "29, true", "33, true", "7, false"
	})
	void recognisesTheLongTermSupportReleasesAnvilRuns(int featureVersion, boolean expected) {
		assertEquals(expected, JavaCompatibility.isLongTermSupport(featureVersion));
	}

	@ParameterizedTest
	@CsvSource({"8, 11", "11, 11", "12, 17", "17, 17", "18, 21", "21, 21", "22, 25", "25, 25", "26, 29"})
	void raisesAJavaVersionToTheNextLongTermSupportRelease(int featureVersion, int expected) {
		assertEquals(expected, JavaCompatibility.nextLongTermSupport(featureVersion));
	}

	@Test
	void rejectsInconsistentRows() {
		assertInvalid(row("1.16.5", 11, 16, 16, null), "not an LTS release");
		assertInvalid(row("1.16.5", 8, null, 8, null), "not an LTS release");
		assertInvalid(row("1.16.5", 17, null, 11, null), "below its minimum");
		assertInvalid(row("1.16.5", 11, 16, 17, null), "above its maximum");
		assertInvalid(row("1.16.5", 17, null, 17, "Sample.IgnoreJavaVersion"), "without a maximum");
		List<JavaCompatibility> duplicateRows = List.of(row("1.18", 17, null, 17, null), row("1.18.0", 17, null, 21, null));
		IllegalArgumentException duplicate = assertThrows(IllegalArgumentException.class,
				() -> new PlatformVersions(duplicateRows, null, Map.of(), Set.of()));
		assertTrue(duplicate.getMessage().contains("Duplicate"), duplicate.getMessage());
		List<JavaCompatibility> startlessRows = List.of(row(null, 17, null, 17, null), row(null, 21, null, 21, null));
		IllegalArgumentException startless = assertThrows(IllegalArgumentException.class,
				() -> new PlatformVersions(startlessRows, null, Map.of(), Set.of()));
		assertTrue(startless.getMessage().contains("Only the first Java row may omit 'since'"), startless.getMessage());
		assertThrows(IllegalArgumentException.class, () -> new PlatformVersions(List.of(), null, Map.of(), Set.of()));
	}

	@Test
	void rejectsVerifiedAndKnownVersionsOutsideTheRowsOrBelowTheAgent() {
		List<JavaCompatibility> rows = List.of(row("1.18", 17, 18, 17, null));
		MinecraftVersion release = MinecraftVersion.parse("1.18.2");

		assertThrows(IllegalArgumentException.class,
				() -> new PlatformVersions(rows, null, Map.of(), Set.of(MinecraftVersion.parse("1.17.1"))));
		assertThrows(IllegalArgumentException.class, () -> new PlatformVersions(rows, null, Map.of(release, Set.of(21)), Set.of()));
		assertThrows(IllegalArgumentException.class, () -> new PlatformVersions(rows, null, Map.of(release, Set.of(11)), Set.of()));
		assertThrows(IllegalArgumentException.class, () -> new PlatformVersions(rows, null, Map.of(release, Set.of(16)), Set.of()));
		List<JavaCompatibility> unboundedRows = List.of(row("1.18", 17, null, 17, null));
		IllegalArgumentException agent = assertThrows(IllegalArgumentException.class,
				() -> new PlatformVersions(unboundedRows, 21, Map.of(release, Set.of(17)), Set.of()));
		assertTrue(agent.getMessage().contains("below the agent's minimum Java 21"), agent.getMessage());
		assertThrows(IllegalArgumentException.class, () -> new PlatformVersions(rows, 0, Map.of(), Set.of()));
	}

	@Test
	void reportsMissingMalformedAndMisspeltDataAsPlatformFailures() throws IOException {
		PlatformException missing = assertThrows(PlatformException.class, () -> READER.read("sample", null));
		assertEquals("Platform 'sample' supplies no version data", missing.getMessage());
		PlatformException invalid = assertThrows(PlatformException.class,
				() -> READER.read("sample", PlatformVersionsTest.class.getResource("invalid-versions.toml")));
		assertTrue(invalid.getMessage().startsWith("Platform 'sample' has invalid version data "), invalid.getMessage());
		assertTrue(invalid.getMessage().contains("java.minimum"), invalid.getMessage());
		PlatformException misspelt = assertThrows(PlatformException.class, () -> read("""
				[agent]
				minimumjava = 11

				[[java]]
				minimum = 17
				preferred = 17
				"""));
		assertTrue(misspelt.getMessage().contains("unknown key 'minimumjava' in [agent]"), misspelt.getMessage());
		PlatformException row = assertThrows(PlatformException.class, () -> read("""
				[[java]]
				since = "1.18"
				minimum = 17
				prefered = 17
				"""));
		assertTrue(row.getMessage().contains("unknown key 'prefered' in a [[java]] row"), row.getMessage());
	}

	private PlatformVersions read(String document) throws IOException {
		Path file = Files.writeString(directory.resolve("versions.toml"), document);
		URL resource = file.toUri().toURL();

		return READER.read("sample", resource);
	}

	private static void assertInvalid(JavaCompatibility row, String message) {
		IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
				() -> new PlatformVersions(List.of(row), null, Map.of(), Set.of()));
		assertTrue(failure.getMessage().contains(message), failure.getMessage());
	}

	private static JavaCompatibility row(String since, int minimum, Integer maximum, int preferred, String bypass) {
		return new JavaCompatibility(since == null ? null : MinecraftVersion.parse(since), minimum, maximum, preferred, bypass);
	}
}
