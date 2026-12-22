package me.whereareiam.anvil.player.library.mcprotocol.worker.host;

import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.capability.messages.model.MessageText;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.channel.ProtocolChannel;
import me.whereareiam.anvil.player.api.library.model.ProtocolRelease;
import me.whereareiam.anvil.player.api.model.GameConnection;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.player.library.mcprotocol.catalog.McProtocolReleaseCatalog;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.EventWorkerExtension;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.ProbePackets;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.ProbeWorkerExtension;
import me.whereareiam.anvil.player.library.mcprotocol.worker.fixture.TestSegment;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Starts a real worker JVM for every built-in MCProtocolLib release on the locked closure of its release data.
 */
@Tag("integration")
class ProtocolWorkerProcessIntegrationTest {
	private static final String SESSION = "me.whereareiam.anvil.session";
	private static final String MOVEMENT = "me.whereareiam.anvil.movement";
	private static final String MESSAGES = "me.whereareiam.anvil.messages";
	private static final String INVENTORY = "me.whereareiam.anvil.inventory";
	private static final String INTERACTION = "me.whereareiam.anvil.interaction";

	/**
	 * The built-in capabilities every release's worker installs. None of them has segments of its own: they speak
	 * the Java Edition protocol that every release's client segment translates, so none may be reported
	 * unavailable.
	 */
	private static final Set<String> BUILT_IN = Set.of(SESSION, MOVEMENT, MESSAGES, INVENTORY, INTERACTION);
	/**
	 * The probe adapter a probe segment carries, compiled into the segment and absent from the test class path.
	 */
	private static final String PROBE_ADAPTER = "probe.segment.ProbeAdapter";

	private final Path temporary;
	@AutoClose
	private final LocalWorkers workers;

	ProtocolWorkerProcessIntegrationTest(@TempDir Path temporary) {
		this.temporary = temporary;
		workers = new LocalWorkers(temporary);
	}

	/**
	 * Every built-in release key with its protocol number and the client segment that serves it.
	 */
	private static final List<ReleaseExpectation> RELEASES = List.of(
			new ReleaseExpectation("1.16.5", 754, "1.16.5"),
			new ReleaseExpectation("1.17.1", 756, "1.17.1"),
			new ReleaseExpectation("1.18.2", 758, "1.18.2"),
			new ReleaseExpectation("1.19.4", 762, "1.19.4"),
			new ReleaseExpectation("1.20.6", 766, "1.20.6"),
			new ReleaseExpectation("1.21.1", 767, "1.21.1"),
			new ReleaseExpectation("1.21.11", 774, "1.21.11"),
			new ReleaseExpectation("26.1.2", 775, "26.1.2"),
			new ReleaseExpectation("26.2", 776, "26.1.2"),
			new ReleaseExpectation("26.3", 777, "26.3")
	);

	@Test
	void expectsEveryReleaseOfTheBuiltInReleaseData() {
		Set<MinecraftVersion> expected = RELEASES.stream()
				.map(release -> MinecraftVersion.parse(release.version()))
				.collect(Collectors.toSet());
		Set<MinecraftVersion> released = McProtocolReleaseCatalog.load(null).releases().stream()
				.map(ProtocolRelease::version)
				.collect(Collectors.toSet());

		assertEquals(released, expected, "add an expectation for each release key of mcprotocol-releases.toml");
	}

