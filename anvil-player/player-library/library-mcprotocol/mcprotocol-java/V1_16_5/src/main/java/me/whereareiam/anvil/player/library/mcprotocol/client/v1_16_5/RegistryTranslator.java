package me.whereareiam.anvil.player.library.mcprotocol.client.v1_16_5;

import com.github.steveice10.mc.protocol.data.MagicValues;
import com.github.steveice10.mc.protocol.data.game.entity.type.EntityType;
import com.github.steveice10.mc.protocol.data.game.window.WindowType;
import me.whereareiam.anvil.edition.java.data.registry.JavaRegistryData;
import me.whereareiam.anvil.edition.java.data.registry.ProtocolRegistries;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * Names the registry entries of the MCProtocolLib releases from 1.16.5 until 1.17.1 by their keys, from the registry
 * data of the release's protocol: entity types, menus, effects and sounds arrive as numeric IDs, which the library
 * reads into its constants through its {@link MagicValues} table and reports back through the same table. The adapter
 * creates one for its protocol and hands it to every translation that names a registry entry.
 */
public final class RegistryTranslator {
	private final @NotNull ProtocolRegistries registries;

	/**
	 * Creates the translator of a protocol.
	 *
	 * @param protocol the protocol number of the release, such as {@code 754}
	 * @throws me.whereareiam.anvil.edition.java.data.registry.exception.RegistryDataUnavailableException when Anvil
	 * ships no registry data for the protocol
	 */
	public RegistryTranslator(int protocol) {
		this.registries = JavaRegistryData.shipped().require(protocol);
	}

	/**
	 * Names an entry by the ID a packet carried.
	 *
	 * @param registry the registry the ID belongs to
	 * @param id the entry's numeric ID
	 * @return the entry's key
	 * @throws IllegalStateException when the protocol's registry has no such entry
	 */
	public @NotNull Key key(@NotNull VanillaRegistry registry, int id) {
		return registries.registry(registry).key(id).orElseThrow(() -> new IllegalStateException("Protocol "
				+ registries.protocol() + " has no entry " + id + " in " + registry.key()));
	}

	/**
	 * Names the library's entity type.
	 *
	 * @param type the library's entity type
	 * @return the type's registry key, such as {@code minecraft:egg}
	 */
	public @NotNull Key entityType(@NotNull EntityType type) {
		return key(VanillaRegistry.ENTITY_TYPE, MagicValues.value(Integer.class, type));
	}

	/**
	 * Names the library's menu type.
	 *
	 * @param type the library's window type
	 * @return the menu's registry key, such as {@code minecraft:cartography_table}
	 */
	public @NotNull Key menu(@NotNull WindowType type) {
		return key(VanillaRegistry.MENU, MagicValues.value(Integer.class, type));
	}
}
