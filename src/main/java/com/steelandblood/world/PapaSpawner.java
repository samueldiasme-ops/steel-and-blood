package com.steelandblood.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.PapaSonhosEntity;

/** Mantém alguns Papa-Sonhos rondando quem anda pela Noite sem Fim. */
final class PapaSpawner {
	private static final int EVERY = 160;
	private static final int LIMIT = 5;

	private PapaSpawner() {
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % EVERY != 0 || level.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || EndlessNight.night(player.position()) < 0.9F
					|| level.getEntities(ModEntities.PAPA_SONHOS, papa -> papa.distanceTo(player) < 72).size() >= LIMIT) {
				continue;
			}

			for (int attempt = 0; attempt < 10; attempt++) {
				if (trySpawn(level, player)) {
					break;
				}
			}
		}
	}

	private static boolean trySpawn(ServerLevel level, ServerPlayer player) {
		var random = level.getRandom();
		double angle = random.nextDouble() * Math.PI * 2;
		double distance = 22 + random.nextDouble() * 20;
		int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
		int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);

		if (!level.hasChunk(x >> 4, z >> 4) || !PaintedMap.get().isEndlessNight(x, z)) {
			return false;
		}

		BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);

		if (Math.abs(pos.getY() - player.getY()) > 7 || BossAreas.contains(level, pos)
				|| !level.getFluidState(pos.below()).isEmpty()) {
			return false;
		}

		PapaSonhosEntity papa = ModEntities.PAPA_SONHOS.create(level, EntitySpawnReason.NATURAL);
		Vec3 at = Vec3.atBottomCenterOf(pos);
		papa.snapTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);

		if (!level.noCollision(papa)) {
			return false;
		}

		papa.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
		return level.addFreshEntity(papa);
	}
}
