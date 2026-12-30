package com.steelandblood.world;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.OctopusEntity;
import com.steelandblood.entity.PlankEntity;

/** A banheira de pedra do Polvo do Ralo: três blocos de água, o ralo no meio e uma entrada que se fecha. */
public final class DrainArena {
	private static final int REACH = 28;
	private static final double WALL = 24;
	private static final double RIM = 5.95;
	private static final int DEPTH = 3;
	/** Direção da entrada, vista do ralo (a mesma do desenho do mapa). */
	private static final double GATE_X = -0.24988;
	private static final double GATE_Z = 0.96828;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private DrainArena() {
	}

	private static final ResourceKey<Biome> LAKE = ResourceKey.create(Registries.BIOME, SteelAndBlood.id("lago"));
	private static final ResourceKey<Biome> VENOM = ResourceKey.create(Registries.BIOME, SteelAndBlood.id("lago_envenenado"));

	/** Pinta a água da banheira de roxo (envenenada) ou devolve a cor do lago, trocando o bioma só ali dentro. */
	public static void taint(ServerLevel level, BlockPos anchor, boolean venom) {
		if (!BossAreas.contains(level, anchor)) {
			return;
		}

		var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
		Holder<Biome> old = biomes.getOrThrow(venom ? LAKE : VENOM);
		Holder<Biome> fresh = biomes.getOrThrow(venom ? VENOM : LAKE);
		List<ChunkAccess> changed = new ArrayList<>();

		for (int cx = anchor.getX() - 25 >> 4; cx <= anchor.getX() + 25 >> 4; cx++) {
			for (int cz = anchor.getZ() - 25 >> 4; cz <= anchor.getZ() + 25 >> 4; cz++) {
				ChunkAccess chunk = level.getChunkSource().getChunkNow(cx, cz);

				if (chunk == null) {
					continue;
				}

				boolean[] found = { false };
				chunk.fillBiomes((x, y, z) -> {
					Holder<Biome> biome = chunk.getBiome(x, y, z);

					// quarto do chunk (0 a 3), venha a posição do mundo ou só do chunk
					double bx = chunk.getPos().getMinBlockX() + (x & 3) * 4 + 2 - anchor.getX();
					double bz = chunk.getPos().getMinBlockZ() + (z & 3) * 4 + 2 - anchor.getZ();

					if (!biome.is(old) || Math.hypot(bx, bz) > WALL + 1.5) {
						return biome;
					}

					found[0] = true;
					return fresh;
				});

				if (found[0]) {
					chunk.markUnsaved();
					changed.add(chunk);
				}
			}
		}

		if (!changed.isEmpty()) {
			level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
		}
	}

	/** Protege a área e põe o Polvo embaixo da tampa, com as tábuas boiando em volta. */
	public static void place(ServerLevel level, BlockPos anchor) {
		BossAreas.add(level, new BoundingBox(anchor.getX() - REACH, anchor.getY() - 14, anchor.getZ() - REACH,
				anchor.getX() + REACH, anchor.getY() + 26, anchor.getZ() + REACH));
		AABB area = new AABB(anchor).inflate(40);
		level.getEntitiesOfClass(OctopusEntity.class, area).forEach(Entity::discard);
		level.getEntitiesOfClass(PlankEntity.class, area).forEach(Entity::discard);
		openGate(level, anchor);
		taint(level, anchor, false);
		OctopusEntity boss = ModEntities.OCTOPUS.create(level, EntitySpawnReason.COMMAND);
		Vec3 home = Vec3.atBottomCenterOf(anchor);
		boss.setAnchor(anchor);
		boss.snapTo(home.x, home.y, home.z, 0, 0);
		boss.setYBodyRot(0);
		boss.setYHeadRot(0);
		level.addFreshEntity(boss);

		for (int i = 0; i < PlankEntity.COUNT; i++) {
			PlankEntity plank = ModEntities.PLANK.create(level, EntitySpawnReason.COMMAND);
			plank.moor(anchor, i);
			level.addFreshEntity(plank);
		}
	}

	private static boolean onGate(int dx, int dz) {
		double distance = Math.sqrt(dx * dx + dz * dz);
		double along = dx * GATE_X + dz * GATE_Z;
		double side = Math.abs(dx * GATE_Z - dz * GATE_X);
		return distance >= WALL && distance < 26.4 && along > 0 && side <= 2.6;
	}

