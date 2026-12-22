package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.library.mcprotocol.catalog.McProtocolReleaseCatalog;
import me.whereareiam.anvil.player.library.mcprotocol.model.SegmentDescriptor;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.GradleReleaseClosures;
import org.junit.jupiter.api.Tag;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the worker's segment self-check on the real client segment JARs and the locked closure of every built-in
 * release, on the class path a worker of that release runs on: the release's closure, then the host entries with the
 * one client segment the host selects for the release. It fails when a release no longer links against the segment
 * that serves it.
 *
 * <p>The worker's loader defines every class from that class path, apart from the test's own, so the client adapters
 * it finds are not the test's {@code McProtocolClient}; the worker process tests create the client of every
 * release.</p>
 */
@Tag("integration")
class WorkerSegmentsIntegrationTest {
	private static final String CLIENT = "mcprotocol-java";

	@Test
	void selectsAndLinksTheClientSegmentOfEveryRelease() throws Exception {
		Map<MinecraftVersion, Path> segments = segments(CLIENT);
		assertEquals(List.of("1.16.5", "1.17.1", "1.18.2", "1.19.4", "1.20.6", "1.21.1", "1.21.11", "26.1.2", "26.3"),
				segments.keySet().stream().map(MinecraftVersion::toString).toList());

		for (ProtocolRelease release : McProtocolReleaseCatalog.load(null).releases()) {
			MinecraftVersion since = MinecraftVersion.floor(segments.keySet(), version -> version, release.version()).orElseThrow();
			List<String> warnings = new ArrayList<>();

			try (SegmentRoots worker = SegmentRoots.worker(workerClassPath(release, segments.get(since)))) {
				WorkerSegments verified = worker.verify(release.version(), warnings::add);

				assertEquals(List.of(), warnings, "segment " + since + " against MCProtocolLib " + release.libraryVersion());
				assertEquals(Map.of(CLIENT, since.toString()), verified.selected(), "MCProtocolLib " + release.libraryVersion());
			}
		}
	}

	@Test
	void refusesAClientSegmentOnAReleaseItDoesNotServe() throws Exception {
		Path segment = segments(CLIENT).get(MinecraftVersion.parse("1.18.2"));
		ProtocolRelease modern = McProtocolReleaseCatalog.load(null).releases().stream()
				.max(Comparator.comparing(ProtocolRelease::version))
				.orElseThrow();
		List<String> warnings = new ArrayList<>();

		try (SegmentRoots worker = SegmentRoots.worker(workerClassPath(modern, segment))) {
			WorkerSegments verified = worker.verify(modern.version(), warnings::add);

			assertEquals(Map.of(CLIENT, "1.18.2"), verified.selected());
			assertEquals(1, warnings.size(), warnings.toString());
			assertTrue(warnings.getFirst().startsWith("[Anvil] Warning: segment " + CLIENT + " 1.18.2 does not link against the "
					+ "MCProtocolLib release for Minecraft " + modern.version() + ": missing "), warnings.getFirst());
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
	 * Lists the class path a worker of a release runs on with one segment: the release's locked closure, then the host
	 * entries without the other segments.
	 */
	private List<Path> workerClassPath(ProtocolRelease release, Path segment) throws IOException {
		Collection<Path> otherSegments = new ArrayList<>(descriptors().keySet());
		otherSegments.remove(segment);

		List<Path> roots = new ArrayList<>(GradleReleaseClosures.of(release));
		for (String entry : System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator))) {
			if (entry.isEmpty()) continue;

			Path root = Path.of(entry).toAbsolutePath();
			if (!otherSegments.contains(root)) roots.add(root);
		}

		return roots;
	}
}
