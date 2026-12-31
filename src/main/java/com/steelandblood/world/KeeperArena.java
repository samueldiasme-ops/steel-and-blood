package com.steelandblood.world;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.KeeperEntity;
import com.steelandblood.entity.ModEntities;

/** O espaço do Faroleiro: sete pedras de esconderijo em volta dele, que ele quebra e a maré repõe. */
public final class KeeperArena {
	public static final int ROCKS = 7;
	private static final int[] ANGLES = { 38, 88, 140, 192, 240, 290, 342 };
	private static final double RADIUS = 7.75;
	private static final int REACH = 17;
	/** Altura das pedras: a luz vem de mais alto, então elas também cresceram. */
	private static final int HIGH = 4;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private KeeperArena() {
	}

	public static void place(ServerLevel level, BlockPos anchor) {
		BossAreas.add(level, new BoundingBox(anchor.getX() - REACH, anchor.getY() - 4, anchor.getZ() - REACH,
				anchor.getX() + REACH, anchor.getY() + 20, anchor.getZ() + REACH));
		level.getEntitiesOfClass(KeeperEntity.class, new AABB(anchor).inflate(30)).forEach(Entity::discard);
		restore(level, anchor);
		light(level, false);
		KeeperEntity keeper = ModEntities.KEEPER.create(level, EntitySpawnReason.COMMAND);
		Vec3 home = Vec3.atBottomCenterOf(anchor);
		keeper.setAnchor(anchor);
		keeper.snapTo(home.x, home.y, home.z, 0, 0);
		level.addFreshEntity(keeper);
	}

	/** O farol da ilha: apagado enquanto o James vaga, aceso quando ele descansa. */
	public static void light(ServerLevel level, boolean on) {
		BlockState lamp = on ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.REDSTONE_LAMP.defaultBlockState();
		boolean changed = false;

		if (level.dimension() != PaintedKingdom.LEVEL) {
			return;
		}

		for (BlockPos pos : BlockPos.betweenClosed(661, 108, 124, 676, 110, 139)) {
			if (level.isLoaded(pos) && level.getBlockState(pos).is(on ? Blocks.REDSTONE_LAMP : Blocks.SEA_LANTERN)) {
				level.setBlock(pos, lamp, FLAGS);
				changed = true;
			}
		}

		if (changed && on) {
			level.playSound(null, 668, 109, 132, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 6.0F, 0.8F);
			level.sendParticles(ParticleTypes.END_ROD, 668.5, 109.5, 132.5, 120, 3, 1.5, 3, 0.15);
		}
	}

	/** Meio da pedra, no chão. */
	public static Vec3 center(BlockPos anchor, int rock) {
		double angle = Math.toRadians(ANGLES[rock]);
		BlockPos corner = BlockPos.containing(anchor.getX() + 0.5 + Math.sin(angle) * RADIUS, anchor.getY(),
				anchor.getZ() + 0.5 + Math.cos(angle) * RADIUS);
		return new Vec3(corner.getX(), corner.getY(), corner.getZ());
	}

	private static List<BlockPos> blocks(BlockPos anchor, int rock) {
		BlockPos corner = BlockPos.containing(center(anchor, rock));
		List<BlockPos> list = new ArrayList<>();

		for (int y = 0; y < HIGH; y++) {
			for (int x = -1; x <= 0; x++) {
				for (int z = -1; z <= 0; z++) {
					// no alto, um canto lascado em algumas delas
					if (y < HIGH - 1 || rock % 2 == 0 || x + z != -2) {
						list.add(corner.offset(x, y, z));
					}
				}
			}
		}

		list.add(corner.offset(rock % 2 == 0 ? 1 : -2, 0, -(rock % 2)));
		return list;
	}

	private static BlockState stone(BlockPos pos) {
		return switch (Math.floorMod(pos.getX() * 7 + pos.getY() * 5 + pos.getZ() * 3, 5)) {
			case 0 -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
			case 1 -> Blocks.ANDESITE.defaultBlockState();
			case 2 -> Blocks.COBBLESTONE.defaultBlockState();
			default -> Blocks.STONE.defaultBlockState();
		};
	}

	public static boolean stands(ServerLevel level, BlockPos anchor, int rock) {
		return !level.getBlockState(blocks(anchor, rock).get(0)).isAir();
	}

	public static int standing(ServerLevel level, BlockPos anchor) {
		int count = 0;

		for (int i = 0; i < ROCKS; i++) {
			count += stands(level, anchor, i) ? 1 : 0;
		}

		return count;
	}

	/** Qual pedra de pé ocupa este bloco; -1 se nenhuma. */
	public static int rockAt(ServerLevel level, BlockPos anchor, BlockPos pos) {
		for (int i = 0; i < ROCKS; i++) {
			if (blocks(anchor, i).contains(pos) && stands(level, anchor, i)) {
				return i;
			}
		}

		return -1;
	}

	/** Pedra de pé mais perto deste ponto, até a distância dada; -1 se nenhuma. */
	public static int near(ServerLevel level, BlockPos anchor, Vec3 at, double distance) {
		int best = -1;

		for (int i = 0; i < ROCKS; i++) {
			double d = center(anchor, i).subtract(at).horizontalDistance();

			if (d < distance && stands(level, anchor, i)) {
				best = i;
				distance = d;
			}
		}

		return best;
	}

	/** Mostra as rachaduras: de 0 (inteira) a 1 (quase quebrando). */
	public static void crack(ServerLevel level, BlockPos anchor, int rock, float damage) {
		int stage = damage <= 0 ? -1 : Math.min(9, (int) (damage * 10));
		int id = 0x5AB000 + rock * 32;

		for (BlockPos pos : blocks(anchor, rock)) {
			level.destroyBlockProgress(id++, pos, stage);
		}
	}

	public static void shatter(ServerLevel level, BlockPos anchor, int rock) {
		crack(level, anchor, rock, 0);

		for (BlockPos pos : blocks(anchor, rock)) {
			BlockState state = level.getBlockState(pos);

			if (!state.isAir()) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5,
						pos.getZ() + 0.5, 22, 0.4, 0.4, 0.4, 0.25);
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
			}
		}

		Vec3 center = center(anchor, rock);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, center.x, center.y + 1, center.z, 14, 0.8, 0.8, 0.8, 0.02);
		level.playSound(null, center.x, center.y, center.z, ModEntities.KEEPER_ROCK, SoundSource.HOSTILE, 2.4F, 1.0F);
	}

	/** A maré traz a pedra de volta, se não houver ninguém no lugar. */
	public static boolean raise(ServerLevel level, BlockPos anchor, int rock, boolean show) {
		Vec3 center = center(anchor, rock);

		if (stands(level, anchor, rock) || !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
				new AABB(center, center).inflate(1.8, HIGH, 1.8)).isEmpty()) {
			return false;
		}

		for (BlockPos pos : blocks(anchor, rock)) {
			level.setBlock(pos, stone(pos), FLAGS);
		}

		if (show) {
			level.sendParticles(ParticleTypes.SPLASH, center.x, center.y + 0.4, center.z, 120, 1.4, 0.4, 1.4, 0.3);
			level.sendParticles(ParticleTypes.FALLING_WATER, center.x, center.y + HIGH - 0.4, center.z, 40, 0.9, 0.5, 0.9, 0);
			level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 1.6F, 0.7F);
		}

		return true;
	}

	public static void restore(ServerLevel level, BlockPos anchor) {
		if (!BossAreas.contains(level, anchor)) {
			return;
		}

		for (int i = 0; i < ROCKS; i++) {
			raise(level, anchor, i, false);
		}
	}
}
