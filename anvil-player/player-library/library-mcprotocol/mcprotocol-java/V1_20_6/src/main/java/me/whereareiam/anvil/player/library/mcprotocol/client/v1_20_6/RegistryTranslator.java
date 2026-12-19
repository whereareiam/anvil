package me.whereareiam.anvil.player.library.mcprotocol.client.v1_20_6;

import me.whereareiam.anvil.edition.java.data.registry.JavaRegistryData;
import me.whereareiam.anvil.edition.java.data.registry.ProtocolRegistries;
import me.whereareiam.anvil.edition.java.data.registry.type.VanillaRegistry;
import me.whereareiam.anvil.player.api.model.Key;
import org.geysermc.mcprotocollib.protocol.data.game.command.CommandParser;
import org.geysermc.mcprotocollib.protocol.data.game.entity.Effect;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.jetbrains.annotations.NotNull;

/**
 * Names the registry entries of the MCProtocolLib releases from 1.20.5 on by their keys, from the registry data of the
 * release's protocol: entity types, menus, effects and command parsers arrive as numeric IDs, which the library reads
 * as the index of its constant ({@code from(id)}) and writes back as that index, so a constant's index is the ID the
 * packet carried. The adapter creates one for its protocol and hands it to every translation that names a registry
 * entry.
 */
public final class RegistryTranslator {
	private final @NotNull ProtocolRegistries registries;

	/**
	 * Creates the translator of a protocol.
	 *
	 * @param protocol the protocol number of the release, such as {@code 767}
	 * @throws me.whereareiam.anvil.edition.java.data.registry.exception.RegistryDataUnavailableException when Anvil
	 * ships no registry data for the protocol
	 */
	public RegistryTranslator(int protocol) {
		this.registries = JavaRegistryData.shipped().require(protocol);
	}

	/**
	 * Names the library's entity type.
	 *
	 * @param type the library's entity type
	 * @return the type's registry key, such as {@code minecraft:zombie}
	 */
	public @NotNull Key entityType(@NotNull EntityType type) {
		return key(VanillaRegistry.ENTITY_TYPE, type.ordinal());
	}

	/**
	 * Names the library's menu type.
	 *
	 * @param type the library's container type
	 * @return the menu's registry key, such as {@code minecraft:cartography_table}
	 */
	public @NotNull Key menu(@NotNull ContainerType type) {
		return key(VanillaRegistry.MENU, type.ordinal());
	}

	/**
	 * Names the library's effect.
	 *
	 * @param effect the library's effect
	 * @return the effect's registry key, such as {@code minecraft:speed}
	 */
	public @NotNull Key effect(@NotNull Effect effect) {
		return key(VanillaRegistry.MOB_EFFECT, effect.ordinal());
	}

	/**
	 * Names the library's command parser.
	 *
	 * @param parser the library's parser
	 * @return the parser's registry key, such as {@code brigadier:bool}
	 */
	public @NotNull Key parser(@NotNull CommandParser parser) {
		return key(VanillaRegistry.COMMAND_ARGUMENT_TYPE, parser.ordinal());
	}

	private Key key(VanillaRegistry registry, int id) {
		return registries.registry(registry).key(id).orElseThrow(() -> new IllegalStateException("Protocol "
				+ registries.protocol() + " has no entry " + id + " in " + registry.key()));
	}
}
