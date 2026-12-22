package me.whereareiam.anvil.player.api.text.content.nbt.model;

/**
 * Where the NBT of an {@link me.whereareiam.anvil.player.api.text.content.model.NbtContent NBT text component} comes
 * from: a block entity at a position, the entities a selector finds, or a command storage.
 *
 * <pre>{@code
 * String holder = switch (content.source()) {
 *     case BlockNbt block -> "block at " + block.coordinates();
 *     case EntityNbt entity -> "entities " + entity.selector();
 *     case StorageNbt storage -> "storage " + storage.storage();
 * };
 * }</pre>
 */
public sealed interface NbtSource permits BlockNbt, EntityNbt, StorageNbt {
}
