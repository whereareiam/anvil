package me.whereareiam.anvil.edition.java.data.registry;

import lombok.Getter;
import me.whereareiam.anvil.edition.java.data.registry.exception.RegistryDataUnavailableException;
import me.whereareiam.anvil.edition.java.data.registry.model.RegistryDataSource;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * The registries Anvil carries for one protocol, which every Minecraft version speaking it shares, as the vanilla
 * server of one of those versions reported them. A registry the protocol's game does not have, such as the command
 * argument types before 1.19, is absent.
 *
 * <pre>{@code
 * ProtocolRegistries registries = JavaRegistryData.shipped().require(player.protocolNumber());
 * Optional<Key> effect = registries.registry(VanillaRegistry.MOB_EFFECT).key(packet.effectId());
 * }</pre>
 */
public final class ProtocolRegistries {
	/**
	 * The protocol number the registries belong to, such as {@code 767}.
	 */
	@Getter
	private final int protocol;
	/**
	 * The server whose reports the registries come from.
	 */
	@Getter
	private final @NotNull RegistryDataSource source;
	private final @NotNull Map<VanillaRegistry, Registry> registries;

	/**
	 * Creates the registries of a protocol.
	 *
	 * @param protocol the protocol number
	 * @param source the server whose reports they come from
	 * @param registries the registries the protocol's game has
	 */
	ProtocolRegistries(int protocol, @NotNull RegistryDataSource source, @NotNull Collection<Registry> registries) {
		Map<VanillaRegistry, Registry> byKind = new EnumMap<>(VanillaRegistry.class);
		for (Registry registry : registries)
			if (byKind.put(registry.registry(), registry) != null)
				throw new IllegalArgumentException("Protocol " + protocol + " carries " + registry.registry().key() + " twice");

		this.protocol = protocol;
		this.source = source;
		this.registries = byKind;
	}

	/**
	 * Looks up a registry, which the protocol's game may not have.
	 *
	 * @param registry the registry
	 * @return its entries, or empty when the protocol's game has no such registry
	 */
	public @NotNull Optional<Registry> find(@NotNull VanillaRegistry registry) {
		return Optional.ofNullable(registries.get(registry));
	}

	/**
	 * Returns a registry, or reports that the protocol's game has none.
	 *
	 * @param registry the registry
	 * @return its entries
	 * @throws RegistryDataUnavailableException when the protocol's game has no such registry
	 */
	public @NotNull Registry registry(@NotNull VanillaRegistry registry) {
		return find(registry).orElseThrow(() -> new RegistryDataUnavailableException(protocol, "Minecraft "
				+ source.minecraft() + " reports no registry " + registry.key()));
	}

	/**
	 * The registries the protocol's game has.
	 */
	@NotNull Collection<Registry> registries() {
		return registries.values();
	}
}
