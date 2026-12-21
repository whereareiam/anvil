package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DatabindContext;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.KeyDeserializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JsonTypeIdResolver;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.introspect.ClassIntrospector;
import com.fasterxml.jackson.databind.jsontype.NamedType;
import com.fasterxml.jackson.databind.jsontype.impl.TypeIdResolverBase;
import com.fasterxml.jackson.databind.module.SimpleDeserializers;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.module.SimpleSerializers;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.JavaProtocol;
import me.whereareiam.anvil.edition.java.protocol.model.entity.EntityId;
import me.whereareiam.anvil.edition.java.protocol.model.nbt.NbtTag;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.LevelChunkSection;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPackets;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.api.model.text.Text;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * The JSON form of the Java Edition protocol's values, as everything that writes them down shares it: the worker
 * channel that carries a player's values between its worker and the host, and the files packet recordings are kept in.
 *
 * <p>Values are immutable classes, read back through their creator parameters. A value of a polymorphic type names its
 * kind in a {@code kind} member: a {@link ClientboundPacket} by its kind in {@link ClientboundPackets}, and a member of
 * a sealed type, such as an {@link NbtTag}, a text's content or a capability's sealed value, by its class's simple
 * name, which is unique among the sealed type's members. An {@link EntityId} is an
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

	private static final String PALETTE = "palette";
	private static final String BITS = "bitsPerEntry";
	private static final String DATA = "data";

	private static final Map<Class<?>, String> KINDS = kindsByClass();
	private static final String PROTOCOL_PACKAGE = JavaProtocol.class.getPackageName();
	private static final String TEXT_PACKAGE = Text.class.getPackageName();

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
		writers.addSerializer(LevelChunkSection.class, new SectionWriter());
		writers.addSerializer(Key.class, new KeyWriter());

		ValueReaders readers = new ValueReaders();
		readers.addDeserializer(LevelChunkSection.class, new SectionReader());
		readers.addDeserializer(Key.class, new KeyReader());

		SimpleModule values = new SimpleModule("anvil-java-protocol");
		values.setSerializers(writers);
		values.setDeserializers(readers);
		values.addKeyDeserializer(Key.class, new KeyNameReader());
		mapper.registerModule(values);

		return mapper;
	}

	private static Map<Class<?>, String> kindsByClass() {
		Map<Class<?>, String> kinds = new HashMap<>();
		for (Map.Entry<String, Class<? extends ClientboundPacket>> kind : ClientboundPackets.kinds().entrySet())
			kinds.put(kind.getValue(), kind.getKey());

		return Map.copyOf(kinds);
	}

	@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = KIND)
	private interface Kind {
	}

	/**
	 * Gives every sealed type the {@code kind} member, which names each member by its class's simple name.
	 */
	@JsonTypeInfo(use = JsonTypeInfo.Id.CUSTOM, property = KIND)
	@JsonTypeIdResolver(SealedKindResolver.class)
	private interface SealedKind {
	}

	/**
	 * Mixes {@link SealedKind} into every sealed type of the protocol's values, those of the Java protocol and the
	 * text it carries, so their members, which inherit it, are written with their kind; the sealed types of whoever
	 * writes them alongside, such as a worker's messages, keep their own form.
	 */
	private static final class SealedKinds implements ClassIntrospector.MixInResolver {
		@Override
		public Class<?> findMixInClassFor(Class<?> type) {
			return type.isSealed() && protocolValue(type) ? SealedKind.class : null;
		}

		private static boolean protocolValue(Class<?> type) {
			String name = type.getPackageName();
			return name.startsWith(PROTOCOL_PACKAGE) || name.startsWith(TEXT_PACKAGE);
		}

		@Override
		public ClassIntrospector.MixInResolver copy() {
			return this;
		}
	}

	/**
	 * Names a member of a sealed type by its class's simple name and finds it among the sealed type's members, and
	 * those of the sealed types among them, by that name.
	 */
	static final class SealedKindResolver extends TypeIdResolverBase {
		private JavaType sealed;

		@Override
		public void init(JavaType sealed) {
			this.sealed = sealed;
		}

		@Override
		public String idFromValue(Object value) {
			return value.getClass().getSimpleName();
		}

		@Override
		public String idFromValueAndType(Object value, Class<?> type) {
			return type.getSimpleName();
		}

		@Override
		public JavaType typeFromId(DatabindContext context, String id) {
			Class<?> member = member(sealed.getRawClass(), id);
			return member == null ? null : context.constructSpecializedType(sealed, member);
		}

		@Override
		public JsonTypeInfo.Id getMechanism() {
			return JsonTypeInfo.Id.CUSTOM;
		}

		private static @Nullable Class<?> member(Class<?> type, String id) {
			if (!type.isSealed()) return type.getSimpleName().equals(id) ? type : null;

			for (Class<?> permitted : type.getPermittedSubclasses()) {
				Class<?> member = member(permitted, id);
				if (member != null) return member;
			}

			return null;
		}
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
	 * Writes a key as its text.
	 */
	private static final class KeyWriter extends StdSerializer<Key> {
		private KeyWriter() {
			super(Key.class);
		}

		@Override
		public void serialize(Key key, JsonGenerator json, SerializerProvider provider) throws IOException {
			json.writeString(key.toString());
		}
	}

	/**
	 * Reads a key from its text, which it checks.
	 */
	private static final class KeyReader extends StdDeserializer<Key> {
		private KeyReader() {
			super(Key.class);
		}

		@Override
		public Key deserialize(JsonParser json, DeserializationContext context) throws IOException {
			String text = json.getValueAsString();
			if (text == null) return context.reportInputMismatch(Key.class, "A key is text");

			try {
				return Key.parse(text);
			} catch (IllegalArgumentException invalid) {
				return context.reportInputMismatch(Key.class, "Invalid key: %s", invalid.getMessage());
			}
		}
	}

	/**
	 * Reads a key that names an entry of a map, such as a cookie's, from the same text.
	 */
	private static final class KeyNameReader extends KeyDeserializer {
		@Override
		public Object deserializeKey(String name, DeserializationContext context) throws IOException {
			try {
				return Key.parse(name);
			} catch (IllegalArgumentException invalid) {
				return context.handleWeirdKey(Key.class, name, "Invalid key: %s", invalid.getMessage());
			}
		}
	}

	/**
	 * Writes the values the JSON form gives a form of their own, and every class value as the kind of the packet class it
	 * is; the JSON form knows no other classes.
	 */
	private static final class ValueWriters extends SimpleSerializers {
		@Override
		public JsonSerializer<?> findSerializer(SerializationConfig config, JavaType type, BeanDescription description) {
			if (type.hasRawClass(Class.class)) return new PacketClassWriter();

			return super.findSerializer(config, type, description);
		}
	}

	/**
	 * Writes a packet class as its kind.
	 */
	private static final class PacketClassWriter extends StdSerializer<Class<?>> {
		private PacketClassWriter() {
			super(Class.class, false);
		}

		@Override
		public void serialize(Class<?> type, JsonGenerator json, SerializerProvider provider) throws IOException {
			String kind = KINDS.get(type);
			if (kind == null) throw JsonMappingException.from(provider, type.getName() + " is no packet value of the Java protocol");

			json.writeString(kind);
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
			if (type.hasRawClass(Class.class)) return new PacketClassReader();

			return super.findBeanDeserializer(type, config, description);
		}
	}

	/**
	 * Reads a packet class from its kind.
	 */
	private static final class PacketClassReader extends StdDeserializer<Class<? extends ClientboundPacket>> {
		private PacketClassReader() {
			super(Class.class);
		}

		@Override
		public Class<? extends ClientboundPacket> deserialize(JsonParser json, DeserializationContext context)
				throws IOException {
			String kind = json.getValueAsString();
			if (kind == null) return context.reportInputMismatch(Class.class, "A packet class is its kind");

			Class<? extends ClientboundPacket> type = ClientboundPackets.kinds().get(kind);
			if (type == null) return context.reportInputMismatch(Class.class, "The Java protocol has no packet of kind %s", kind);

			return type;
		}
	}

	/**
	 * Writes a chunk section's encoding.
	 */
	private static final class SectionWriter extends StdSerializer<LevelChunkSection> {
		private SectionWriter() {
			super(LevelChunkSection.class);
		}

		@Override
		public void serialize(LevelChunkSection section, JsonGenerator json, SerializerProvider provider)
				throws IOException {
			json.writeStartObject();
			int[] palette = section.palette();
			if (palette != null) {
				json.writeFieldName(PALETTE);
				json.writeArray(palette, 0, palette.length);
			}

			json.writeNumberField(BITS, section.bitsPerEntry());
			long[] data = section.data();
			json.writeFieldName(DATA);
			json.writeArray(data, 0, data.length);
			json.writeEndObject();
		}
	}

	/**
	 * Reads a chunk section's encoding through the factory of its kind, which checks it.
	 */
	private static final class SectionReader extends StdDeserializer<LevelChunkSection> {
		private SectionReader() {
			super(LevelChunkSection.class);
		}

		@Override
		public LevelChunkSection deserialize(JsonParser json, DeserializationContext context) throws IOException {
			JsonNode node = json.readValueAsTree();
			int bits = node.path(BITS).asInt();
			long[] data = context.readTreeAsValue(node.path(DATA), long[].class);
			JsonNode palette = node.get(PALETTE);
			try {
				if (palette == null) return LevelChunkSection.direct(bits, data);

				int[] entries = context.readTreeAsValue(palette, int[].class);
				return bits == 0 ? LevelChunkSection.uniform(entries[0]) : LevelChunkSection.paletted(entries, bits, data);
			} catch (IllegalArgumentException | IndexOutOfBoundsException invalid) {
				return context.reportInputMismatch(LevelChunkSection.class, "Invalid chunk section: %s", invalid.getMessage());
			}
		}
	}
}
