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
import java.util.zip.GZIPInputStream;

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
 * O ralo cresceu, o James mudou de lugar e a caverna do Ferreiro foi arrumada depois que já havia mundos criados.
 * Nesses mundos, só os blocos que mudaram no mapa são refeitos, na primeira vez em que alguém chega perto.
 */
public final class MapPatch extends SavedData {
	private static final Codec<MapPatch> CODEC = Codec.LONG.listOf().xmap(MapPatch::new, patch -> new ArrayList<>(patch.done));

	/** Uma mudança no mapa: o arquivo com os blocos dela e o que cada mundo já refez. */
	private enum Change {
		/** Lago e caverna do Ferreiro. */
		LAKE("remendo", "remendo_1"),
		/** Arena do Castelo Esquecido e Templo da Luz. */
		SAND("remendo2", "remendo_2"),
		/** A casa de telhado de cobertor, antes do deserto. */
		HOUSE("remendo3", "remendo_3"),
		/** A máquina do portão do Ferreiro e os apoios das engrenagens. */
		COGS("remendo4", "remendo_4"),
		/** A torre de brinquedos ao lado do tapete da Cama Andante. */
		TOYS("remendo5", "remendo_5"),
		/** O percurso mais difícil da mesma torre. */
		HARD("remendo6", "remendo_6"),
		/** A Banheira do Patinho, o James na ilha do farol e o Polvo sem o pier. */
		BATH("remendo7", "remendo_7"),
		/** A entrada dos Dois Gigantes na caverna e as Areias Vazias cheias, com baús. */
		GIANTS("remendo8", "remendo_8"),
		/** O Lago Espelhado, no vale dos Picos. */
		ICE("remendo9", "remendo_9"),
		/** O pátio do Soldado, no lugar do gigante congelado. */
		YARD("remendo10", "remendo_10"),
		/** Os bosques de carvalho nevado dos Picos. */
		GROVE("remendo11", "remendo_11");

		private final String file;
		private final SavedDataType<MapPatch> type;
		/** Blocos que mudaram em cada chunk: y * 256 + z * 16 + x. */
		private Map<ChunkPos, BitSet> cells;

		Change(String file, String saved) {
			this.file = file;
			type = new SavedDataType<>(SteelAndBlood.id(saved), () -> new MapPatch(List.of()), CODEC, null);
		}
	}
	/** Onde o James já morou, da primeira casa para a última. */
	private static final List<BlockPos> OLD_KEEPERS = List.of(new BlockPos(684, 65, 231), new BlockPos(690, 65, 263));
	private static final BlockPos[] OLD_DRAWINGS = { new BlockPos(689, 65, 209), new BlockPos(690, 66, 249) };
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private final LongOpenHashSet done;

	private MapPatch(List<Long> done) {
		this.done = new LongOpenHashSet(done);
	}

