package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.ClientboundPackets;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * The JSON form of a packet class: its kind in {@link ClientboundPackets}, such as {@code "ClientboundBlockUpdate"}.
 * The JSON form knows no other classes.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PacketClassForm {
	private static final Map<Class<?>, String> KINDS = kindsByClass();

	/**
	 * Writes a packet class as its kind.
	 */
	static final class Writer extends StdSerializer<Class<?>> {
		Writer() {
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
	 * Reads a packet class from its kind.
	 */
	static final class Reader extends StdDeserializer<Class<? extends ClientboundPacket>> {
		Reader() {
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

	private static Map<Class<?>, String> kindsByClass() {
		Map<Class<?>, String> kinds = new HashMap<>();
		for (Map.Entry<String, Class<? extends ClientboundPacket>> kind : ClientboundPackets.kinds().entrySet())
			kinds.put(kind.getValue(), kind.getKey());

		return Map.copyOf(kinds);
	}
}
