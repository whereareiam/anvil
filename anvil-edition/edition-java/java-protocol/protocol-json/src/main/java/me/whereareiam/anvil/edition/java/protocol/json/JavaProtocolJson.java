package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.jsontype.NamedType;
import com.fasterxml.jackson.databind.module.SimpleDeserializers;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.module.SimpleSerializers;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.entity.model.EntityId;
import me.whereareiam.anvil.edition.java.protocol.nbt.model.NbtTag;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPackets;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.model.LevelChunkSection;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * The JSON form of the Java Edition protocol's values, as everything that writes them down shares it: the worker
 * channel that carries a player's values between its worker and the host, and the files packet recordings are kept in.
 *
 * <p>Values are immutable classes, read back through their creator parameters. A value of a polymorphic type names its
 * kind in a {@code kind} member: a {@link ClientboundPacket} by its kind in {@link ClientboundPackets}, and a member of
 * a sealed type, such as an {@link NbtTag}, a text's content or a capability's sealed value, by its class's simple
 * name, which is unique among the sealed type's members. A sealed type that declares a form of its own with
 * {@link JsonTypeInfo} keeps that form. An {@link EntityId} is an
 * object with the one member {@code entity}, so whatever reads the JSON can tell entity IDs from other numbers. A
 * {@link Key} is its text, such as {@code "minecraft:zombie"}, and a packet class is its kind, such as
 * {@code "ClientboundBlockUpdate"}: the JSON form is where such text becomes its type. A chunk section is its encoding as
 * the server sent it: {@code palette}, absent for a direct section, {@code bitsPerEntry} and the packed
 * {@code data}.</p>
 *
 * <pre>{@code
 * ObjectMapper mapper = JavaProtocolJson.configure(new ObjectMapper());
 * JsonNode chat = mapper.valueToTree(new ClientboundSystemChat(Text.literal("welcome"), false));
 * ClientboundPacket packet = mapper.treeToValue(chat, ClientboundPacket.class);
 * }</pre>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JavaProtocolJson {
	/**
	 * The member that names a polymorphic value's kind.
	 */
	public static final String KIND = "kind";
	/**
	 * The one member of an entity ID's object.
	 */
	public static final String ENTITY = "entity";

	/**
	 * Teaches a mapper the JSON form of the protocol's values.
	 *
	 * @param mapper the mapper, which this changes
	 * @return the same mapper
	 */
	public static @NotNull ObjectMapper configure(@NotNull ObjectMapper mapper) {
		// The values read through fluent accessors, which are no JavaBean getters: their fields are their members.
		mapper.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY)
				.setVisibility(PropertyAccessor.GETTER, JsonAutoDetect.Visibility.NONE)
				.setVisibility(PropertyAccessor.IS_GETTER, JsonAutoDetect.Visibility.NONE);
		mapper.registerModule(new ParameterNamesModule(JsonCreator.Mode.PROPERTIES));
		mapper.setMixInResolver(new SealedKinds());

		mapper.addMixIn(ClientboundPacket.class, Kind.class);
		for (Map.Entry<String, Class<? extends ClientboundPacket>> kind : ClientboundPackets.kinds().entrySet())
			mapper.registerSubtypes(new NamedType(kind.getValue(), kind.getKey()));

		mapper.addMixIn(EntityId.class, EntityIdForm.class);

		ValueWriters writers = new ValueWriters();
		writers.addSerializer(LevelChunkSection.class, new ChunkSectionForm.Writer());
		writers.addSerializer(Key.class, new KeyForm.Writer());

		ValueReaders readers = new ValueReaders();
		readers.addDeserializer(LevelChunkSection.class, new ChunkSectionForm.Reader());
		readers.addDeserializer(Key.class, new KeyForm.Reader());

		SimpleModule values = new SimpleModule("anvil-java-protocol");
		values.setSerializers(writers);
		values.setDeserializers(readers);
		values.addKeyDeserializer(Key.class, new KeyForm.NameReader());
		mapper.registerModule(values);

		return mapper;
	}

	@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = KIND)
	private interface Kind {
	}

	/**
	 * Writes an entity ID as {@code {"entity": 42}}.
	 */
	private abstract static class EntityIdForm {
		@JsonCreator
		EntityIdForm(@JsonProperty(ENTITY) int value) {
		}

		@JsonProperty(ENTITY)
		abstract int value();
	}

	/**
	 * Writes the values the JSON form gives a form of their own, and every class value as the kind of the packet class it
	 * is; the JSON form knows no other classes.
	 */
	private static final class ValueWriters extends SimpleSerializers {
		@Override
		public JsonSerializer<?> findSerializer(SerializationConfig config, JavaType type, BeanDescription description) {
			if (type.hasRawClass(Class.class)) return new PacketClassForm.Writer();

			return super.findSerializer(config, type, description);
		}
	}

	/**
	 * Reads the values the JSON form gives a form of their own, and every class value as a packet class by its kind.
	 */
	private static final class ValueReaders extends SimpleDeserializers {
		@Override
		public JsonDeserializer<?> findBeanDeserializer(
				JavaType type,
				DeserializationConfig config,
				BeanDescription description
		) throws JsonMappingException {
			if (type.hasRawClass(Class.class)) return new PacketClassForm.Reader();

			return super.findBeanDeserializer(type, config, description);
		}
	}
}
