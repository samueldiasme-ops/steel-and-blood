package com.steelandblood.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.WalkingBedEntity;

/** O tapete da Cama Andante: o chefe no meio e a grade de berço que sobe em volta durante a luta. */
public final class BedArena {
	private static final int REACH = 24;
	private static final int HEIGHT = 6;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private BedArena() {
	}

	/** Protege a área e deita uma cama nova no meio do tapete. */
	public static void place(ServerLevel level, BlockPos anchor) {
		BossAreas.add(level, new BoundingBox(anchor.getX() - REACH, anchor.getY() - 4, anchor.getZ() - REACH,
				anchor.getX() + REACH, anchor.getY() + 26, anchor.getZ() + REACH));

		for (WalkingBedEntity old : level.getEntitiesOfClass(WalkingBedEntity.class, new AABB(anchor).inflate(48))) {
			old.discard();
		}

		lowerCrib(level, anchor);
		WalkingBedEntity boss = ModEntities.WALKING_BED.create(level, EntitySpawnReason.COMMAND);
		Vec3 home = Vec3.atBottomCenterOf(anchor);
		boss.setAnchor(anchor);
		boss.snapTo(home.x, home.y, home.z, 0, 0);
		boss.setYBodyRot(0);
		boss.setYHeadRot(0);
		level.addFreshEntity(boss);
	}

	/** Um bloco e meio de largura: com menos, sobram vãos na diagonal por onde o jogador passa. */
	private static boolean onRing(int dx, int dz) {
		double distance = Math.sqrt(dx * dx + dz * dz);
		return distance >= 22.5 && distance < 24;
	}

	private static boolean isPost(int dx, int dz) {
		return Math.floorMod(dx + dz * 2, 5) == 0;
	}

	private static BlockState crib(int dx, int dz, int y) {
		if (y == HEIGHT - 1 || isPost(dx, dz)) {
			return Blocks.STRIPPED_BIRCH_WOOD.defaultBlockState();
		}

		return Blocks.BIRCH_FENCE.defaultBlockState()
				.setValue(FenceBlock.NORTH, onRing(dx, dz - 1)).setValue(FenceBlock.SOUTH, onRing(dx, dz + 1))
				.setValue(FenceBlock.WEST, onRing(dx - 1, dz)).setValue(FenceBlock.EAST, onRing(dx + 1, dz));
	}

	public static void raiseCrib(ServerLevel level, BlockPos anchor) {
		fill(level, anchor, true);
	}

	public static void lowerCrib(ServerLevel level, BlockPos anchor) {
		// enquanto ninguém tocou a canção da torre, o berço continua fechado
		if (ToyTower.isShut(level, anchor)) {
			return;
		}

		fill(level, anchor, false);
	}

	private static void fill(ServerLevel level, BlockPos anchor, boolean up) {
		// solto num campo (pelos testes ou por comando), o chefe não mexe em blocos
		if (!BossAreas.contains(level, anchor)) {
			return;
		}

		boolean changed = false;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int dx = -REACH; dx <= REACH; dx++) {
			for (int dz = -REACH; dz <= REACH; dz++) {
				if (!onRing(dx, dz)) {
					continue;
				}

				for (int y = 0; y < HEIGHT; y++) {
					pos.setWithOffset(anchor, dx, y, dz);
					BlockState now = level.getBlockState(pos);
					BlockState bar = crib(dx, dz, y);

					if (up ? now.isAir() : now.is(bar.getBlock())) {
						level.setBlock(pos, up ? bar : Blocks.AIR.defaultBlockState(), FLAGS);
						changed = true;
					}
				}

				if (changed && (dx + dz) % 4 == 0) {
					level.sendParticles(ParticleTypes.POOF, anchor.getX() + dx + 0.5, anchor.getY() + 1, anchor.getZ() + dz + 0.5, 2,
							0.2, 1.2, 0.2, 0.02);
				}
			}
		}

		if (changed) {
			level.playSound(null, anchor, up ? SoundEvents.WOODEN_DOOR_CLOSE : SoundEvents.WOODEN_DOOR_OPEN,
					SoundSource.BLOCKS, 3.0F, 0.6F);
		}
	}

	/** A cerca afunda no chão, uma fileira de cada vez. Devolve se já sumiu. */
	static boolean sink(ServerLevel level, BlockPos anchor, int step) {
		if (step >= HEIGHT) {
			return true;
		}

		int left = HEIGHT - 1 - step;

		for (int dx = -REACH; dx <= REACH; dx++) {
			for (int dz = -REACH; dz <= REACH; dz++) {
				if (!onRing(dx, dz)) {
					continue;
				}

				for (int y = 0; y < HEIGHT; y++) {
					BlockPos pos = anchor.offset(dx, y, dz);
					BlockState now = level.getBlockState(pos);

					if (now.isAir() || now.is(Blocks.STRIPPED_BIRCH_WOOD) || now.is(Blocks.BIRCH_FENCE)) {
						level.setBlock(pos, y < left ? crib(dx, dz, y + step + 1) : Blocks.AIR.defaultBlockState(), FLAGS);
					}
				}

				if ((dx + dz) % 3 == 0) {
					level.sendParticles(ParticleTypes.POOF, anchor.getX() + dx + 0.5, anchor.getY() + 0.2, anchor.getZ() + dz + 0.5, 1, 0.2, 0.1, 0.2, 0.02);
				}
			}
		}

		return step == HEIGHT - 1;
	}

	/** Usado para conferir se a grade está de pé. */
	public static boolean isCribUp(ServerLevel level, BlockPos anchor) {
		return level.getBlockState(anchor.relative(Direction.NORTH, 23).above(HEIGHT - 1)).is(Blocks.STRIPPED_BIRCH_WOOD);
	}
}
