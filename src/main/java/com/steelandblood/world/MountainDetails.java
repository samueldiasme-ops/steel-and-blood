package com.steelandblood.world;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * O que dá vida à montanha: trilha até a cratera, riacho e lagoa, cabana do mineiro, torre em ruínas,
 * árvores de vários tipos, troncos caídos, pedras com musgo, árvores mortas perto do vulcão.
 */
final class MountainDetails {
	private final CaveMountain m;
	private final Random random = new Random(99);
	/** Pontos onde não nasce árvore (trilha, água, construções). */
	final Set<Long> reserved = new HashSet<>();

	MountainDetails(CaveMountain m) {
		this.m = m;
	}

	private static long key(int x, int z) {
		return ((long) x << 32) ^ (z & 0xffffffffL);
	}

	boolean isReserved(int x, int z) {
		return reserved.contains(key(x, z));
	}

	private void reserve(int x, int z, int r) {
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				reserved.add(key(x + dx, z + dz));
			}
		}
	}

	private static BlockState of(Block block) {
		return block.defaultBlockState();
	}

	private void set(int x, int y, int z, BlockState state) {
		if (!m.blocked(x, y, z)) {
			m.set(x, y, z, state);
		}
	}

	private void set(int x, int y, int z, Block block) {
		set(x, y, z, of(block));
	}

	private void lantern(int x, int y, int z, boolean hanging) {
		set(x, y, z, of(Blocks.LANTERN).setValue(LanternBlock.HANGING, hanging));
	}

	/** Poste com lampião. */
	private void post(int x, int z) {
		int g = CaveMountain.height(x, z);
		set(x, g + 1, z, Blocks.SPRUCE_FENCE);
		set(x, g + 2, z, Blocks.SPRUCE_FENCE);
		lantern(x, g + 3, z, false);
	}

	// ------------------------------------------------------------------ trilha até a cratera
	void trail(int face) {
		int sx = 0;
		int sz = -face - 3;
		double a0 = Math.atan2(sz - CaveMountain.CENTER_Z, sx - CaveMountain.CENTER_X);
		double d0 = CaveMountain.distance(sx, sz);
		double d1 = CaveMountain.CRATER + 3;
		int steps = 900;
		int posts = 0;

		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			double a = a0 + t * Math.PI * 2.3;
			double d = d0 + (d1 - d0) * Math.pow(t, 0.9) + Math.sin(t * 40) * 1.5;
			int x = (int) Math.round(CaveMountain.CENTER_X + Math.cos(a) * d);
			int z = (int) Math.round(CaveMountain.CENTER_Z + Math.sin(a) * d);

			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 0; dz++) {
					int g = CaveMountain.height(x + dx, z + dz);
					boolean rock = d < CaveMountain.VOLCANO;
					Block ground = rock ? (random.nextBoolean() ? Blocks.GRAVEL : Blocks.POLISHED_BLACKSTONE)
							: random.nextInt(5) == 0 ? Blocks.COARSE_DIRT : random.nextInt(7) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH;
					set(x + dx, g, z + dz, ground);
					for (int y = 1; y <= 3; y++) {
						set(x + dx, g + y, z + dz, Blocks.AIR);
					}
				}
			}
			reserve(x, z, 3);

			if (i % 22 == 11) {
				int side = (posts++ % 2 == 0) ? 3 : -3;
				post(x + (int) Math.round(Math.cos(a) * side), z + (int) Math.round(Math.sin(a) * side));
			}
		}
	}

	// ------------------------------------------------------------------ riacho e lagoa
	void stream() {
		double a = Math.toRadians(175);
		int lastX = 0;
		int lastZ = 0;

		for (double d = CaveMountain.VOLCANO + 4; d < CaveMountain.RADIUS - 36; d += 0.6) {
			double bend = a + Math.sin(d * 0.11) * 0.09;
			int x = (int) Math.round(CaveMountain.CENTER_X + Math.cos(bend) * d);
			int z = (int) Math.round(CaveMountain.CENTER_Z + Math.sin(bend) * d);
			int g = CaveMountain.height(x, z);

			for (int dz = -2; dz <= 2; dz++) {
				int gg = CaveMountain.height(x, z + dz);
				if (Math.abs(dz) <= 1) {
					set(x, gg - 1, z + dz, Blocks.GRAVEL);
					set(x, gg, z + dz, Blocks.WATER);
					set(x, gg + 1, z + dz, Blocks.AIR);
				} else {
					set(x, gg, z + dz, random.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSS_BLOCK);
				}
			}
			// pedra da nascente
			if (d < CaveMountain.VOLCANO + 6) {
				for (int y = 1; y <= 4; y++) {
					set(x - 1, g + y, z, Blocks.MOSSY_COBBLESTONE);
				}
				set(x, g + 3, z, Blocks.WATER);
			}
			reserve(x, z, 3);
			lastX = x;
			lastZ = z;
		}

		pond(lastX - 8, lastZ, 10);
	}

	private void pond(int cx, int cz, int r) {
		int level = CaveMountain.height(cx - r, cz) + 1;

		for (int dx = -r - 2; dx <= r + 2; dx++) {
			for (int dz = -r - 2; dz <= r + 2; dz++) {
				double d = Math.hypot(dx, dz * 1.3);
				if (d > r + 2) {
					continue;
				}
				int x = cx + dx;
				int z = cz + dz;
				int g = CaveMountain.height(x, z);
				reserve(x, z, 1);
				for (int y = level + 1; y <= g + 6; y++) {
					set(x, y, z, Blocks.AIR);
				}
				if (d <= r) {
					int depth = d < r - 3 ? 3 : 1;
					for (int y = Math.min(g, level - depth); y < level - depth; y++) {
						set(x, y, z, Blocks.DIRT);
					}
					set(x, level - depth, z, random.nextInt(3) == 0 ? Blocks.CLAY : Blocks.GRAVEL);
					for (int y = level - depth + 1; y <= level; y++) {
						set(x, y, z, Blocks.WATER);
					}
					if (random.nextInt(14) == 0) {
						set(x, level + 1, z, Blocks.LILY_PAD);
					}
				} else {
					for (int y = Math.min(g, level - 3); y < level; y++) {
						set(x, y, z, Blocks.DIRT);
					}
					set(x, level, z, random.nextBoolean() ? Blocks.SAND : Blocks.GRASS_BLOCK);
					if (random.nextInt(9) == 0) {
						set(x, level + 1, z, Blocks.SHORT_GRASS);
					}
				}
			}
		}
		post(cx, cz - r - 1);
	}

	// ------------------------------------------------------------------ cabana do mineiro
	void cabin(int face) {
		int cx = 15;
		int cz = -face - 9;
		int floor = Math.max(1, CaveMountain.height(cx, cz));

		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				int x = cx + dx;
				int z = cz + dz;
				reserve(x, z, 2);
				int g = CaveMountain.height(x, z);
				for (int y = floor + 1; y <= Math.max(floor + 9, g + 2); y++) {
					set(x, y, z, Blocks.AIR);
				}
				for (int y = Math.max(g, floor - 8); y < floor; y++) {
					set(x, y, z, Blocks.COBBLESTONE);
				}
				set(x, floor, z, Math.abs(dx) <= 4 && Math.abs(dz) <= 3 ? Blocks.SPRUCE_PLANKS : Blocks.COARSE_DIRT);
			}
		}
		for (int dx = -4; dx <= 4; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				boolean wall = Math.abs(dx) == 4 || Math.abs(dz) == 3;
				boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 3;
				for (int y = 1; y <= 3 && wall; y++) {
					boolean window = y == 2 && !corner && (dz == 0 || Math.abs(dx) == 2);
					set(cx + dx, floor + y, cz + dz, corner ? Blocks.STRIPPED_SPRUCE_LOG
							: window ? Blocks.GLASS : Blocks.SPRUCE_PLANKS);
				}
				if (wall) {
					set(cx + dx, floor + 4, cz + dz, of(Blocks.SPRUCE_LOG).setValue(RotatedPillarBlock.AXIS,
							Math.abs(dz) == 3 ? Direction.Axis.X : Direction.Axis.Z));
				}
			}
		}
		// telhado de duas águas
		for (int k = 0; k <= 4; k++) {
			for (int dx = -5; dx <= 5; dx++) {
				if (k < 4) {
					set(cx + dx, floor + 4 + k, cz - 4 + k, of(Blocks.DARK_OAK_STAIRS).setValue(StairBlock.FACING, Direction.SOUTH));
					set(cx + dx, floor + 4 + k, cz + 4 - k, of(Blocks.DARK_OAK_STAIRS).setValue(StairBlock.FACING, Direction.NORTH));
				} else {
					set(cx + dx, floor + 8, cz, Blocks.DARK_OAK_SLAB);
				}
			}
			for (int dz = -3 + k; dz <= 3 - k && k < 4; dz++) {
				set(cx - 4, floor + 4 + k, cz + dz, Blocks.SPRUCE_PLANKS);
				set(cx + 4, floor + 4 + k, cz + dz, Blocks.SPRUCE_PLANKS);
			}
		}
		// porta virada para a entrada da caverna
		BlockState door = of(Blocks.SPRUCE_DOOR).setValue(DoorBlock.FACING, Direction.EAST);
		set(cx - 4, floor + 1, cz, door);
		set(cx - 4, floor + 2, cz, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		set(cx + 3, floor + 1, cz - 2, Blocks.CRAFTING_TABLE);
		set(cx + 2, floor + 1, cz - 2, Blocks.FURNACE);
		set(cx + 3, floor + 1, cz + 2, Blocks.CHEST);
		set(cx + 2, floor + 1, cz + 2, Blocks.BARREL);
		set(cx - 2, floor + 1, cz + 2, Blocks.HAY_BLOCK);
		set(cx, floor + 1, cz, Blocks.MOSS_CARPET);
		lantern(cx, floor + 3, cz - 2, false);
		set(cx, floor + 2, cz - 2, Blocks.SPRUCE_FENCE);
		set(cx, floor + 1, cz - 2, Blocks.SPRUCE_FENCE);
		// chaminé
		for (int y = 1; y <= 9; y++) {
			set(cx + 5, floor + y, cz + 1, Blocks.COBBLESTONE);
		}
		set(cx + 5, floor + 10, cz + 1, Blocks.CAMPFIRE);
		m.loot(cx + 3, floor + 1, cz + 2);
		m.loot(cx + 2, floor + 1, cz + 2);
		m.sign(cx - 6, floor + 1, cz + 2, Direction.WEST, "Abrigo do", "Mineiro", "Descanse antes", "de descer");
		post(cx - 6, cz - 3);
	}

	// ------------------------------------------------------------------ torre em ruínas
	void tower() {
		int cx = CaveMountain.CENTER_X - 70;
		int cz = CaveMountain.CENTER_Z - 56;
		int base = CaveMountain.height(cx, cz);

		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -6; dz <= 6; dz++) {
				double d = Math.hypot(dx, dz);
				if (d > 6) {
					continue;
				}
				reserve(cx + dx, cz + dz, 1);
				int g = CaveMountain.height(cx + dx, cz + dz);
				for (int y = base + 1; y <= g + 2; y++) {
					set(cx + dx, y, cz + dz, Blocks.AIR);
				}
				for (int y = Math.min(g, base - 6); y <= base; y++) {
					set(cx + dx, y, cz + dz, random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
				}
				boolean wall = d > 3.2 && d <= 4.3;
				int top = 6 + (int) (6 * Math.abs(Math.sin(Math.atan2(dz, dx) * 1.3))) + random.nextInt(2);
				for (int y = 1; y <= top && wall; y++) {
					if (random.nextInt(14) == 0 || (dx < 0 && Math.abs(dz) <= 1 && y <= 3)) {
						continue;
					}
					int k = random.nextInt(8);
					set(cx + dx, base + y, cz + dz, k < 4 ? Blocks.STONE_BRICKS : k < 6 ? Blocks.MOSSY_STONE_BRICKS
							: k < 7 ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE);
				}
				if (d <= 3.2 && random.nextInt(3) != 0) {
					set(cx + dx, base + 6, cz + dz, Blocks.SPRUCE_SLAB);
				}
				if (d > 4.5 && random.nextInt(7) == 0) {
					set(cx + dx, base + 1, cz + dz, Blocks.MOSSY_COBBLESTONE_SLAB);
				}
			}
		}
		set(cx + 2, base + 1, cz + 1, Blocks.CHEST);
		m.loot(cx + 2, base + 1, cz + 1);
		lantern(cx, base + 1, cz, false);
		m.sign(cx - 5, base + 1, cz + 2, Direction.WEST, "Daqui se via", "a forja acesa", "noite e dia", "");
	}

	// ------------------------------------------------------------------ entrada
	void gate(int face) {
		m.sign(5, Math.max(1, CaveMountain.height(5, -face - 2) + 1), -face - 2, Direction.NORTH, "CAVERNA DO",
				"FERREIRO", "Ele escuta", "cada passo");
		for (int z = -face - 2; z >= -face - 20; z -= 6) {
			post(-4, z);
			post(4, z);
		}
		reserve(0, -face - 10, 6);
	}

	// ------------------------------------------------------------------ boca verde da caverna
	/** Arco de pedra com musgo, folhas e cipós em volta da entrada, com um lago de vitórias-régias ao lado. */
	void greenMouth(int face) {
		int z = -face - 1;

		for (int x = -9; x <= 9; x++) {
			for (int y = 0; y <= 13; y++) {
				double d = Math.hypot(x, y * 0.85);
				if (d < 4.6 || d > 9.5) {
					continue;
				}
				for (int dz = 0; dz <= 1; dz++) {
					int k = random.nextInt(12);
					if (d < 6.6) {
						set(x, y, z + dz, k < 4 ? Blocks.MOSSY_COBBLESTONE : k < 7 ? Blocks.MOSSY_STONE_BRICKS
								: k < 9 ? Blocks.MOSS_BLOCK : k < 11 ? Blocks.STONE : Blocks.CRACKED_STONE_BRICKS);
					} else if (dz == 1 && k < 9) {
						set(x, y, z + dz, of(k < 6 ? Blocks.AZALEA_LEAVES : k < 8 ? Blocks.FLOWERING_AZALEA_LEAVES
								: Blocks.OAK_LEAVES).setValue(LeavesBlock.PERSISTENT, true));
					}
				}
			}
		}
		// cipós caindo do arco, na frente
		for (int x = -7; x <= 7; x++) {
			for (int y = 12; y >= 4; y--) {
				if (m.filled(x, y, z) && !m.filled(x, y, z - 1) && random.nextInt(3) == 0) {
					BlockState vine = of(Blocks.VINE).setValue(VineBlock.SOUTH, true);
					for (int k = 0; k <= random.nextInt(4) && !m.filled(x, y - k, z - 1) && y - k > 1; k++) {
						set(x, y - k, z - 1, vine);
					}
					break;
				}
			}
		}
		pond(-14, -face - 11, 6);
		for (int i = 0; i < 60; i++) {
			int x = -14 + random.nextInt(19) - 9;
			int pz = -face - 11 + random.nextInt(17) - 8;
			int g = CaveMountain.height(x, pz);
			if (Math.abs(x) > 5 && m.filled(x, g, pz)) {
				set(x, g + 1, pz, random.nextInt(4) == 0 ? Blocks.FLOWERING_AZALEA : random.nextInt(3) == 0 ? Blocks.AZALEA
						: Blocks.MOSS_CARPET);
			}
		}
	}

	// ------------------------------------------------------------------ árvores mortas, troncos e pedras
	void deadTree(int x, int z) {
		int g = CaveMountain.height(x, z);
		int h = 4 + random.nextInt(5);
		for (int y = 1; y <= h; y++) {
			set(x, g + y, z, Blocks.STRIPPED_DARK_OAK_LOG);
		}
		for (int i = 0; i < 3; i++) {
			Direction d = Direction.from2DDataValue(random.nextInt(4));
			int y = g + 2 + random.nextInt(h - 1);
			for (int k = 1; k <= 1 + random.nextInt(2); k++) {
				set(x + d.getStepX() * k, y + k / 2, z + d.getStepZ() * k,
						of(Blocks.STRIPPED_DARK_OAK_LOG).setValue(RotatedPillarBlock.AXIS, d.getAxis()));
			}
		}
	}

	void fallenLog(int x, int z) {
		boolean alongX = random.nextBoolean();
		int length = 4 + random.nextInt(4);
		Block log = random.nextBoolean() ? Blocks.OAK_LOG : Blocks.SPRUCE_LOG;
		for (int i = 0; i < length; i++) {
			int px = x + (alongX ? i : 0);
			int pz = z + (alongX ? 0 : i);
			int g = CaveMountain.height(px, pz);
			set(px, g + 1, pz, of(log).setValue(RotatedPillarBlock.AXIS, alongX ? Direction.Axis.X : Direction.Axis.Z));
			if (random.nextInt(4) == 0) {
				set(px, g + 2, pz, random.nextBoolean() ? Blocks.BROWN_MUSHROOM : Blocks.MOSS_CARPET);
			}
		}
		// toco ao lado
		set(x - 2, CaveMountain.height(x - 2, z) + 1, z, log);
	}

	void boulder(int x, int z) {
		int g = CaveMountain.height(x, z);
		double r = 1.4 + random.nextDouble() * 1.8;
		for (int dx = -3; dx <= 3; dx++) {
			for (int dy = -2; dy <= 3; dy++) {
				for (int dz = -3; dz <= 3; dz++) {
					if (Math.sqrt(dx * dx + dy * dy * 1.6 + dz * dz) <= r + random.nextDouble() * 0.4) {
						int k = random.nextInt(10);
						set(x + dx, g + 1 + dy, z + dz, k < 4 ? Blocks.STONE : k < 6 ? Blocks.ANDESITE
								: k < 8 ? Blocks.MOSSY_COBBLESTONE : k < 9 ? Blocks.MOSS_BLOCK : Blocks.COBBLESTONE);
					}
				}
			}
		}
	}

	// ------------------------------------------------------------------ árvores vivas
	private void leaves(int x, int y, int z, Block block) {
		if (!m.filled(x, y, z)) {
			set(x, y, z, of(block).setValue(LeavesBlock.PERSISTENT, true));
		}
	}

	private void ball(int x, int y, int z, int r, int up, Block block) {
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				for (int dy = -up; dy <= up; dy++) {
					double d = (dx * dx + dz * dz) / (double) (r * r) + (dy * dy) / (double) ((up + 0.4) * (up + 0.4));
					if (d <= 1.05 && (d < 0.75 || random.nextInt(3) != 0)) {
						leaves(x + dx, y + dy, z + dz, block);
					}
				}
			}
		}
	}

	/** @param kind 0 carvalho, 1 bétula, 2 pinheiro, 3 carvalho gigante, 4 carvalho escuro, 5 cerejeira, 6 arbusto */
	void tree(int x, int z, int kind) {
		int g = CaveMountain.height(x, z);
		set(x, g, z, Blocks.DIRT);

		if (kind == 6) {
			ball(x, g + 1, z, 2, 1, random.nextBoolean() ? Blocks.AZALEA_LEAVES : Blocks.FLOWERING_AZALEA_LEAVES);
			set(x, g + 1, z, Blocks.OAK_LOG);
			return;
		}
		if (kind == 2) {
			int h = 9 + random.nextInt(7);
			for (int y = 3; y <= h + 1; y++) {
				int r = y > h ? 0 : Math.min(4, 1 + (h - y) / 3 + ((h - y) % 2));
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						if (Math.abs(dx) + Math.abs(dz) <= r + (r > 2 ? 1 : 0)) {
							leaves(x + dx, g + y, z + dz, Blocks.SPRUCE_LEAVES);
						}
					}
				}
			}
			leaves(x, g + h + 2, z, Blocks.SPRUCE_LEAVES);
			for (int y = 1; y <= h; y++) {
				set(x, g + y, z, Blocks.SPRUCE_LOG);
			}
			return;
		}

		Block log = kind == 1 ? Blocks.BIRCH_LOG : kind == 4 ? Blocks.DARK_OAK_LOG : kind == 5 ? Blocks.CHERRY_LOG : Blocks.OAK_LOG;
		Block leaf = kind == 1 ? Blocks.BIRCH_LEAVES : kind == 4 ? Blocks.DARK_OAK_LEAVES
				: kind == 5 ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES;
		int h = kind == 3 ? 8 + random.nextInt(4) : 4 + random.nextInt(3);

		if (kind == 3 || kind == 5) {
			ball(x, g + h, z, 4, 3, leaf);
			for (int i = 0; i < 3; i++) {
				Direction d = Direction.from2DDataValue(random.nextInt(4));
				int y = g + h - 3 + random.nextInt(2);
				for (int k = 1; k <= 3; k++) {
					set(x + d.getStepX() * k, y + k / 2, z + d.getStepZ() * k,
							of(log).setValue(RotatedPillarBlock.AXIS, d.getAxis()));
				}
				ball(x + d.getStepX() * 4, y + 2, z + d.getStepZ() * 4, 2, 1, leaf);
			}
		} else if (kind == 4) {
			ball(x, g + h, z, 4, 2, leaf);
		} else {
			ball(x, g + h, z, 2 + random.nextInt(2), 2, leaf);
		}

		for (int y = 1; y <= h; y++) {
			set(x, g + y, z, log);
			if (kind == 4) {
				set(x + 1, g + y, z, log);
				set(x, g + y, z + 1, log);
				set(x + 1, g + y, z + 1, log);
			}
		}
		if (kind == 3) {
			for (Direction d : Direction.Plane.HORIZONTAL) {
				set(x + d.getStepX(), g + 1, z + d.getStepZ(), log);
			}
		}
	}

	/** Mato, flores e frutinhas em cima da grama. */
	void plant(int x, int top, int z) {
		int k = random.nextInt(1000);
		BlockState state = null;
		if (k < 90) {
			state = of(Blocks.SHORT_GRASS);
		} else if (k < 130) {
			state = of(Blocks.FERN);
		} else if (k < 175) {
			Block tall = k < 160 ? Blocks.TALL_GRASS : Blocks.LARGE_FERN;
			set(x, top + 1, z, tall);
			set(x, top + 2, z, of(tall).setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
			return;
		} else if (k < 215) {
			// canteiros: a mesma flor em manchas
			Block[] flowers = { Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.ALLIUM,
					Blocks.AZURE_BLUET };
			state = of(flowers[Math.floorMod((x / 9) * 7 + (z / 9) * 3, flowers.length)]);
		} else if (k < 220) {
			state = of(Blocks.SWEET_BERRY_BUSH).setValue(SweetBerryBushBlock.AGE, 3);
		} else if (k < 222) {
			state = of(Blocks.PUMPKIN);
		}
		if (state != null) {
			set(x, top + 1, z, state);
		}
	}
}
