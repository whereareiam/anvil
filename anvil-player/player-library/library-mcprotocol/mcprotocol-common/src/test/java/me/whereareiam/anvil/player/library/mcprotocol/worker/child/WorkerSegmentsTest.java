package me.whereareiam.anvil.player.library.mcprotocol.worker.child;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.player.api.exception.ProtocolUnavailableException;
import me.whereareiam.anvil.player.library.mcprotocol.client.McProtocolClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.ProbePackets;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.RecordingClient;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.TestSegment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerSegmentsTest {
	private static final String PROBE_SERVICE = ProbePackets.class.getName();
	private static final String CLIENT = "client.segment.SegmentClient";
	private static final String PROBE = "probe.segment.ProbeAdapter";
	private static final String GONE = "gone.Gone";

	@TempDir
	Path temporary;

	private final List<String> warnings = new ArrayList<>();

	@Test
	void verifiesSelectedSegmentsAndHandsOutTheirAdapters() throws Exception {
		TestSegment client = client("client");
		TestSegment probe = TestSegment.create(temporary.resolve("probe"), "mcprotocol", "probe-mcprotocol", "1.18.2")
				.probe(PROBE);
		TestSegment other = TestSegment.create(temporary.resolve("other"), "otherlib", "probe-otherlib", "1.16.5")
				.compile("other.segment.Uses", usesGone("other.segment"), gone());

		try (SegmentRoots worker = SegmentRoots.open(roots(client, probe, other))) {
			WorkerSegments segments = worker.verify(MinecraftVersion.parse("1.18.2"), warnings::add);

			assertEquals(Map.of("mcprotocol-java", "1.16.5", "probe-mcprotocol", "1.18.2"), segments.selected());
			McProtocolClient<?> created = segments.client();
			assertInstanceOf(RecordingClient.class, created);
			assertEquals(CLIENT, created.getClass().getName());
			ProbePackets adapter = segments.adapter(ProbePackets.class);
			assertEquals("probe", adapter.name());
			assertEquals(PROBE, adapter.getClass().getName());
			assertSame(worker.loader(), adapter.getClass().getClassLoader(), "The adapter's class comes from its segment");
			assertSame(adapter, segments.adapter(ProbePackets.class), "Adapters are shared by every player");
			assertEquals(List.of(), warnings);
		}
	}

	@Test
	void makesTheAdaptersOfASegmentThatDoesNotLinkUnavailableWithTheFailingMember() throws Exception {
		TestSegment client = client("client");
		TestSegment probe = TestSegment.create(temporary.resolve("probe"), "mcprotocol", "probe-mcprotocol", "1.16.5")
				.probe(PROBE)
				.compile("probe.segment.Uses", usesGone("probe.segment"), gone());

		try (SegmentRoots worker = SegmentRoots.open(roots(client, probe))) {
			WorkerSegments segments = worker.verify(MinecraftVersion.parse("1.17.1"), warnings::add);

			String reason = "segment probe-mcprotocol 1.16.5 does not link against the MCProtocolLib release for Minecraft 1.17.1: "
					+ "missing class " + GONE + ", referenced by probe.segment.Uses";
			assertEquals(List.of("[Anvil] Warning: " + reason + "; its adapters are unavailable"), warnings);
			ProtocolUnavailableException unavailable = assertThrows(ProtocolUnavailableException.class,
					() -> segments.adapter(ProbePackets.class));
			assertEquals(reason, unavailable.getMessage());
			assertInstanceOf(RecordingClient.class, segments.client());
		}
	}

	@Test
	void namesWhyAPortHasNoAdapter() throws Exception {
		TestSegment client = client("client");
		TestSegment first = TestSegment.create(temporary.resolve("first"), "mcprotocol", "probe-mcprotocol", "1.16.5")
				.probe("probe.first.ProbeAdapter");
		TestSegment second = TestSegment.create(temporary.resolve("second"), "mcprotocol", "other-mcprotocol", "1.16.5")
				.probe("probe.second.ProbeAdapter");
		TestSegment plain = TestSegment.plain(temporary.resolve("plain")).probe("probe.plain.ProbeAdapter");

		assertUnavailable("no mcprotocol segment selected for Minecraft 1.18.2 provides an adapter for " + PROBE_SERVICE, client);
		assertUnavailable("more than one adapter for " + PROBE_SERVICE + " is on the worker class path: "
				+ "[probe.first.ProbeAdapter in segment probe-mcprotocol 1.16.5, "
				+ "probe.second.ProbeAdapter in segment other-mcprotocol 1.16.5]", client, first, second);
		assertUnavailable("the adapter probe.plain.ProbeAdapter for " + PROBE_SERVICE + " is declared outside a segment, by "
				+ plain.root().toUri().toURL(), client, plain);
	}

	@Test
	void reportsAnAdapterThatCannotBeLoadedOrCreated() throws Exception {
		TestSegment client = client("client");
		TestSegment unrelated = TestSegment.create(temporary.resolve("unrelated"), "mcprotocol", "probe-mcprotocol", "1.16.5")
				.provide(ProbePackets.class, "probe.unrelated.Unrelated", "package probe.unrelated; public final class Unrelated { }");
		TestSegment refusing = TestSegment.create(temporary.resolve("refusing"), "mcprotocol", "probe-mcprotocol", "1.16.5")
				.provide(ProbePackets.class, "probe.refusing.ProbeAdapter", """
						package probe.refusing;
						public final class ProbeAdapter implements %s {
							public ProbeAdapter() { throw new IllegalStateException("refused"); }
							public String name() { return "refusing"; }
						}
						""".formatted(PROBE_SERVICE));

		assertUnavailable("could not load the adapters for " + PROBE_SERVICE + ": ServiceConfigurationError: " + PROBE_SERVICE
				+ ": probe.unrelated.Unrelated not a subtype", client, unrelated);
		assertUnavailable("could not create the adapter probe.refusing.ProbeAdapter of segment probe-mcprotocol 1.16.5: "
				+ "IllegalStateException: refused", client, refusing);
	}

	@Test
	void failsTheWorkerWhenTheClientSegmentDoesNotLinkOrIsMissing() throws Exception {
		TestSegment client = client("client").compile("client.segment.Uses", usesGone("client.segment"), gone());

		try (SegmentRoots worker = SegmentRoots.open(roots(client))) {
			WorkerSegments segments = worker.verify(MinecraftVersion.parse("1.16.5"), warnings::add);
			IllegalStateException failure = assertThrows(IllegalStateException.class, segments::client);
			assertTrue(
					failure.getMessage().startsWith("Cannot load the MCProtocolLib client: segment mcprotocol-java 1.16.5"),
					failure.getMessage()
			);
			assertTrue(
					failure.getMessage().endsWith("missing class " + GONE + ", referenced by client.segment.Uses"),
					failure.getMessage()
			);
		}
		try (SegmentRoots worker = SegmentRoots.open()) {
			IllegalStateException failure = assertThrows(IllegalStateException.class,
					() -> worker.verify(MinecraftVersion.parse("1.16.5"), warnings::add).client());
			assertTrue(failure.getMessage().contains("provides an adapter for " + McProtocolClient.class.getName()), failure.getMessage());
		}
	}

	@Test
	void requiresOneSegmentPerOwner() throws Exception {
		TestSegment probe = TestSegment.create(temporary.resolve("probe"), "mcprotocol", "probe-mcprotocol", "1.16.5");
		TestSegment duplicate = TestSegment.create(temporary.resolve("duplicate"), "mcprotocol", "probe-mcprotocol", "1.18.2");

		try (SegmentRoots worker = SegmentRoots.open(roots(probe, duplicate))) {
			IllegalStateException failure = assertThrows(IllegalStateException.class,
					() -> worker.verify(MinecraftVersion.parse("1.18.2"), warnings::add));
			assertTrue(failure.getMessage().contains("more than one segment of probe-mcprotocol"), failure.getMessage());
		}
	}

	private void assertUnavailable(String message, TestSegment... segments) throws Exception {
		try (SegmentRoots worker = SegmentRoots.open(roots(segments))) {
			WorkerSegments verified = worker.verify(MinecraftVersion.parse("1.18.2"), warnings::add);
			ProtocolUnavailableException failure = assertThrows(ProtocolUnavailableException.class,
					() -> verified.adapter(ProbePackets.class));
			assertEquals(message, failure.getMessage());
		}
	}

	/**
	 * Creates the client segment, which provides a recording client compiled into it.
	 */
	private TestSegment client(String name) {
		return TestSegment.create(temporary.resolve(name), "mcprotocol", "mcprotocol-java", "1.16.5")
				.provide(McProtocolClient.class, CLIENT,
						"package client.segment; public final class SegmentClient extends " + RecordingClient.class.getName() + " { }");
	}

	/**
	 * Compiles a library that the worker's class path lacks, which classes of a segment that does not link use.
	 */
	private Path gone() {
		Path library = temporary.resolve("gone");
		if (Files.isDirectory(library)) return library;

		return TestSegment.plain(library).compile(GONE, "package gone; public final class Gone { public static void call() { } }").root();
	}

	/**
	 * Returns the source of a class of a package that calls the library the worker's class path lacks.
	 */
	private static String usesGone(String packageName) {
		return "package " + packageName + "; public final class Uses { void use() { " + GONE + ".call(); } }";
	}

	private static Path[] roots(TestSegment... segments) {
		return Arrays.stream(segments).map(TestSegment::root).toArray(Path[]::new);
	}
}
