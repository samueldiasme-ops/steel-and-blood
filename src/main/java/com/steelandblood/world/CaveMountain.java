package com.steelandblood.world;

import java.util.Random;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.block.ModBlocks;

/**
 * A montanha por cima da caverna: floresta nas encostas, vulcão no topo e a boca da entrada
 * no nível do chão. É levantada aos poucos, alguns pedaços por tick, para o jogo não travar.
 *
 * Coordenadas "locais": x/z a partir do ponto de chegada, y a partir do chão da entrada.
 */
public class CaveMountain {
	static final int CENTER_X = 68;
	static final int CENTER_Z = 89;
	static final int RADIUS = 150;
	static final int VOLCANO = 58;
	static final int CRATER = 17;
	private static final int MOUTH = 60;
	/** Até onde a encosta continua descendo quando o terreno em volta é mais baixo. */
	private static final int EDGE = RADIUS + 40;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	/** Diz se a caverna já ocupa esse ponto (a montanha não passa por cima). */
	public interface Used {
		boolean at(int x, int y, int z);
	}

	private static CaveMountain job;

	private final ServerLevel level;
	private final BlockPos start;
	private final Rotation rotation;
	private final Used used;
	private final ServerPlayer player;
	private final int size = EDGE * 2 + 1;
	private final int[] surface = new int[size * size];
	private final Random random = new Random(1234);
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
	private int column;
	private int tree;
	private int stage;
	private final MountainDetails details = new MountainDetails(this);

	private CaveMountain(ServerLevel level, BlockPos start, Rotation rotation, Used used, ServerPlayer player) {
		this.level = level;
		this.start = start;
		this.rotation = rotation;
		this.used = used;
		this.player = player;
		// o chão de antes, medido antes de a caverna ser colocada
		for (int i = 0; i < surface.length; i++) {
			int x = CENTER_X - EDGE + i % size;
			int z = CENTER_Z - EDGE + i / size;
			if (distance(x, z) <= EDGE) {
				BlockPos world = start.offset(new BlockPos(x, 0, z).rotate(rotation));
				surface[i] = level.getHeight(Heightmap.Types.WORLD_SURFACE, world.getX(), world.getZ()) - start.getY();
			}
		}
	}

	static CaveMountain prepare(ServerLevel level, BlockPos start, Rotation rotation, Used used, ServerPlayer player) {
		return new CaveMountain(level, start, rotation, used, player);
	}

	void begin() {
		job = this;
	}

	public static boolean busy() {
		return job != null;
	}

