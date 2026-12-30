package com.steelandblood.world;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.entity.ModEntities;

/**
 * O ralo cresceu e o James mudou de lugar depois que já havia mundos criados. Nesses mundos, só as colunas
 * que mudaram no mapa são refeitas, na primeira vez em que alguém chega perto.
 */
public final class MapPatch extends SavedData {
	private static final Codec<MapPatch> CODEC = Codec.LONG.listOf().xmap(MapPatch::new, patch -> new ArrayList<>(patch.done));
	private static final SavedDataType<MapPatch> TYPE =
			new SavedDataType<>(SteelAndBlood.id("remendo_1"), () -> new MapPatch(List.of()), CODEC, null);
	private static final BlockPos OLD_KEEPER = new BlockPos(684, 65, 231);
	private static final BlockPos[] OLD_DRAWINGS = { new BlockPos(689, 65, 209), new BlockPos(690, 66, 249) };
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	/** Colunas que mudaram em cada chunk: z * 16 + x. */
	private static Map<ChunkPos, BitSet> columns;

	private final LongOpenHashSet done;

	private MapPatch(List<Long> done) {
		this.done = new LongOpenHashSet(done);
	}

	private static Map<ChunkPos, BitSet> columns() {
		if (columns == null) {
			Map<ChunkPos, BitSet> map = new LinkedHashMap<>();

			try (InputStream raw = MapPatch.class.getResourceAsStream("/sab_mapa/remendo.bin");
					DataInputStream in = new DataInputStream(raw)) {
				for (int n = in.readInt(); n > 0; n--) {
					ChunkPos chunk = new ChunkPos(in.readShort(), in.readShort());
					byte[] bits = new byte[32];
					in.readFully(bits);
					BitSet set = new BitSet(256);

					for (int i = 0; i < 256; i++) {
						set.set(i, (bits[i >> 3] >> 7 - (i & 7) & 1) != 0);
					}

					map.put(chunk, set);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}

			columns = map;
		}

		return columns;
	}

	private static long key(ChunkPos chunk) {
		return chunk.x() & 0xFFFFFFFFL | (long) chunk.z() << 32;
	}

	static void initialize() {
		// chunk que nasce agora já vem certo do mapa
		ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
			if (level.dimension() == PaintedKingdom.LEVEL && columns().containsKey(chunk.getPos())) {
				mark(level, chunk.getPos());
			}
		});
	}

	/** Só para os testes: finge que este mundo é de antes da mudança. */
	public static void forget(ServerLevel level) {
		MapPatch patch = level.getDataStorage().computeIfAbsent(TYPE);
		patch.done.clear();
		patch.setDirty();
	}

	public static boolean isDone(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE).done.size() >= columns().size();
	}

	private static void mark(ServerLevel level, ChunkPos chunk) {
		MapPatch patch = level.getDataStorage().computeIfAbsent(TYPE);

		if (patch.done.add(key(chunk))) {
			patch.setDirty();
		}
	}

	static void tick(ServerLevel level) {
		MapPatch patch = level.getDataStorage().computeIfAbsent(TYPE);

		if (level.getGameTime() % 20 == 0) {
			BlockPos home = PaintedMap.get().point("faroleiro");
			level.getEntities(ModEntities.KEEPER, keeper -> keeper.anchor().equals(OLD_KEEPER) && !home.equals(OLD_KEEPER))
					.forEach(Entity::discard);
		}

		if (patch.done.size() >= columns().size() || level.getGameTime() % 2 != 0) {
			return;
		}

		for (ChunkPos chunk : columns().keySet()) {
			if (!patch.done.contains(key(chunk)) && level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null
					&& patch.isTurn(level, chunk)) {
				repaint(level, chunk);
				mark(level, chunk);
				return;
			}
		}
	}

	private static boolean holds(ChunkPos chunk, BlockPos pos) {
		return pos.getX() >> 4 == chunk.x() && pos.getZ() >> 4 == chunk.z();
	}

	/** O chunk do meio de uma arena fica por último: é ele que põe o chefe no lugar. */
	private boolean isTurn(ServerLevel level, ChunkPos chunk) {
		PaintedMap map = PaintedMap.get();

		if (!holds(chunk, map.point("polvo")) && !holds(chunk, map.point("faroleiro"))) {
			return true;
		}

		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				ChunkPos near = new ChunkPos(chunk.x() + dx, chunk.z() + dz);

				if ((dx != 0 || dz != 0) && columns().containsKey(near) && !done.contains(key(near))) {
					return false;
				}
			}
		}

		return level.isPositionEntityTicking(chunk.getMiddleBlockPosition(64));
	}

	private static void repaint(ServerLevel level, ChunkPos chunk) {
		BitSet set = columns().get(chunk);
		BlockState[] fresh = new BlockState[PaintedMap.HEIGHT * 256];
		PaintedMap map = PaintedMap.get();
		map.paint(chunk.x(), chunk.z(), level.getSeed(), (x, y, z, state) -> fresh[y << 8 | z << 4 | x] = state);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int column = set.nextSetBit(0); column >= 0; column = set.nextSetBit(column + 1)) {
			for (int y = 0; y < PaintedMap.HEIGHT; y++) {
				BlockState state = fresh[y << 8 | column];
				state = state == null ? Blocks.AIR.defaultBlockState() : state;
				pos.set(chunk.getMinBlockX() + (column & 15), y, chunk.getMinBlockZ() + (column >> 4));

				if (level.getBlockState(pos) != state) {
					level.setBlock(pos, state, FLAGS);
				}
			}
		}

		for (BlockPos old : OLD_DRAWINGS) {
			if (holds(chunk, old)) {
				for (BlockPos part : new BlockPos[] { old.above(), old }) {
					if (level.getBlockState(part).is(ModBlocks.BOSS_DRAWING)) {
						level.setBlock(part, Blocks.AIR.defaultBlockState(), FLAGS);
					}
				}
			}
		}

		for (PaintedMap.Note note : map.notes("placa")) {
			if (holds(chunk, note.pos()) && set.get((note.pos().getZ() & 15) << 4 | note.pos().getX() & 15)) {
				ForgeCave.writeSign(level, note.pos(), note.rest().split("\\|", -1));
			}
		}

		if (holds(chunk, map.point("polvo"))) {
			DrainArena.place(level, map.point("polvo"));
		}

		if (holds(chunk, map.point("faroleiro"))) {
			BossAreas.removeCentered(level, OLD_KEEPER);
			KeeperArena.place(level, map.point("faroleiro"));
		}
	}
}
