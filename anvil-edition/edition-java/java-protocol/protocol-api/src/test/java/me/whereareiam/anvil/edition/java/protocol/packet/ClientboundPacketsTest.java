package me.whereareiam.anvil.edition.java.protocol.packet;

import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundBlockUpdate;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundLevelChunkWithLight;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientboundPacketsTest {
	@Test
	void listsEveryClientboundPacketClassOfTheProtocol() throws IOException, URISyntaxException, ClassNotFoundException {
		Path root = Path.of(ClientboundPacket.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		Path protocol = root.resolve(JavaProtocol.class.getPackageName().replace('.', '/'));
		Set<Class<?>> compiled = new HashSet<>();
		try (Stream<Path> files = Files.walk(protocol)) {
			for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
				String name = root.relativize(file).toString().replace('/', '.').replaceAll("\\.class$", "");
				Class<?> type = Class.forName(name);
				if (!type.isInterface() && ClientboundPacket.class.isAssignableFrom(type)) compiled.add(type);
			}
		}

		assertEquals(compiled, Set.copyOf(ClientboundPackets.kinds().values()));
	}

	@Test
	void namesTheChunkColumnCostlyAndNoOtherPacket() {
		assertTrue(ClientboundPackets.isCostly(ClientboundLevelChunkWithLight.class));
		assertFalse(ClientboundPackets.isCostly(ClientboundBlockUpdate.class));
		assertFalse(ClientboundPackets.isCostly(ClientboundSystemChat.class));
	}

	@Test
	void namesEachPacketByItsSimpleName() {
		assertEquals("ClientboundBlockUpdate", ClientboundPackets.kind(ClientboundBlockUpdate.class));
	}

	@Test
	void refusesAClassOutsideTheCatalog() {
		assertThrows(IllegalArgumentException.class, () -> ClientboundPackets.kind(Stranger.class));
	}

	private static final class Stranger implements ClientboundPacket {
	}
}
