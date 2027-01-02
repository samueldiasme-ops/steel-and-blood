package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import com.steelandblood.block.ModBlocks;

/** O Reino do Quadro, desenhado bloco a bloco: guarda cada chunk comprimido e abre quando o jogo pede. */
final class PaintedMap {
	static final int HEIGHT = 256;

	/** Linha do arquivo de anotações: tipo, posição e o resto. */
	record Note(String kind, BlockPos pos, String rest) {
	}

	/** Posição do tipo de minério de cada veio (0 a 127) no sorteio do mundo. */
	private static final int VEINS = 128;

	private static PaintedMap instance;

	private final BlockState[] palette;
	/** Número do veio de cada item da paleta, ou -1. */
	private final int[] vein;
	private final int firstX;
	private final int firstZ;
	private final int side;
	private final int biomeSide;
	private final byte[] biomes;
	private final byte[][] chunks;
	final Map<String, List<Note>> notes = new HashMap<>();

	static synchronized PaintedMap get() {
		if (instance == null) {
			instance = new PaintedMap();
		}

		return instance;
	}

	private PaintedMap() {
		try (InputStream raw = PaintedMap.class.getResourceAsStream("/sab_mapa/mapa.bin");
				DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(raw))) {
			palette = new BlockState[in.readInt()];
			vein = new int[palette.length];

			for (int i = 0; i < palette.length; i++) {
				byte[] text = new byte[in.readUnsignedShort()];
				in.readFully(text);
				String name = new String(text, StandardCharsets.UTF_8);
				boolean isVein = name.startsWith("sab:vein_");
				vein[i] = isVein ? Integer.parseInt(name.substring(9)) : -1;
				palette[i] = isVein ? Blocks.STONE.defaultBlockState()
						: BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, name, false).blockState();
			}

			firstX = in.readInt();
			firstZ = in.readInt();
			side = in.readInt();
			biomeSide = in.readInt();
			biomes = new byte[biomeSide * biomeSide];
			in.readFully(biomes);
			chunks = new byte[side * side][];

			for (int i = 0; i < chunks.length; i++) {
				chunks[i] = new byte[in.readInt()];
			}