	static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (job != null && job.level.getServer() == server) {
				job.step();
			}
		});
	}

	static double distance(int x, int z) {
		return Math.hypot(x - CENTER_X, z - CENTER_Z);
	}

	private static double noise(int x, int z) {
		return Math.sin(x * 0.11) * Math.cos(z * 0.083) * 3 + Math.sin((x + z) * 0.047) * 4
				+ Math.sin(x * 0.31 + z * 0.23) * 1.2;
	}

	private static double slope(int x, int z, double d) {
		if (d >= RADIUS) {
			return RADIUS - d;
		}
		double foot = Math.min(1, (RADIUS - d) / 34);
		double h = foot * foot * (3 - 2 * foot) * (15 + 46 * Math.pow(1 - d / RADIUS, 1.4) + noise(x, z));
		if (d < VOLCANO) {
			h += 46 * Math.pow(1 - d / VOLCANO, 1.25);
		}
		return h;
	}

	/** Altura da montanha nesse ponto, acima do chão da entrada. */
	public static int height(int x, int z) {
		double d = distance(x, z);
		double h = slope(x, z, d);
		if (d < CRATER) {
			h = slope(x, z, CRATER) - 18 * (1 - d * d / (CRATER * CRATER));
		}
		return (int) Math.round(h);
	}

	private static int lavaLevel() {
		return (int) slope(CENTER_X, CENTER_Z + CRATER, CRATER) - 7;
	}

	private static boolean mouth(int x, int y, int z) {
		return z <= -2 && z >= -MOUTH && Math.abs(x) <= 3 && y >= 0 && y <= 5 && !(Math.abs(x) == 3 && y >= 4);
	}

	void set(int x, int y, int z, BlockState state) {
		level.setBlock(pos.setWithOffset(start, new BlockPos(x, y, z).rotate(rotation)), state.rotate(rotation), FLAGS);
	}

	/** A caverna ou a boca dela ocupam esse ponto. */
	boolean blocked(int x, int y, int z) {
		return used.at(x, y, z) || mouth(x, y, z);
	}

	private BlockState get(int x, int y, int z) {
		return level.getBlockState(pos.setWithOffset(start, new BlockPos(x, y, z).rotate(rotation)));
	}

	boolean filled(int x, int y, int z) {
		return !get(x, y, z).isAir();
	}

	void loot(int x, int y, int z) {
		ForgeCave.loot(level, start.offset(new BlockPos(x, y, z).rotate(rotation)), random);
	}

	/** Placa em pé virada para o lado indicado. */
	void sign(int x, int y, int z, Direction face, String... lines) {
		if (blocked(x, y, z)) {
			return;
		}
		int turn = face == Direction.SOUTH ? 0 : face == Direction.WEST ? 4 : face == Direction.NORTH ? 8 : 12;
		set(x, y, z, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, turn));
		ForgeCave.writeSign(level, start.offset(new BlockPos(x, y, z).rotate(rotation)), lines);
	}

	private void step() {
		long until = System.nanoTime() + 35_000_000L;
		while (System.nanoTime() < until) {
			if (column < surface.length) {
				column(column++);
			} else if (stage == 0) {
				int face = face();
				details.trail(face);
				details.stream();
				details.cabin(face);
				details.tower();
				stage = 1;
			} else if (tree < (size / 5) * (size / 5)) {
				tree(tree++);
			} else {
				finish();
				job = null;
				return;
			}
		}
		if (player != null && level.getGameTime() % 20 == 0) {
			int percent = column * 90 / surface.length;
			player.sendOverlayMessage(Component.literal("Levantando a montanha... " + percent + "%"));
		}
	}

	private void column(int i) {
		int x = CENTER_X - EDGE + i % size;
		int z = CENTER_Z - EDGE + i / size;
		double d = distance(x, z);
		if (d > EDGE) {
			return;
		}
		int top = height(x, z);
		if (top <= surface[i]) {
			return;
		}
		int lowNeighbour = Math.min(Math.min(height(x + 1, z), height(x - 1, z)),
				Math.min(height(x, z + 1), height(x, z - 1)));
		int crust = Math.max(top - 6, lowNeighbour - 2);
		boolean skirt = d > RADIUS - 16;
		int from = skirt ? surface[i] : Math.max(surface[i], -2);
		boolean volcano = d < VOLCANO + noise(z, x);
		double angle = Math.atan2(z - CENTER_Z, x - CENTER_X);
		// riscos de magma descendo do vulcão
		boolean stream = volcano && Math.abs(Math.sin(angle * 4 + Math.sin(d * 0.18) * 0.7)) < 0.09;

		for (int y = from; y <= top; y++) {
			if (y > 14 && y < crust) {
				continue; // miolo oco, ninguém vê
			}
			if (mouth(x, y, z) || used.at(x, y, z)) {
				continue;
			}
			BlockState state;
			if (volcano) {
				int k = random.nextInt(10);
				state = (stream && y == top) ? Blocks.MAGMA_BLOCK.defaultBlockState()
						: k < 5 ? Blocks.BLACKSTONE.defaultBlockState() : k < 8 ? Blocks.BASALT.defaultBlockState()
								: k < 9 ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.TUFF.defaultBlockState();
			} else if (y == top) {
				double patch = Math.sin(x * 0.21 + Math.sin(z * 0.13) * 2) * Math.cos(z * 0.17 + Math.sin(x * 0.09) * 2);
				double rock = Math.sin(x * 0.071 + 4) * Math.sin(z * 0.093 + 1) + Math.sin((x - z) * 0.21) * 0.2;
				state = rock > 0.72 ? (random.nextBoolean() ? Blocks.STONE : random.nextBoolean() ? Blocks.ANDESITE
						: Blocks.MOSSY_COBBLESTONE).defaultBlockState()
						: patch > 0.7 ? Blocks.MOSS_BLOCK.defaultBlockState()
								: patch < -0.72 ? (random.nextBoolean() ? Blocks.PODZOL : Blocks.COARSE_DIRT).defaultBlockState()
										: Blocks.GRASS_BLOCK.defaultBlockState();
			} else if (y > top - 4) {
				state = Blocks.DIRT.defaultBlockState();
			} else {
				state = random.nextInt(9) == 0 ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
			}
			set(x, y, z, state);
		}

		if (volcano && d > CRATER + 2 && !used.at(x, top + 1, z)) {
			double cluster = Math.sin(x * 0.33) * Math.sin(z * 0.29);
			if (cluster > 0.86) {
				int tall = 1 + Math.floorMod(x * 7 + z * 13, 5);
				for (int y = 1; y <= tall; y++) {
					set(x, top + y, z, Blocks.BASALT.defaultBlockState());
				}
			} else if (random.nextInt(60) == 0) {
				set(x, top, z, Blocks.MAGMA_BLOCK.defaultBlockState());
			}
		}

		if (d < CRATER && !mouth(x, top + 1, z)) {
			for (int y = top + 1; y <= lavaLevel(); y++) {
				set(x, y, z, Blocks.LAVA.defaultBlockState());
			}
		}

		if (!volcano && top > surface[i] + 1 && get(x, top, z).is(Blocks.GRASS_BLOCK) && !used.at(x, top + 1, z)
				&& !mouth(x, top + 1, z)) {
			details.plant(x, top, z);
		}
	}

	private void tree(int i) {
		int per = size / 5;
		int x = CENTER_X - EDGE + (i % per) * 5 + random.nextInt(4);
		int z = CENTER_Z - EDGE + (i / per) * 5 + random.nextInt(4);
		double d = distance(x, z);
		if (d > RADIUS + 12 || (Math.abs(x) < 9 && z < 4) || details.isReserved(x, z)) {
			return;
		}
		int ground = height(x, z);
		if (ground < 1 || used.at(x, ground + 1, z)) {
			return;
		}
		if (d < VOLCANO + 12) {
			if (d > VOLCANO - 10 && random.nextInt(4) == 0) {
				details.deadTree(x, z);
			}
			return;
		}
		int roll = random.nextInt(100);
		if (roll < 6) {
			return; // clareira
		}
		if (roll < 9) {
			details.fallenLog(x, z);
			return;
		}
		if (roll < 12) {
			details.boulder(x, z);
			return;
		}
		// bosques: cada canto da montanha tem um tipo que manda
		double wood = Math.sin(x * 0.045 + 1) + Math.cos(z * 0.052);
		int kind = roll < 20 ? 6 : ground > 42 ? 2 : wood > 0.9 ? 4 : wood < -0.9 ? 1 : roll > 94 ? 3 : roll > 90 ? 2
				: (z < 20 && roll > 70) ? 5 : 0;
		details.tree(x, z, kind);
	}

	/** Onde a boca da caverna sai na encosta. */
	public static int face() {
		for (int k = 2; k < MOUTH; k++) {
			if (height(0, -k) < 8) {
				return k;
			}
		}
		return MOUTH;
	}

	/** Boca da caverna, moldura da entrada e a fumaça do vulcão. */
	private void finish() {
		int face = face();
		for (int z = -2; z >= -MOUTH; z--) {
			for (int x = -3; x <= 3; x++) {
				for (int y = 0; y <= 5; y++) {
					if (mouth(x, y, z)) {
						set(x, y, z, Blocks.AIR.defaultBlockState());
					}
				}
				if (z >= -face - 4) {
					set(x, -1, z, (random.nextInt(3) == 0 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState());
				}
			}
		}
		BlockState pillar = ModBlocks.FORGE_PILLAR.defaultBlockState();
		int z = -face + 1;
		for (int x : new int[] { -4, 4 }) {
			for (int y = 0; y <= 6; y++) {
				set(x, y, z, pillar);
			}
			set(x, 4, z - 1, ModBlocks.FORGE_EMBER.defaultBlockState());
		}
		for (int x = -4; x <= 4; x++) {
			set(x, 6, z, (x == 0 ? ModBlocks.FORGE_EMBER : ModBlocks.FORGE_BRICKS).defaultBlockState());
			set(x, 7, z, ModBlocks.FORGE_BRICKS.defaultBlockState());
		}

		// pátio na frente da boca, para a fachada aparecer inteira
		for (int fz = -face; fz >= -face - 11; fz--) {
			for (int x = -8; x <= 8; x++) {
				for (int y = 0; y <= Math.max(14, height(x, fz) + 9); y++) {
					if (!used.at(x, y, fz)) {
						set(x, y, fz, Blocks.AIR.defaultBlockState());
					}
				}
				set(x, -1, fz, (random.nextInt(4) == 0 ? Blocks.MOSS_BLOCK : random.nextInt(3) == 0
						? Blocks.MOSSY_COBBLESTONE : random.nextBoolean() ? Blocks.STONE : Blocks.GRAVEL).defaultBlockState());
				set(x, -2, fz, Blocks.DIRT.defaultBlockState());
			}
		}
		details.gate(face);
		details.greenMouth(face);

		// fumaça saindo da cratera
		int lava = lavaLevel();
		for (int[] at : new int[][] { { 0, 0 }, { 6, 3 }, { -5, 5 }, { 3, -7 }, { -7, -3 } }) {
			int x = CENTER_X + at[0];
			int cz = CENTER_Z + at[1];
			for (int y = height(x, cz) + 1; y <= lava; y++) {
				set(x, y, cz, Blocks.BASALT.defaultBlockState());
			}
			set(x, lava + 1, cz, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true));
		}

		if (player != null) {
			player.sendOverlayMessage(Component.literal("A montanha está pronta."));
		}
	}
}
