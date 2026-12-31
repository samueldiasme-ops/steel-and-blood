package com.steelandblood.world;

import net.minecraft.core.BlockPos;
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

import com.steelandblood.entity.BeachBallEntity;
import com.steelandblood.entity.CastleEntity;
import com.steelandblood.entity.CastlePropEntity;
import com.steelandblood.entity.HenchmanEntity;
import com.steelandblood.entity.ModEntities;

/** A arena do Castelo Esquecido: 80 blocos de areia dentro de um muro, com a porta do lado do Templo da Luz. */
public final class CastleArena {
	private static final int REACH = 46;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private CastleArena() {
	}

	/** Protege a área e põe o castelinho no meio. */
	public static void place(ServerLevel level, BlockPos anchor) {
		BossAreas.add(level, new BoundingBox(anchor.getX() - REACH, anchor.getY() - 10, anchor.getZ() - REACH,
				anchor.getX() + REACH, anchor.getY() + 44, anchor.getZ() + REACH));
		AABB area = new AABB(anchor).inflate(50);
		level.getEntitiesOfClass(CastleEntity.class, area).forEach(Entity::discard);
		level.getEntitiesOfClass(HenchmanEntity.class, area).forEach(Entity::discard);
		level.getEntitiesOfClass(BeachBallEntity.class, area).forEach(Entity::discard);
		level.getEntitiesOfClass(CastlePropEntity.class, area).forEach(Entity::discard);
		wall(level, anchor, false);
		openGate(level, anchor);
		CastleEntity boss = ModEntities.CASTLE.create(level, EntitySpawnReason.COMMAND);
		Vec3 home = Vec3.atBottomCenterOf(anchor);
		boss.setAnchor(anchor);
		boss.snapTo(home.x, home.y, home.z, -90, 0);
		boss.setYBodyRot(-90);
		boss.setYHeadRot(-90);
		level.addFreshEntity(boss);
	}

	private static void gate(ServerLevel level, BlockPos anchor, boolean closed) {
		// solto num campo (pelos testes ou por comando), o chefe não mexe em blocos
		if (!BossAreas.contains(level, anchor)) {
			return;
		}

		boolean changed = false;
		BlockState bars = Blocks.CUT_SANDSTONE.defaultBlockState();

		for (int x = 40; x <= 41; x++) {
			for (int z = 11; z <= 15; z++) {
				for (int y = 0; y < 7; y++) {
					BlockPos pos = anchor.offset(x, y, z);
					BlockState now = level.getBlockState(pos);

					if (closed ? now.isAir() : now == bars) {
						level.setBlock(pos, closed ? bars : Blocks.AIR.defaultBlockState(), FLAGS);
						changed = true;
					}
				}
			}
		}

		if (changed) {
			level.playSound(null, anchor.offset(40, 2, 13), closed ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN,
					SoundSource.BLOCKS, 3.0F, 0.6F);
		}
	}

	public static void closeGate(ServerLevel level, BlockPos anchor) {
		gate(level, anchor, true);
	}

	public static void openGate(ServerLevel level, BlockPos anchor) {
		gate(level, anchor, false);
	}

	public static boolean isGateClosed(ServerLevel level, BlockPos anchor) {
		return level.getBlockState(anchor.offset(40, 2, 13)).is(Blocks.CUT_SANDSTONE);
	}

	/** Corpo da fortaleza: barreiras no contorno dela, para ninguém entrar no desenho. */
	public static void wall(ServerLevel level, BlockPos anchor, boolean up) {
		if (!BossAreas.contains(level, anchor)) {
			return;
		}

		for (int f = -9; f <= 5; f++) {
			for (int side = -15; side <= 15; side++) {
				if (f != 5 && Math.abs(side) != 15) {
					continue;
				}

				for (int y = 0; y < 9; y++) {
					BlockPos pos = anchor.offset((int) CastleEntity.FORT_X + f, y, side);
					BlockState now = level.getBlockState(pos);

					if (up ? now.isAir() : now.is(Blocks.BARRIER)) {
						level.setBlock(pos, (up ? Blocks.BARRIER : Blocks.AIR).defaultBlockState(), FLAGS);
					}
				}
			}
		}
	}
}
