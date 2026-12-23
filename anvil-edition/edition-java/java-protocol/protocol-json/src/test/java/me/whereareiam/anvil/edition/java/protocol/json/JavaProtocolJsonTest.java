package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import me.whereareiam.anvil.edition.java.protocol.chat.ClientboundSystemChat;
import me.whereareiam.anvil.edition.java.protocol.cookie.ClientboundCookieRequest;
import me.whereareiam.anvil.edition.java.protocol.dialog.ClientboundShowDialog;
import me.whereareiam.anvil.edition.java.protocol.entity.ClientboundRemoveEntities;
import me.whereareiam.anvil.edition.java.protocol.entity.model.CustomName;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.entity.model.SharedFlags;
import me.whereareiam.anvil.edition.java.protocol.entity.state.ClientboundSetEntityData;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtCompound;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtInt;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtIntArray;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtString;
import me.whereareiam.anvil.edition.java.protocol.overlay.ClientboundBossEvent;
import me.whereareiam.anvil.edition.java.protocol.overlay.model.BossEventUpdateProgress;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundBlockUpdate;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.ClientboundLevelChunkWithLight;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.model.BlockChange;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.model.ChunkPosition;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.model.LevelChunkSection;
import me.whereareiam.anvil.edition.java.protocol.world.model.BlockPosition;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.text.model.Text;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JavaProtocolJsonTest {
	private final ObjectMapper mapper = JavaProtocolJson.configure(new ObjectMapper());
	private final JavaType packetClass = mapper.getTypeFactory()
			.constructType(new TypeReference<Class<? extends ClientboundPacket>>() {
			});

	@Test
	void readsBackEveryKindOfValueAsTheSamePacket() throws Exception {
		long[] data = new long[256];
		data[0] = 1;
		List<ClientboundPacket> packets = List.of(
				new ClientboundSystemChat(Text.literal("welcome"), false),
				new ClientboundBlockUpdate(new BlockChange(BlockPosition.builder().x(1).y(64).z(-3).build(), 9)),
				new ClientboundSetEntityData(new EntityId(42), List.of(new CustomName("Rex"),
						SharedFlags.builder().onFire(true).build())),
				new ClientboundRemoveEntities(List.of(new EntityId(1), new EntityId(2))),
				new ClientboundShowDialog(null, new NbtCompound(Map.of("type", new NbtString("notice"),
						"width", new NbtInt(200))), false),
				new ClientboundBossEvent(new UUID(0, 7), new BossEventUpdateProgress(0.5F)),
				new ClientboundLevelChunkWithLight(new ChunkPosition(2, -1), List.of(LevelChunkSection.EMPTY,
						LevelChunkSection.paletted(new int[]{0, 1}, 4, data), LevelChunkSection.direct(15,
								new long[1024])))
		);

		for (ClientboundPacket packet : packets) {
			String json = mapper.writerFor(ClientboundPacket.class).writeValueAsString(packet);

			assertEquals(packet, mapper.readValue(json, ClientboundPacket.class), json);
		}
	}

	@Test
	void namesTheKindOfASealedValueTheProtocolDoesNotKnow() throws Exception {
		Answer answer = new Typed("secret");

		assertEquals("{\"kind\":\"Typed\",\"text\":\"secret\"}", mapper.writeValueAsString(answer));
		assertEquals(answer, mapper.readValue(mapper.writeValueAsString(answer), Answer.class));
	}

	@Test
	void leavesASealedTypeTheFormItDeclares() throws Exception {
		assertEquals("{\"text\":\"ready\"}", mapper.writeValueAsString(new Notice("ready")));
		assertEquals(new Notice("ready"), mapper.readValue("{\"text\":\"ready\"}", Notice.class));
	}

	@Test
	void readsBackAMapNamedByKeys() throws Exception {
		TypeReference<Map<Key, String>> type = new TypeReference<>() {
		};
		Map<Key, String> named = Map.of(Key.of("example", "lobby"), "a", Key.minecraft("zombie"), "b");

		assertEquals(named, mapper.readValue(mapper.writeValueAsString(named), type));
		assertThrows(JsonMappingException.class, () -> mapper.readValue("{\"No Key\":\"a\"}", type));
	}

	@Test
	void namesAPacketByItsKindAndAnEntityIdByItsOwnMember() {
		JsonNode removed = mapper.valueToTree(new ClientboundRemoveEntities(List.of(new EntityId(42))));

		assertEquals("{\"kind\":\"ClientboundRemoveEntities\",\"entityIds\":[{\"entity\":42}]}", removed.toString());
	}

	@Test
	void writesEachValueUnderTheNamesOfItsFields() throws Exception {
		ObjectWriter packets = mapper.writerFor(ClientboundPacket.class);

		assertEquals("{\"kind\":\"ClientboundSystemChat\",\"text\":{\"content\":{\"kind\":\"LiteralContent\","
				+ "\"text\":\"welcome\"},\"style\":{\"color\":null,\"shadowColor\":null,\"decorations\":{},"
				+ "\"font\":null,\"insertion\":null,\"click\":null,\"hover\":null},\"children\":[]},\"overlay\":true}",
				packets.writeValueAsString(new ClientboundSystemChat(Text.literal("welcome"), true)));
		assertEquals("{\"kind\":\"ClientboundSetEntityData\",\"entityId\":{\"entity\":42},\"values\":[{\"kind\":\"SharedFlags\","
				+ "\"onFire\":true,\"sneaking\":false,\"sprinting\":false,\"swimming\":false,\"invisible\":false,"
				+ "\"glowing\":false,\"gliding\":false}]}",
				packets.writeValueAsString(new ClientboundSetEntityData(new EntityId(42),
						List.of(SharedFlags.builder().onFire(true).build()))));
		assertEquals("{\"kind\":\"ClientboundShowDialog\",\"registryId\":null,\"dialog\":{\"kind\":\"NbtCompound\","
				+ "\"entries\":{\"ids\":{\"kind\":\"NbtIntArray\",\"values\":[1,2]}}},\"configuration\":false}",
				packets.writeValueAsString(new ClientboundShowDialog(null,
						new NbtCompound(Map.of("ids", new NbtIntArray(new int[]{1, 2}))), false)));
	}

	@Test
	void writesAKeyAsItsTextAndReadsItBack() throws Exception {
		ClientboundCookieRequest request = new ClientboundCookieRequest(Key.of("example", "ticket"));
		String json = mapper.writerFor(ClientboundPacket.class).writeValueAsString(request);

		assertEquals("{\"kind\":\"ClientboundCookieRequest\",\"key\":\"example:ticket\"}", json);
		assertEquals(request, mapper.readValue(json, ClientboundPacket.class));
		assertEquals(Key.minecraft("ticket"), mapper.readValue("\"ticket\"", Key.class));
	}

	@Test
	void refusesTextThatIsNoKey() {
		assertThrows(JsonMappingException.class, () -> mapper.readValue("\"Example:Ticket\"", Key.class));
		assertThrows(JsonMappingException.class, () -> mapper.readValue("{}", Key.class));
	}

	@Test
	void writesAPacketClassAsItsKindAndReadsItBack() throws Exception {
		String json = mapper.writeValueAsString(ClientboundSystemChat.class);

		assertEquals("\"ClientboundSystemChat\"", json);
		assertEquals(ClientboundSystemChat.class, mapper.readValue(json, packetClass));
	}

	@Test
	void refusesAPacketKindTheProtocolDoesNotHave() {
		assertThrows(JsonMappingException.class, () -> mapper.readValue("\"ClientboundUnknown\"", packetClass));
		assertThrows(JsonMappingException.class, () -> mapper.writeValueAsString(String.class));
	}

	@Test
	void refusesASectionWhoseEncodingBreaksItsRules() {
		String json = "{\"kind\":\"ClientboundLevelChunkWithLight\",\"position\":{\"x\":0,\"z\":0},\"sections\":"
				+ "[{\"palette\":[0],\"bitsPerEntry\":4,\"data\":[]}]}";

		assertThrows(Exception.class, () -> mapper.readValue(json, ClientboundPacket.class));
	}

	/**
	 * A sealed type of another module, such as a capability's.
	 */
	private sealed interface Answer permits Typed {
	}

	private record Typed(String text) implements Answer {
	}

	/**
	 * A sealed type whose members are told apart by their own fields.
	 */
	@JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
	private sealed interface Message permits Notice {
	}

	private record Notice(String text) implements Message {
	}
}
