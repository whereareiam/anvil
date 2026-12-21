package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.KeyDeserializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.player.api.model.Key;

import java.io.IOException;

/**
 * The JSON form of a {@link Key}: its text, such as {@code "minecraft:zombie"}, which reading checks.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class KeyForm {
	/**
	 * Writes a key as its text.
	 */
	static final class Writer extends StdSerializer<Key> {
		Writer() {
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
	static final class Reader extends StdDeserializer<Key> {
		Reader() {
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
	static final class NameReader extends KeyDeserializer {
		@Override
		public Object deserializeKey(String name, DeserializationContext context) throws IOException {
			try {
				return Key.parse(name);
			} catch (IllegalArgumentException invalid) {
				return context.handleWeirdKey(Key.class, name, "Invalid key: %s", invalid.getMessage());
			}
		}
	}
}
