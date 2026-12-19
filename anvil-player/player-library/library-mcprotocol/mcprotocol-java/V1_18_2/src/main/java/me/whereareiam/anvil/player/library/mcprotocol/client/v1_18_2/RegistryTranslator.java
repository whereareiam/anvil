package me.whereareiam.anvil.player.library.mcprotocol.client.v1_18_2;

import com.github.steveice10.mc.protocol.data.game.entity.Effect;
import com.github.steveice10.mc.protocol.data.game.entity.type.EntityType;
import com.github.steveice10.mc.protocol.data.game.inventory.ContainerType;
import me.whereareiam.anvil.edition.java.data.registry.JavaRegistryData;
import me.whereareiam.anvil.edition.java.data.registry.ProtocolRegistries;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.jetbrains.annotations.NotNull;

/**
 * Names the registry entries of the MCProtocolLib releases from 1.18.2 until 1.19.4 by their keys, from the registry
 * data of the release's protocol: entity types, menus, effects and sounds arrive as numeric IDs, which the library
 * reads into its constants. Both releases read an entity type's ID as the index of its constant; how they number menus
 * and effects differs, so each release's {@code ReleaseRegistries} gives those IDs back. The adapter creates one for
 * its protocol and hands it to every translation that names a registry entry.
 */
public abstract class RegistryTranslator {
	private final @NotNull ProtocolRegistries registries;

	/**
	 * Creates the translator of a protocol.
	 *
	 * @param protocol the protocol number of the release, such as {@code 758}
	 * @throws me.whereareiam.anvil.edition.java.data.registry.exception.RegistryDataUnavailableException when Anvil
	 * ships no registry data for the protocol
	 */
	protected RegistryTranslator(int protocol) {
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
	public final @NotNull Key key(@NotNull VanillaRegistry registry, int id) {
		return registries.registry(registry).key(id).orElseThrow(() -> new IllegalStateException("Protocol "
				+ registries.protocol() + " has no entry " + id + " in " + registry.key()));
	}

	/**
	 * Names the library's entity type, whose constant the library reads by its ID as the index into its constants.
	 *
	 * @param type the library's entity type
	 * @return the type's registry key, such as {@code minecraft:zombie}
	 */
	public final @NotNull Key entityType(@NotNull EntityType type) {
		return key(VanillaRegistry.ENTITY_TYPE, type.ordinal());
	}

	/**
	 * Names the library's menu type.
	 *
	 * @param type the library's container type
	 * @return the menu's registry key, such as {@code minecraft:cartography_table}
	 */
	public final @NotNull Key menu(@NotNull ContainerType type) {
		return key(VanillaRegistry.MENU, menuId(type));
	}

	/**
	 * Names the library's effect.
	 *
	 * @param effect the library's effect
	 * @return the effect's registry key, such as {@code minecraft:speed}
	 */
	public final @NotNull Key effect(@NotNull Effect effect) {
		return key(VanillaRegistry.MOB_EFFECT, effectId(effect));
	}

	/**
	 * Returns the ID the packet carried for the library's menu type.
	 *
	 * @param type the library's container type
	 * @return the menu's numeric ID
	 */
	protected abstract int menuId(@NotNull ContainerType type);

	/**
	 * Returns the ID the packet carried for the library's effect.
	 *
	 * @param effect the library's effect
	 * @return the effect's numeric ID
	 */
	protected abstract int effectId(@NotNull Effect effect);
}
