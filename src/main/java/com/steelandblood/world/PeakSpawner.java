package com.steelandblood.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.LastAppleEntity;
import com.steelandblood.entity.ModEntities;

/** Esconde a Última Maçã no meio dos carvalhos dos Picos: uma por vez em volta de cada jogador. */
public final class PeakSpawner {
	private static final int EVERY = 100;
	/** Depois de vencer uma, a próxima demora. */
	public static final int REST = 3600;
	private static final double ALONE = 96;
	private static final List<BlockPos> OAKS = read();
	private static final Map<ServerLevel, Long> RESTS = new WeakHashMap<>();

	private PeakSpawner() {
	}

	private static List<BlockPos> read() {
		List<BlockPos> oaks = new ArrayList<>();

		try (BufferedReader in = new BufferedReader(new InputStreamReader(PeakSpawner.class.getResourceAsStream("/sab_mapa/bosques.txt"), StandardCharsets.UTF_8))) {
			for (String line = in.readLine(); line != null; line = in.readLine()) {
				String[] part = line.split(" ");
				oaks.add(new BlockPos(Integer.parseInt(part[0]), Integer.parseInt(part[1]), Integer.parseInt(part[2])));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return List.copyOf(oaks);
	}

	/** O pé de cada carvalho plantado no mapa. */
	public static List<BlockPos> oaks() {
		return OAKS;
	}

	public static void rest(ServerLevel level) {
		RESTS.put(level, level.getGameTime() + REST);
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % EVERY != 20 || level.getDifficulty() == Difficulty.PEACEFUL || level.getGameTime() < RESTS.getOrDefault(level, 0L)) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && PaintedMap.get().isPeaks(player.getBlockX(), player.getBlockZ())
					&& level.getEntities(ModEntities.LAST_APPLE, mob -> mob.distanceTo(player) < ALONE).isEmpty()) {
				hide(level, player);
			}
		}
	}

	private static void hide(ServerLevel level, ServerPlayer player) {
		List<BlockPos> close = OAKS.stream().filter(oak -> {
			double far = Math.sqrt(oak.distToCenterSqr(player.position()));
			return far > 30 && far < 80 && level.isPositionEntityTicking(oak);
		}).toList();

		if (close.isEmpty()) {
			return;
		}

		var random = level.getRandom();

		for (int attempt = 0; attempt < 12; attempt++) {
			BlockPos oak = close.get(random.nextInt(close.size()));
			int x = oak.getX() + random.nextInt(19) - 9;
			int z = oak.getZ() + random.nextInt(19) - 9;
			BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			int quarter = random.nextInt(4);

			if (Math.abs(pos.getY() - oak.getY()) > 4 || pos.distToCenterSqr(player.position()) < 24 * 24) {
				continue;
			}

			// a camada de neve conta como chão para o mapa de altura, e não para a árvore
			if (level.getBlockState(pos.below()).canBeReplaced()) {
				pos = pos.below();
			}

			if (OakShape.fits(level, pos, quarter)) {
				LastAppleEntity mob = ModEntities.LAST_APPLE.create(level, EntitySpawnReason.NATURAL);
				mob.snapTo(Vec3.atBottomCenterOf(pos), quarter * 90, 0);
				mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
				level.addFreshEntity(mob);
				return;
			}
		}
	}
}
