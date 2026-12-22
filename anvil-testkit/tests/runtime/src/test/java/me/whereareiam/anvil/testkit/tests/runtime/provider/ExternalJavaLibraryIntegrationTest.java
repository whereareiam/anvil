package me.whereareiam.anvil.testkit.tests.runtime.provider;

import me.whereareiam.anvil.api.exception.CapabilityUnavailableException;
import me.whereareiam.anvil.api.player.SimulatedPlayer;
import me.whereareiam.anvil.api.player.model.PlayerConnection;
import me.whereareiam.anvil.api.version.model.MinecraftVersion;
import me.whereareiam.anvil.capability.cookies.Cookies;
import me.whereareiam.anvil.capability.messages.Messages;
import me.whereareiam.anvil.capability.movement.Movement;
import me.whereareiam.anvil.capability.session.Session;
import me.whereareiam.anvil.capability.sounds.Sounds;
import me.whereareiam.anvil.capability.world.World;
import me.whereareiam.anvil.capability.world.block.BlockQuery;
import me.whereareiam.anvil.capability.world.block.BlockView;
import me.whereareiam.anvil.capability.world.block.model.BlockPosition;
import me.whereareiam.anvil.capability.world.level.model.ChunkPosition;
import me.whereareiam.anvil.launcher.assembly.PlayerComposition;
import me.whereareiam.anvil.player.api.ProtocolPlayer;
import me.whereareiam.anvil.player.api.library.ProtocolLibrary;
import me.whereareiam.anvil.player.api.library.ProtocolLibraryRegistry;
import me.whereareiam.anvil.player.api.library.model.ProtocolLibraryContext;
import me.whereareiam.anvil.player.api.model.GameConnection;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.model.PlayerRequest;
import me.whereareiam.anvil.testkit.support.FixtureArtifacts;
import me.whereareiam.anvil.testkit.support.TestExtensionLoader;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that a protocol library built outside Anvil, on the public worker kits alone, runs the worker extensions
 * of the built-in capabilities: the fixture library speaks the Java Edition protocol in-process to a server that puts
 * the player in a level with one chunk column and echoes chat.
 */
@Tag("integration")
class ExternalJavaLibraryIntegrationTest {
	private static final String LIBRARY = "java-fixture";

	@TempDir
	Path temporary;

	@Test
	void composesTheBuiltInCapabilitiesOnAnotherLibrarySpeakingTheJavaEditionProtocol() throws Exception {
		try (var ignored = new TestExtensionLoader(FixtureArtifacts.javaLibrary(), false);
		     ProtocolLibrary library = ProtocolLibraryRegistry.discover().require(LIBRARY).create(context())) {
			ProtocolPlayer created = library.create(PlayerRequest.builder()
					.name("Alice")
					.clientVersion(MinecraftVersion.parse("1.21.11"))
					.connection(GameConnection.builder().address(new InetSocketAddress("localhost", 25565)).build())
					.build());
			SimulatedPlayer alice = PlayerComposition.create(List.of(LIBRARY))
					.compose(created, PlayerConnection.to("server"), null, removed -> { });

			Session session = alice.capability(Session.class);
			BlockView blocks = alice.capability(World.class).blocks();
			BlockPosition floor = new BlockPosition(0, -64, 0);
			assertEquals(Optional.empty(), blocks.block(floor));
			session.connect();
			session.connected();
			assertEquals(Key.minecraft("stone"), blocks.until(floor, BlockQuery.named(Key.minecraft("stone"))).name());
			assertEquals(Set.of(new ChunkPosition(0, 0)), blocks.loadedChunks());
			Movement movement = alice.capability(Movement.class);
			assertFalse(movement.physics().enabled(), "Movement binds on the physics kit");
			assertEquals(Optional.empty(), movement.position());
			Messages messages = alice.capability(Messages.class);
			messages.chat("hello");
			messages.command("anvil ping");

			assertEquals("<Alice> hello", messages.received("<Alice> hello").plain());
			assertEquals("ran /anvil ping", messages.received("ran /anvil ping").plain());
			session.disconnect();
			session.disconnected();
			assertFalse(session.state().connected());
			assertEquals(Set.of(), blocks.loadedChunks());
			assertEquals(Optional.empty(), blocks.block(floor));

			var cookies = assertThrows(CapabilityUnavailableException.class, () -> alice.capability(Cookies.class));
			assertTrue(cookies.getMessage().contains("the player's release has no "), cookies.getMessage());
			var sounds = assertThrows(CapabilityUnavailableException.class, () -> alice.capability(Sounds.class));
			assertTrue(sounds.getMessage().contains("the loaded " + LIBRARY + " release does not carry"),
					sounds.getMessage());
			alice.destroy();
		}
	}

	private ProtocolLibraryContext context() {
		return ProtocolLibraryContext.builder()
				.workers(launch -> {
					throw new AssertionError("The in-process library starts no worker");
				})
				.cacheDirectory(temporary.resolve("cache"))
				.accountsDirectory(temporary.resolve("accounts"))
				.artifacts((uri, destination, sha256) -> {
					throw new AssertionError("The in-process library resolves no " + uri);
				})
				.build();
	}
}