	@ParameterizedTest(name = "Minecraft {0}")
	@MethodSource("releases")
	void startsEachReleaseWithItsClientSegmentAndReportsTheExpectedCapabilities(
			String version,
			int protocol,
			String clientSegment,
			TestReporter reporter
	) {
		ProtocolRelease release = release(version);
		assertEquals(protocol, release.protocolNumber());

		try (ProtocolWorkerProcess worker = workers.start(release)) {
			assertTrue(worker.diagnosticTail().contains("mcprotocol-java=" + clientSegment), worker.diagnosticTail());

			ProtocolPlayer player = worker.create(request(release, "Alice"), null);
			try {
				ProtocolChannel channel = player.channel().orElseThrow();
				Set<String> installed = channel.installedCapabilities();
				Map<String, String> unavailable = channel.unavailableCapabilities();
				reporter.publishEntry("capabilities", "installed=" + installed + ", unavailable=" + unavailable);

				assertEquals(BUILT_IN, builtIn(installed), "installed built-in capabilities");
				assertEquals(Set.of(), builtIn(unavailable.keySet()), "unavailable built-in capabilities: " + unavailable);
				unavailable.forEach((capability, reason) -> assertFalse(reason.isBlank(), capability));

				assertTrue(installed.contains(EventWorkerExtension.ID), installed.toString());
				assertEquals("no mcprotocol segment selected for Minecraft " + release.version() + " provides an adapter for "
						+ ProbePackets.class.getName(), unavailable.get(ProbeWorkerExtension.ID));

				MessageText echoed = channel.request(EventWorkerExtension.ECHO, new MessageText("release " + version));
				assertEquals(new MessageText("release " + version), echoed);
				assertNull(channel.request(EventWorkerExtension.EMIT, new MessageText("no response")));
				IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
						() -> channel.request(EventWorkerExtension.ECHO, null));
				assertEquals("Operation '" + EventWorkerExtension.ECHO.id() + "' requires a " + MessageText.class.getName()
						+ " request", rejected.getMessage());
			} finally {
				player.destroy();
			}
		}
	}

	@Test
	void installsTheCapabilityOfAProbeSegmentThroughItsAdapter() throws Exception {
		ProtocolRelease release = release("1.21.11");
		try (ProtocolWorkerProcess worker = workerWithProbe(release, false)) {
			ProtocolPlayer player = worker.create(request(release, "Alice"), null);
			try {
				ProtocolChannel channel = player.channel().orElseThrow();
				assertTrue(channel.installedCapabilities().contains(ProbeWorkerExtension.ID), channel.unavailableCapabilities().toString());
				assertEquals("probe", channel.request(ProbeWorkerExtension.NAME, null));
			} finally {
				player.destroy();
			}
		}
	}

	@Test
	void makesTheCapabilityOfASegmentThatDoesNotLinkUnavailableWithTheFailingMember() throws Exception {
		ProtocolRelease release = release("1.21.11");
		try (ProtocolWorkerProcess worker = workerWithProbe(release, true)) {
			assertTrue(worker.diagnosticTail().contains("probe-mcprotocol=1.16.5"), worker.diagnosticTail());
			ProtocolPlayer player = worker.create(request(release, "Alice"), null);
			try {
				ProtocolChannel channel = player.channel().orElseThrow();
				assertFalse(channel.installedCapabilities().contains(ProbeWorkerExtension.ID));
				assertEquals("segment probe-mcprotocol 1.16.5 does not link against the MCProtocolLib release for Minecraft 1.21.11: "
						+ "missing class gone.Gone, referenced by probe.segment.Uses",
						channel.unavailableCapabilities().get(ProbeWorkerExtension.ID));
				assertTrue(channel.installedCapabilities().contains(EventWorkerExtension.ID));
			} finally {
				player.destroy();
			}
		}
	}

	/**
	 * Starts a worker whose host class path also holds a probe segment of the probe capability; a segment that does not
	 * link also holds a class that uses a library the worker's class path lacks.
	 */
	private ProtocolWorkerProcess workerWithProbe(ProtocolRelease release, boolean unlinked) throws Exception {
		TestSegment segment = TestSegment.create(temporary.resolve("probe-segment"), "mcprotocol", "probe-mcprotocol", "1.16.5")
				.probe(PROBE_ADAPTER);
		if (unlinked) {
			Path gone = TestSegment.plain(temporary.resolve("gone"))
					.compile("gone.Gone", "package gone; public final class Gone { public static void call() { } }")
					.root();
			segment.compile("probe.segment.Uses", "package probe.segment; final class Uses { void use() { gone.Gone.call(); } }", gone);
		}
		Path probe = segment.root();

		Thread thread = Thread.currentThread();
		ClassLoader previous = thread.getContextClassLoader();
		try (URLClassLoader withProbe = new URLClassLoader(new URL[]{probe.toUri().toURL()}, previous)) {
			thread.setContextClassLoader(withProbe);
			return workers.start(release);
		} finally {
			thread.setContextClassLoader(previous);
		}
	}

	private static Stream<Arguments> releases() {
		return RELEASES.stream().map(release -> Arguments.of(release.version(), release.protocol(), release.clientSegment()));
	}

	private static Set<String> builtIn(Set<String> capabilities) {
		return capabilities.stream().filter(BUILT_IN::contains).collect(Collectors.toSet());
	}

	private ProtocolRelease release(String version) {
		MinecraftVersion key = MinecraftVersion.parse(version);
		return McProtocolReleaseCatalog.load(null).releases().stream()
				.filter(release -> release.version().equals(key))
				.findFirst()
				.orElseThrow();
	}

	private PlayerRequest request(ProtocolRelease release, String name) {
		return PlayerRequest.builder()
				.name(name)
				.clientVersion(release.version())
				.connection(GameConnection.builder()
						.address(new InetSocketAddress("127.0.0.1", 9))
						.virtualHost("lobby.example.test")
						.sourceAddress(InetAddress.getLoopbackAddress())
						.build())
				.build();
	}

	/**
	 * What the worker of one release key must report.
	 */
	private record ReleaseExpectation(String version, int protocol, String clientSegment) {
	}
}