			for (byte[] chunk : chunks) {
				in.readFully(chunk);
			}
		} catch (IOException | CommandSyntaxException e) {
			throw new IllegalStateException("Mapa do quadro com problema: " + e.getMessage(), e);
		}

		try (BufferedReader in = new BufferedReader(new InputStreamReader(
				PaintedMap.class.getResourceAsStream("/sab_mapa/mapa.txt"), StandardCharsets.UTF_8))) {
			String line;

			while ((line = in.readLine()) != null) {
				String kind = line.substring(0, line.indexOf(' '));
				String text = line.substring(line.indexOf(' ') + 1);

				if (kind.equals("ente")) {
					// ente <tipo> x y z giro dados
					String[] p = text.split(" ", 6);
					add(new Note(kind, BlockPos.containing(Double.parseDouble(p[1]), Double.parseDouble(p[2]),
							Double.parseDouble(p[3])), text));
				} else {
					String[] p = text.split("[ |]", 4);
					add(new Note(kind, new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])),
							p.length > 3 ? p[3] : ""));
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private void add(Note note) {
		notes.computeIfAbsent(note.kind(), k -> new ArrayList<>()).add(note);
	}

	List<Note> notes(String kind) {
		return notes.getOrDefault(kind, List.of());
	}

	BlockPos point(String kind) {
		return notes(kind).get(0).pos();
	}

	int biome(int quartX, int quartZ) {
		int x = Math.clamp(quartX - firstX * 4, 0, biomeSide - 1);
		int z = Math.clamp(quartZ - firstZ * 4, 0, biomeSide - 1);
		return biomes[z * biomeSide + x];
	}

	/** Posição da Noite sem Fim na lista de biomas da dimensão. */
	private static final int ENDLESS_NIGHT = 2;

	boolean isEndlessNight(int x, int z) {
		return biome(x >> 2, z >> 2) == ENDLESS_NIGHT;
	}

	private long[] nightChunks;

	/** Chunks com algum pedaço da Noite sem Fim: x nos 32 bits de baixo, z nos de cima. */
	long[] endlessNightChunks() {
		if (nightChunks == null) {
			var list = new it.unimi.dsi.fastutil.longs.LongArrayList();

			for (int cz = 0; cz < biomeSide / 4; cz++) {
				for (int cx = 0; cx < biomeSide / 4; cx++) {
					boolean night = false;

					for (int i = 0; i < 16 && !night; i++) {
						night = biomes[(cz * 4 + i / 4) * biomeSide + cx * 4 + i % 4] == ENDLESS_NIGHT;
					}

					if (night) {
						list.add(firstX + cx & 0xFFFFFFFFL | (long) (firstZ + cz) << 32);
					}
				}
			}

			nightChunks = list.toLongArray();
		}

		return nightChunks;
	}

	private static final int LAKE = 4;

	/** Posição das Areias Vazias na lista de biomas da dimensão. */
	private static final int DESERT = 3;

	boolean isDesert(int x, int z) {
		return biome(x >> 2, z >> 2) == DESERT;
	}

	/** Posição dos Picos na lista de biomas da dimensão. */
	private static final int PEAKS = 5;

	boolean isPeaks(int x, int z) {
		return biome(x >> 2, z >> 2) == PEAKS;
	}

	boolean isLake(int x, int z) {
		return biome(x >> 2, z >> 2) == LAKE;
	}

	interface Painter {
		void set(int x, int y, int z, BlockState state);
	}

	/** Pinta um chunk; fora da moldura não há nada. */
	void paint(int chunkX, int chunkZ, long seed, Painter painter) {
		int cx = chunkX - firstX;
		int cz = chunkZ - firstZ;

		if (cx < 0 || cz < 0 || cx >= side || cz >= side) {
			return;
		}

		byte[] data = new byte[HEIGHT * 256 * 6];
		int length;

		try (Inflater inflater = new Inflater()) {
			inflater.setInput(chunks[cz * side + cx]);
			length = inflater.inflate(data);
		} catch (DataFormatException e) {
			throw new IllegalStateException(e);
		}

		BlockState[] ores = ores(seed);
		int cell = 0;
		int at = 0;

		while (at < length) {
			int count = 0;
			int index = 0;

			for (int shift = 0;; shift += 7) {
				byte b = data[at++];
				count |= (b & 127) << shift;
				if (b >= 0) {
					break;
				}
			}

			for (int shift = 0;; shift += 7) {
				byte b = data[at++];
				index |= (b & 127) << shift;
				if (b >= 0) {
					break;
				}
			}

			if (index != 0) {
				BlockState state = vein[index] >= 0 ? ores[vein[index]] : palette[index];

				for (int i = cell; i < cell + count; i++) {
					painter.set(i & 15, i >> 8, i >> 4 & 15, state);
				}
			}

			cell += count;
		}
	}

	/** O lugar dos veios é do mapa; o minério de cada um é sorteado em cada mundo. */
	private static BlockState[] ores(long seed) {
		Random random = new Random(seed ^ 0x5AB5AB);
		BlockState[] out = new BlockState[VEINS];
		// caverna do Ferreiro (0 a 63): mais rica
		Block[] cave = { Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
				ModBlocks.ONIRITA_ORE, ModBlocks.UMBRITA_ORE };
		int[] caveShare = { 22, 15, 12, 9, 6 };
		// resto do reino (64 a 127)
		Block[] land = { Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.GOLD_ORE, Blocks.REDSTONE_ORE,
				Blocks.LAPIS_ORE, Blocks.DIAMOND_ORE, ModBlocks.ONIRITA_ORE, ModBlocks.UMBRITA_ORE };
		int[] landShare = { 18, 18, 7, 6, 3, 3, 3, 4, 2 };
		deal(out, 0, cave, caveShare, random);
		deal(out, 64, land, landShare, random);
		return out;
	}

	private static void deal(BlockState[] out, int from, Block[] blocks, int[] share, Random random) {
		List<BlockState> bag = new ArrayList<>();

		for (int i = 0; i < blocks.length; i++) {
			for (int n = 0; n < share[i]; n++) {
				bag.add(blocks[i].defaultBlockState());
			}
		}

		java.util.Collections.shuffle(bag, random);

		for (int i = 0; i < 64; i++) {
			out[from + i] = bag.get(i % bag.size());
		}
	}
}
