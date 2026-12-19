package me.whereareiam.anvil.edition.java.data.registry;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import me.whereareiam.anvil.edition.java.data.registry.model.RegistryDataSource;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The shipped registry data's binary form, written by the build's generator and read by {@link JavaRegistryData}: one
 * class for both directions, so the two can never disagree. Both ship in this module's JAR, so the data carries no
 * format version.
 *
 * <p>A protocol's file is its protocol, its {@link RegistryDataSource} and each registry the protocol's game has: the
 * registry's key and each entry's ID and key, the {@code minecraft} namespace left out of the keys that have it. The
 * index lists every protocol with data.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RegistryDataCodec {
	/**
	 * Writes a protocol's registries, compressed.
	 */
	static void writeRegistries(@NotNull ProtocolRegistries registries, @NotNull OutputStream output) throws IOException {
		try (DataOutputStream data = new DataOutputStream(new GZIPOutputStream(output))) {
			data.writeInt(registries.protocol());
			data.writeUTF(registries.source().minecraft());
			data.writeUTF(registries.source().server());

			List<Registry> carried = new ArrayList<>(registries.registries());
			data.writeInt(carried.size());
			for (Registry registry : carried) {
				data.writeUTF(registry.registry().key().toString());
				data.writeInt(registry.keys().size());
				for (Map.Entry<Integer, Key> entry : registry.keys().entrySet()) {
					data.writeInt(entry.getKey());
					Key key = entry.getValue();
					data.writeUTF(key.namespace().equals(Key.MINECRAFT) ? key.path() : key.toString());
				}
			}
		}
	}

	/**
	 * Reads a protocol's registries that {@link #writeRegistries} wrote.
	 */
	static @NotNull ProtocolRegistries readRegistries(@NotNull InputStream input) throws IOException {
		try (DataInputStream data = new DataInputStream(new GZIPInputStream(input))) {
			int protocol = data.readInt();
			RegistryDataSource source = RegistryDataSource.builder()
					.minecraft(data.readUTF())
					.server(data.readUTF())
					.build();

			List<Registry> registries = new ArrayList<>();
			for (int count = data.readInt(); registries.size() < count; ) {
				Key key = Key.parse(data.readUTF());
				VanillaRegistry registry = VanillaRegistry.find(key)
						.orElseThrow(() -> new IllegalStateException("The registry data names the unknown registry " + key));
				Map<Integer, Key> keys = new TreeMap<>();
				for (int entries = data.readInt(); keys.size() < entries; )
					keys.put(data.readInt(), Key.parse(data.readUTF()));
				registries.add(new Registry(registry, keys));
			}

			return new ProtocolRegistries(protocol, source, registries);
		}
	}

	/**
	 * Writes the index: each protocol with data.
	 */
	static void writeIndex(@NotNull JavaRegistryData index, @NotNull OutputStream output) throws IOException {
		try (DataOutputStream data = new DataOutputStream(new GZIPOutputStream(output))) {
			data.writeInt(index.protocols().size());
			for (int protocol : index.protocols())
				data.writeInt(protocol);
		}
	}

	/**
	 * Reads an index that {@link #writeIndex} wrote.
	 */
	static @NotNull JavaRegistryData readIndex(@NotNull InputStream input) throws IOException {
		try (DataInputStream data = new DataInputStream(new GZIPInputStream(input))) {
			TreeSet<Integer> protocols = new TreeSet<>();
			for (int count = data.readInt(); protocols.size() < count; )
				protocols.add(data.readInt());

			return new JavaRegistryData(protocols);
		}
	}
}