	private static void gate(ServerLevel level, BlockPos anchor, boolean closed) {
		// solto num campo (pelos testes ou por comando), o chefe não mexe em blocos
		if (!BossAreas.contains(level, anchor)) {
			return;
		}

		boolean changed = false;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockState bars = Blocks.DARK_PRISMARINE.defaultBlockState();

		for (int dx = -REACH; dx <= REACH; dx++) {
			for (int dz = -REACH; dz <= REACH; dz++) {
				if (!onGate(dx, dz)) {
					continue;
				}

				for (int y = 2; y <= 4; y++) {
					pos.setWithOffset(anchor, dx, y, dz);
					BlockState now = level.getBlockState(pos);

					if (closed ? now.isAir() : now.is(Blocks.DARK_PRISMARINE)) {
						level.setBlock(pos, closed ? bars : Blocks.AIR.defaultBlockState(), FLAGS);
						changed = true;
					}
				}
			}
		}

		if (changed) {
			level.playSound(null, anchor, closed ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN,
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
		return level.getBlockState(anchor.offset((int) Math.round(GATE_X * 25), 3, (int) Math.round(GATE_Z * 25)))
				.is(Blocks.DARK_PRISMARINE);
	}

	/** Troca, numa camada, os blocos entre duas distâncias do ralo. */
	private static void ring(ServerLevel level, BlockPos anchor, int layer, double from, double to, BlockState out, BlockState in) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int dx = -24; dx <= 24; dx++) {
			for (int dz = -24; dz <= 24; dz++) {
				double distance = Math.sqrt(dx * dx + dz * dz);

				if (distance < RIM || distance >= WALL || distance < from || distance >= to) {
					continue;
				}

				pos.setWithOffset(anchor, dx, -1 - layer, dz);

				if (level.getBlockState(pos).is(out.getBlock())) {
					level.setBlock(pos, in, FLAGS);
				}
			}
		}
	}

	/** A água desce pelo ralo: some da beirada para o meio, uma camada depois da outra. */
	public static void drain(ServerLevel level, BlockPos anchor, int tick, int perLayer) {
		if (tick < 0 || tick >= perLayer * DEPTH || !BossAreas.contains(level, anchor)) {
			return;
		}

		double step = WALL / perLayer;
		double edge = WALL - tick % perLayer * step;
		ring(level, anchor, tick / perLayer, edge - step, edge, Blocks.WATER.defaultBlockState(), Blocks.AIR.defaultBlockState());
	}

	/** Com o ralo tampado, a água volta de baixo para cima. */
	public static void refill(ServerLevel level, BlockPos anchor, int tick, int perLayer) {
		if (tick < 0 || !BossAreas.contains(level, anchor)) {
			return;
		}

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState water = Blocks.WATER.defaultBlockState();

		if (tick >= perLayer * DEPTH) {
			if (tick == perLayer * DEPTH || tick == 99) {
				for (int layer = 0; layer < DEPTH; layer++) {
					ring(level, anchor, layer, 0, WALL, air, water);
				}
			}

			return;
		}

		double step = WALL / perLayer;
		double edge = tick % perLayer * step;
		ring(level, anchor, DEPTH - 1 - tick / perLayer, edge, edge + step, air, water);
	}

	/** Depois da luta, a tampa fica no ralo para sempre. */
	/** Tira a tampa de blocos para o Polvo voltar. */
	static void unplug(ServerLevel level, BlockPos anchor) {
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				for (int dy = -1; dy <= 2; dy++) {
					BlockPos at = anchor.offset(dx, dy, dz);
					BlockState now = level.getBlockState(at);

					if (now.is(Blocks.POLISHED_BLACKSTONE) || now.is(Blocks.POLISHED_BLACKSTONE_SLAB)
							|| now.is(Blocks.POLISHED_BLACKSTONE_WALL)) {
						level.setBlock(at, Blocks.AIR.defaultBlockState(), FLAGS);
					}
				}
			}
		}
	}

	public static void plug(ServerLevel level, BlockPos anchor) {
		if (!BossAreas.contains(level, anchor)) {
			return;
		}

		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				double distance = Math.sqrt(dx * dx + dz * dz);

				if (distance < RIM) {
					BlockPos at = anchor.offset(dx, -1, dz);

					if (level.getBlockState(at).isAir()) {
						level.setBlock(at, Blocks.POLISHED_BLACKSTONE.defaultBlockState(), FLAGS);
					}

					if (distance < 3.6) {
						level.setBlock(at.above(), Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState(), FLAGS);
					}
				}
			}
		}

		level.setBlock(anchor, Blocks.POLISHED_BLACKSTONE.defaultBlockState(), FLAGS);
		level.setBlock(anchor.above(), Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState(), FLAGS);
	}
}
