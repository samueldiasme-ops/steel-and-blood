package com.steelandblood.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.ModEntities;

/** Mantém Guardas-Chuvas-Vivas e Marujos da Garrafa em volta de quem anda pelo Lago Fundo. */
final class LakeSpawner {
	private static final int EVERY = 160;

	private LakeSpawner() {
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % EVERY != 40 || level.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || !PaintedMap.get().isLake(player.getBlockX(), player.getBlockZ())) {
				continue;
			}

			fill(level, player, ModEntities.UMBRELLA, 3, false);
			fill(level, player, ModEntities.SAILOR, 4, true);
		}
	}

	private static void fill(ServerLevel level, ServerPlayer player, EntityType<? extends Mob> type, int limit, boolean beach) {
		if (level.getEntities(type, mob -> mob.distanceTo(player) < 72).size() >= limit) {
			return;
		}

		for (int attempt = 0; attempt < 16; attempt++) {
			if (trySpawn(level, player, type, beach)) {
				return;
			}
		}
	}

	private static boolean trySpawn(ServerLevel level, ServerPlayer player, EntityType<? extends Mob> type, boolean beach) {
		var random = level.getRandom();
		double angle = random.nextDouble() * Math.PI * 2;
		double distance = 20 + random.nextDouble() * 24;
		int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
		int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);

		if (!level.hasChunk(x >> 4, z >> 4) || !PaintedMap.get().isLake(x, z)) {
			return false;
		}

		BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
		BlockState ground = level.getBlockState(pos.below());

		if (Math.abs(pos.getY() - player.getY()) > 10 || BossAreas.contains(level, pos)
				|| beach && !ground.is(BlockTags.SAND) && !ground.is(Blocks.GRAVEL)) {
			return false;
		}

		Mob mob = type.create(level, EntitySpawnReason.NATURAL);
		Vec3 at = Vec3.atBottomCenterOf(beach ? pos : pos.above(2));
		mob.snapTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);

		if (!level.noCollision(mob)) {
			return false;
		}

		mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
		return level.addFreshEntity(mob);
	}
}
