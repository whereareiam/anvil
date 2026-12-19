package me.whereareiam.anvil.edition.java.data.registry;

import lombok.Getter;
import me.whereareiam.anvil.edition.java.data.registry.exception.RegistryDataUnavailableException;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The registry data Anvil ships for every Minecraft: Java Edition protocol it supports, by protocol number: the key of
 * each entry of the registries {@link me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry} names, by
 * the numeric ID packets carry.
 *
 * <p>Every Minecraft version of one protocol numbers its registries alike, so the data is keyed by the protocol number
 * a player's release speaks, such as {@code 767} for 1.21 and 1.21.1. It comes from the data reports of the vanilla
 * server of one version per protocol, which {@code registry-data.toml} pins; the build commits the extracted keys and
 * never downloads a server. Each protocol's data is read on first use and kept; lookups are safe from any thread.</p>
 *
 * <pre>{@code
 * Registry items = JavaRegistryData.shipped().require(767).registry(VanillaRegistry.ITEM);
 * Optional<Key> item = items.key(stack.id());
 * }</pre>
 */
public final class JavaRegistryData {
	private static final String INDEX = "registry-data.dat";

	/**
	 * The protocol numbers Anvil has registry data for, lowest first.
	 */
	@Getter
	private final @NotNull Set<Integer> protocols;
	private final @NotNull Map<Integer, ProtocolRegistries> registries = new ConcurrentHashMap<>();

	/**
	 * Creates the index of shipped registry data.
	 *
	 * @param protocols the protocols with registry data
	 */
	JavaRegistryData(@NotNull Set<Integer> protocols) {
		this.protocols = Collections.unmodifiableSet(new TreeSet<>(protocols));
	}

	/**
	 * Returns the registry data shipped with Anvil, read from its resources on first use.
	 *
	 * @return the shipped registry data
	 * @throws IllegalStateException when the shipped resources are missing
	 */
	public static @NotNull JavaRegistryData shipped() {
		return Shipped.DATA;
	}

	/**
	 * Looks up the registries of a protocol.
	 *
	 * @param protocol protocol number, such as {@code 767}
	 * @return the registries, or empty when Anvil has no registry data for the protocol
	 * @throws IllegalStateException when the protocol's shipped resource is missing
	 */
	public @NotNull Optional<ProtocolRegistries> find(int protocol) {
		if (!protocols.contains(protocol)) return Optional.empty();

		return Optional.of(registries.computeIfAbsent(protocol, JavaRegistryData::read));
	}

	/**
	 * Returns the registries of a protocol, or reports why there are none.
	 *
	 * @param protocol protocol number, such as {@code 767}
	 * @return the registries
	 * @throws RegistryDataUnavailableException when Anvil supports no such protocol
	 * @throws IllegalStateException when the protocol's shipped resource is missing
	 */
	public @NotNull ProtocolRegistries require(int protocol) {
		return find(protocol).orElseThrow(() -> new RegistryDataUnavailableException(protocol, "Anvil supports no such "
				+ "protocol; it ships registry data for " + protocols));
	}

	/**
	 * The resource holding a protocol's registries, beside this class.
	 */
	static @NotNull String registryResource(int protocol) {
		return "registries-" + protocol + ".dat";
	}

	/**
	 * The resource holding the index, beside this class.
	 */
	static @NotNull String indexResource() {
		return INDEX;
	}

	private static @NotNull ProtocolRegistries read(int protocol) {
		try (InputStream input = resource(registryResource(protocol))) {
			return RegistryDataCodec.readRegistries(input);
		} catch (IOException exception) {
			throw new UncheckedIOException("Could not read the shipped registry data of protocol " + protocol, exception);
		}
	}

	private static @NotNull InputStream resource(@NotNull String name) {
		InputStream stream = JavaRegistryData.class.getResourceAsStream(name);
		if (stream == null) throw new IllegalStateException("Anvil's registry data resource " + name + " is missing");

		return stream;
	}

	/**
	 * Reads the shipped index once, when {@link #shipped()} is first called.
	 */
	private static final class Shipped {
		private static final JavaRegistryData DATA = index();

		private static JavaRegistryData index() {
			try (InputStream input = resource(INDEX)) {
				return RegistryDataCodec.readIndex(input);
			} catch (IOException exception) {
				throw new UncheckedIOException("Could not read the shipped registry data index", exception);
			}
		}
	}
}