	private static Map<ChunkPos, BitSet> cells(Change change) {
		if (change.cells == null) {
			Map<ChunkPos, BitSet> map = new LinkedHashMap<>();

			try (InputStream raw = MapPatch.class.getResourceAsStream("/sab_mapa/" + change.file + ".bin.gz");
					DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
				for (int n = in.readInt(); n > 0; n--) {
					ChunkPos chunk = new ChunkPos(in.readShort(), in.readShort());
					byte[] bits = new byte[PaintedMap.HEIGHT * 32];
					in.readFully(bits);
					BitSet set = new BitSet(PaintedMap.HEIGHT * 256);

					for (int i = 0; i < PaintedMap.HEIGHT * 256; i++) {
						if ((bits[i >> 3] >> 7 - (i & 7) & 1) != 0) {
							set.set(i);
						}
					}

					map.put(chunk, set);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}

			change.cells = map;
		}

		return change.cells;
	}

	private static long key(ChunkPos chunk) {
		return chunk.x() & 0xFFFFFFFFL | (long) chunk.z() << 32;
	}

	static void initialize() {
		// chunk que nasce agora já vem certo do mapa
		ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
			if (level.dimension() == PaintedKingdom.LEVEL) {
				for (Change change : Change.values()) {
					if (cells(change).containsKey(chunk.getPos())) {
						mark(level, change, chunk.getPos());
					}
				}
			}
		});
	}

	/** Só para os testes: finge que este mundo é de antes das mudanças. */
	public static void forget(ServerLevel level) {
		for (Change change : Change.values()) {
			MapPatch patch = level.getDataStorage().computeIfAbsent(change.type);
			patch.done.clear();
			patch.setDirty();
		}
	}

	/** O chão do templo já é o do mapa novo neste mundo? */
	static boolean isTempleReady(ServerLevel level) {
		ChunkPos chunk = ChunkPos.containing(PaintedMap.get().point("templo"));
		return level.getDataStorage().computeIfAbsent(Change.SAND.type).done.contains(key(chunk));
	}

	/** A casa do ateliê já está de pé neste mundo? */
	static boolean isHouseReady(ServerLevel level) {
		MapPatch patch = level.getDataStorage().computeIfAbsent(Change.HOUSE.type);
		ChunkPos corner = ChunkPos.containing(PaintedMap.get().point("atelie"));

		for (int dx = 0; dx <= 1; dx++) {
			for (int dz = 0; dz <= 1; dz++) {
				ChunkPos chunk = new ChunkPos(corner.x() + dx, corner.z() + dz);

				if (cells(Change.HOUSE).containsKey(chunk) && !patch.done.contains(key(chunk))) {
					return false;
				}
			}
		}

		return true;
	}

	/** Este pedaço da caverna já tem a máquina ou o apoio da engrenagem? */
	static boolean isCogReady(ServerLevel level, BlockPos pos) {
		ChunkPos chunk = ChunkPos.containing(pos);
		return !cells(Change.COGS).containsKey(chunk) || level.getDataStorage().computeIfAbsent(Change.COGS.type).done.contains(key(chunk));
	}

	/** A torre de brinquedos já está inteira neste mundo? */
	static boolean isTowerReady(ServerLevel level) {
		long middle = key(ChunkPos.containing(ToyTower.origin()));
		return level.getDataStorage().computeIfAbsent(Change.TOYS.type).done.contains(middle)
				&& cells(Change.HARD).keySet().stream().allMatch(chunk -> level.getDataStorage().computeIfAbsent(Change.HARD.type).done.contains(key(chunk)));
	}

	/** A entrada nova da caverna e o deserto cheio já estão neste pedaço do mundo? */
	public static boolean isGiantReady(ServerLevel level, BlockPos pos) {
		ChunkPos chunk = ChunkPos.containing(pos);
		return !cells(Change.GIANTS).containsKey(chunk) || level.getDataStorage().computeIfAbsent(Change.GIANTS.type).done.contains(key(chunk));
	}

	/** A banheira inteira já está neste mundo? */
	static boolean isBathReady(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(Change.BATH.type).done.size() >= cells(Change.BATH).size();
	}

	/** Quantos chunks carregados ainda precisam ser refeitos. */
	public static int pending(ServerLevel level) {
		int count = 0;

		for (Change change : Change.values()) {
			MapPatch patch = level.getDataStorage().computeIfAbsent(change.type);
			count += (int) cells(change).keySet().stream().filter(chunk -> !patch.done.contains(key(chunk))
					&& level.isPositionEntityTicking(chunk.getMiddleBlockPosition(64))).count();
		}

		return count;
	}

	private static void mark(ServerLevel level, Change change, ChunkPos chunk) {
		MapPatch patch = level.getDataStorage().computeIfAbsent(change.type);

		if (patch.done.add(key(chunk))) {
			patch.setDirty();
		}
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % 20 == 0) {
			BlockPos home = PaintedMap.get().point("faroleiro");
			level.getEntities(ModEntities.KEEPER, keeper -> OLD_KEEPERS.contains(keeper.anchor()) && !home.equals(keeper.anchor()))
					.forEach(Entity::discard);
		}

		if (level.getGameTime() % 2 != 0) {
			return;
		}

		for (Change change : Change.values()) {
			MapPatch patch = level.getDataStorage().computeIfAbsent(change.type);

			if (patch.done.size() >= cells(change).size()) {
				continue;
			}

			for (ChunkPos chunk : cells(change).keySet()) {
				if (!patch.done.contains(key(chunk)) && level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null
						&& patch.isTurn(level, change, chunk)) {
					repaint(level, change, chunk);
					mark(level, change, chunk);
					return;
				}
			}
		}
	}

	private static boolean holds(ChunkPos chunk, BlockPos pos) {
		return pos.getX() >> 4 == chunk.x() && pos.getZ() >> 4 == chunk.z();
	}

	/** O chunk do meio de uma arena fica por último: é ele que põe o chefe no lugar. */
	private boolean isTurn(ServerLevel level, Change change, ChunkPos chunk) {
		if (change == Change.HOUSE || change == Change.COGS || change == Change.TOYS || change == Change.HARD
				|| change == Change.GIANTS || change == Change.GROVE) {
			return true;
		}

		PaintedMap map = PaintedMap.get();

		boolean middle = change == Change.BATH ? holds(chunk, map.point("faroleiro"))
				: change == Change.ICE ? holds(chunk, map.point("bailarina"))
				: change == Change.YARD ? holds(chunk, map.point("soldado"))
				: change == Change.LAKE ? holds(chunk, map.point("polvo"))
				: holds(chunk, map.point("castelo")) || holds(chunk, map.point("templo"));

		if (!middle) {
			return true;
		}

		int reach = change == Change.SAND ? 3 : change == Change.ICE || change == Change.YARD ? 2 : 1;

		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				ChunkPos near = new ChunkPos(chunk.x() + dx, chunk.z() + dz);

				if ((dx != 0 || dz != 0) && cells(change).containsKey(near) && !done.contains(key(near))
						&& !holds(near, map.point("templo"))) {
					return false;
				}
			}
		}

		return level.isPositionEntityTicking(chunk.getMiddleBlockPosition(64));
	}

	private static void repaint(ServerLevel level, Change change, ChunkPos chunk) {
		BitSet set = cells(change).get(chunk);
		BlockState[] fresh = new BlockState[PaintedMap.HEIGHT * 256];
		PaintedMap map = PaintedMap.get();
		map.paint(chunk.x(), chunk.z(), level.getSeed(), (x, y, z, state) -> fresh[y << 8 | z << 4 | x] = state);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int cell = set.nextSetBit(0); cell >= 0; cell = set.nextSetBit(cell + 1)) {
			BlockState state = fresh[cell] == null ? Blocks.AIR.defaultBlockState() : fresh[cell];
			pos.set(chunk.getMinBlockX() + (cell & 15), cell >> 8, chunk.getMinBlockZ() + (cell >> 4 & 15));

			if (level.getBlockState(pos) != state) {
				level.setBlock(pos, state, FLAGS);
			}
		}

		if (change == Change.HOUSE || change == Change.COGS || change == Change.TOYS || change == Change.HARD
				|| change == Change.GROVE) {
			signs(level, map, set, chunk);
			return;
		}

		if (change == Change.GIANTS) {
			signs(level, map, set, chunk);

			for (BlockPos chest : Treasure.spots()) {
				if (holds(chunk, chest)) {
					Treasure.fillEmpty(level, chest);
				}
			}

			return;
		}

		if (change == Change.ICE) {
			signs(level, map, set, chunk);

			if (holds(chunk, map.point("bailarina"))) {
				MirrorLake.place(level, map.point("bailarina"));
			}

			return;
		}

		if (change == Change.YARD) {
			signs(level, map, set, chunk);

			if (holds(chunk, map.point("soldado"))) {
				SoldierYard.place(level, map.point("soldado"));
			}

			return;
		}

		if (change == Change.BATH) {
			signs(level, map, set, chunk);

			if (holds(chunk, map.point("faroleiro"))) {
				OLD_KEEPERS.forEach(old -> BossAreas.removeCentered(level, old));
				KeeperArena.place(level, map.point("faroleiro"));
			}

			return;
		}

		if (change == Change.SAND) {
			signs(level, map, set, chunk);

			if (holds(chunk, map.point("castelo"))) {
				CastleArena.place(level, map.point("castelo"));
			}

			if (holds(chunk, map.point("templo"))) {
				LightTemple.place(level, map.point("templo"), PaintedKingdom.templeVariant(level));
			}

			return;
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

		signs(level, map, set, chunk);

		if (holds(chunk, map.point("polvo"))) {
			DrainArena.place(level, map.point("polvo"));
		}
	}

	private static void signs(ServerLevel level, PaintedMap map, BitSet set, ChunkPos chunk) {
		for (PaintedMap.Note note : map.notes("placa")) {
			if (holds(chunk, note.pos()) && set.get(note.pos().getY() << 8 | (note.pos().getZ() & 15) << 4 | note.pos().getX() & 15)) {
				ForgeCave.writeSign(level, note.pos(), note.rest().split("\\|", -1));
			}
		}
	}
}
