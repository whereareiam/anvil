package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import me.whereareiam.anvil.api.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.model.ProtocolRelease;
import me.whereareiam.anvil.player.library.mcprotocol.catalog.McProtocolReleaseCatalog;
import me.whereareiam.anvil.player.library.mcprotocol.model.SegmentDescriptor;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.GradleReleaseClosures;
import me.whereareiam.toolkit.linkage.ClassPath;
import me.whereareiam.toolkit.linkage.JdkClasses;
import me.whereareiam.toolkit.linkage.Linkage;
import me.whereareiam.toolkit.linkage.model.LinkageProblem;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the real client segment JARs as a worker's self-check does: each segment's classes against the class files
 * of the locked closure of every release it serves, followed by the host's class path with that segment as the only
 * one. It fails when a release no longer links.
 */
class ClientSegmentLinkageTest {
	private static final String CLIENT = "mcprotocol-java";

	@Test
	void everyClientSegmentLinksAgainstEachReleaseItServes() throws Exception {
		Map<MinecraftVersion, Path> segments = segments(CLIENT);
		assertEquals(List.of("1.16.5", "1.17.1", "1.18.2", "1.19.4", "1.20.6", "1.21.1", "1.21.11", "26.1.2", "26.3"),
				segments.keySet().stream().map(MinecraftVersion::toString).toList());

		for (ProtocolRelease release : McProtocolReleaseCatalog.load(null).releases()) {
			MinecraftVersion since = MinecraftVersion.floor(segments.keySet(), version -> version, release.version()).orElseThrow();
			Path segment = segments.get(since);

			try (ClassPath worker = worker(release, segment)) {
				assertEquals(List.of(), Linkage.of(List.of(segment)).problems(worker).stream().map(LinkageProblem::toString).toList(),
						"segment " + since + " against MCProtocolLib " + release.libraryVersion());
			}
		}
	}

	@Test
	void refusesAClientSegmentOnAReleaseItDoesNotServe() throws Exception {
		Path segment = segments(CLIENT).get(MinecraftVersion.parse("1.18.2"));
		ProtocolRelease modern = McProtocolReleaseCatalog.load(null).releases().stream()
				.max(Comparator.comparing(ProtocolRelease::version))
				.orElseThrow();

		try (ClassPath worker = worker(modern, segment)) {
			List<LinkageProblem> problems = Linkage.of(List.of(segment)).problems(worker);
			assertFalse(problems.isEmpty());
			assertTrue(problems.stream().anyMatch(problem -> problem.message().startsWith("missing ")), problems.toString());
		}
	}

	/**
	 * Finds the segment JARs of an owner on the test class path, keyed by start version.
	 */
	private Map<MinecraftVersion, Path> segments(String owner) throws IOException {
		Map<MinecraftVersion, Path> segments = new TreeMap<>();
		for (Map.Entry<Path, SegmentDescriptor> segment : descriptors().entrySet())
			if (segment.getValue().owner().equals(owner)) segments.put(segment.getValue().since(), segment.getKey());
		return segments;
	}

	/**
	 * Reads the descriptor of every segment on the test class path, keyed by its root.
	 */
	private Map<Path, SegmentDescriptor> descriptors() throws IOException {
		Map<Path, SegmentDescriptor> descriptors = new TreeMap<>();
		for (URL found : Collections.list(getClass().getClassLoader().getResources(SegmentDescriptor.PROPERTIES))) {
			String location = found.toString();
			String root = location.substring(0, location.length() - SegmentDescriptor.PROPERTIES.length());
			String file = root.startsWith("jar:") ? root.substring("jar:".length(), root.length() - "!/".length()) : root;
			try (InputStream input = found.openStream()) {
				descriptors.put(Path.of(URI.create(file)), SegmentDescriptor.read(input, location));
			}
		}

		return descriptors;
	}

	/**
	 * Opens the class path a worker of a release runs on with one segment: the release's locked closure, then the host
	 * entries without the other segments, on top of the JDK.
	 */
	private ClassPath worker(ProtocolRelease release, Path segment) throws IOException {
		Collection<Path> otherSegments = new ArrayList<>(descriptors().keySet());
		otherSegments.remove(segment);

		List<Path> roots = new ArrayList<>(GradleReleaseClosures.of(release));
		for (String entry : System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator))) {
			if (entry.isEmpty()) continue;

			Path root = Path.of(entry).toAbsolutePath();
			if (!otherSegments.contains(root)) roots.add(root);
		}

		return ClassPath.open(roots, JdkClasses.running());
	}
}
