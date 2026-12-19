package me.whereareiam.anvil.player.library.mcprotocol.client.v1_19_4;

import com.github.steveice10.mc.protocol.codec.MinecraftCodec;
import com.github.steveice10.mc.protocol.codec.MinecraftCodecHelper;
import com.github.steveice10.mc.protocol.data.game.chunk.ChunkSection;
import com.github.steveice10.mc.protocol.data.game.chunk.DataPalette;
import com.github.steveice10.mc.protocol.data.game.chunk.palette.PaletteType;
import com.github.steveice10.mc.protocol.data.game.chunk.palette.SingletonPalette;
import com.github.steveice10.mc.protocol.data.game.level.LightUpdateData;
import com.github.steveice10.mc.protocol.data.game.level.block.BlockChangeEntry;
import com.github.steveice10.mc.protocol.data.game.level.block.BlockEntityInfo;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.ClientboundKeepAlivePacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundBlockUpdatePacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundForgetLevelChunkPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket;
import com.github.steveice10.mc.protocol.packet.ingame.clientbound.level.ClientboundSectionBlocksUpdatePacket;
import com.github.steveice10.opennbt.tag.builtin.CompoundTag;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import me.whereareiam.anvil.edition.java.protocol.model.world.BlockPosition;
import me.whereareiam.anvil.edition.java.protocol.model.world.DimensionType;
import me.whereareiam.anvil.edition.java.protocol.model.world.Level;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.BlockChange;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.ChunkPosition;
import me.whereareiam.anvil.edition.java.protocol.model.world.chunk.LevelChunkSection;
import me.whereareiam.anvil.edition.java.protocol.packet.ServerboundPacket;
import me.whereareiam.anvil.edition.java.protocol.packet.world.chunk.ClientboundBlockUpdate;
import me.whereareiam.anvil.edition.java.protocol.packet.world.chunk.ClientboundForgetLevelChunk;
import me.whereareiam.anvil.edition.java.protocol.packet.world.chunk.ClientboundLevelChunkWithLight;
import me.whereareiam.anvil.edition.java.protocol.packet.world.chunk.ClientboundSectionBlocksUpdate;
import me.whereareiam.anvil.player.api.model.Key;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.ConnectionLevel;
import me.whereareiam.anvil.player.library.mcprotocol.client.translation.PacketDemand;
import org.cloudburstmc.math.vector.Vector3i;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChunkPacketsTest {
	private static final int BIOME_BITS = 6;
	/**
	 * Bytes the game may leave after a column's sections, since it sizes a column's bytes by more than they take.
	 */
	private static final int PADDING = 2;

	private final ConnectionLevel level = new ConnectionLevel();
	private final ChunkPackets packets = new ChunkPackets(level, PacketDemand.EVERY);

	@Test
	void decodesAsManySectionsAsTheLevelHasFromTheirPalettes() {
		ChunkSection paletted = airFirst();
		paletted.setBlock(1, 2, 3, 9);
		ChunkSection direct = airFirst();
		for (int state = 1; state <= 300; state++) direct.setBlock(state % 16, state / 256, (state / 16) % 16, state);

		level.enter(new Level(Key.minecraft("overworld"),
				DimensionType.withEffects(Key.minecraft("overworld"), Key.minecraft("overworld"), -64, 48)));
		ClientboundLevelChunkWithLight chunk = assertInstanceOf(ClientboundLevelChunkWithLight.class,
				packets.decode(chunk(-2, 5, paletted, uniform(7), direct)));

		assertEquals(new ChunkPosition(-2, 5), chunk.position());
		assertEquals(3, chunk.sections().size());
		assertEquals(9, chunk.sections().getFirst().blockState(1, 2, 3));
		assertEquals(LevelChunkSection.AIR, chunk.sections().getFirst().blockState(0, 0, 0));
		assertEquals(LevelChunkSection.uniform(7), chunk.sections().get(1));
		assertEquals(300, chunk.sections().get(2).blockState(300 % 16, 1, (300 / 16) % 16));
	}

	@Test
	void decodesForgettingAColumnAndBlockUpdates() {
		assertEquals(new ClientboundForgetLevelChunk(new ChunkPosition(3, -4)),
				packets.decode(new ClientboundForgetLevelChunkPacket(3, -4)));
		assertEquals(new ClientboundBlockUpdate(change(1, -60, 2, 5)),
				packets.decode(new ClientboundBlockUpdatePacket(new BlockChangeEntry(Vector3i.from(1, -60, 2), 5))));
		assertEquals(new ClientboundSectionBlocksUpdate(List.of(change(16, 0, 0, 1))),
				packets.decode(new ClientboundSectionBlocksUpdatePacket(1, 0, 0, false,
						new BlockChangeEntry(Vector3i.from(16, 0, 0), 1))));
	}

	@Test
	void leavesPacketsOfOtherAreasToOtherTranslations() {
		assertNull(packets.decode(new ClientboundKeepAlivePacket(7)));
		assertNull(packets.encode(new UnknownPacket()));
	}

	@Test
	void carriesTheColumnsAndTheirUpdates() {
		assertEquals(Set.of(ClientboundBlockUpdate.class, ClientboundForgetLevelChunk.class,
				ClientboundLevelChunkWithLight.class, ClientboundSectionBlocksUpdate.class), packets.packets());
	}

	/**
	 * A section whose palette starts with air, as the game's sections do; the library's own empty section has no
	 * palette entry at all.
	 */
	private static ChunkSection airFirst() {
		ChunkSection section = new ChunkSection();
		section.setBlock(0, 0, 0, LevelChunkSection.AIR);
		return section;
	}

	private static ChunkSection uniform(int state) {
		return new ChunkSection(4096, new DataPalette(new SingletonPalette(state), null, PaletteType.CHUNK,
				DataPalette.GLOBAL_PALETTE_BITS_PER_ENTRY), DataPalette.createForBiome(BIOME_BITS));
	}

	private static ClientboundLevelChunkWithLightPacket chunk(int x, int z, ChunkSection... sections) {
		MinecraftCodecHelper helper = MinecraftCodec.CODEC.getHelperFactory().get();
		ByteBuf buf = Unpooled.buffer();
		for (ChunkSection section : sections) helper.writeChunkSection(buf, section);
		buf.writeZero(PADDING);

		LightUpdateData light = new LightUpdateData(new BitSet(), new BitSet(), new BitSet(), new BitSet(), List.of(),
				List.of(), true);
		return new ClientboundLevelChunkWithLightPacket(x, z, ByteBufUtil.getBytes(buf), new CompoundTag(""),
				new BlockEntityInfo[0], light);
	}

	private static BlockChange change(int x, int y, int z, int state) {
		return new BlockChange(BlockPosition.builder().x(x).y(y).z(z).build(), state);
	}

	private static final class UnknownPacket implements ServerboundPacket {
	}
}
