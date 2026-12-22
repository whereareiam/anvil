package me.whereareiam.anvil.edition.java.protocol.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.protocol.world.chunk.model.LevelChunkSection;

import java.io.IOException;

/**
 * The JSON form of a chunk section: its encoding as the server sent it, {@code palette}, absent for a direct section,
 * {@code bitsPerEntry} and the packed {@code data}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ChunkSectionForm {
	private static final String PALETTE = "palette";
	private static final String BITS = "bitsPerEntry";
	private static final String DATA = "data";

	/**
	 * Writes a chunk section's encoding.
	 */
	static final class Writer extends StdSerializer<LevelChunkSection> {
		Writer() {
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
	static final class Reader extends StdDeserializer<LevelChunkSection> {
		Reader() {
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
