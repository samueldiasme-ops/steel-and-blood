package com.steelandblood.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import com.steelandblood.entity.LightTempleEntity;
import com.steelandblood.entity.ModEntities;

/** O Templo da Luz, no caminho do Castelo Esquecido: monta os pedestais do tabuleiro sorteado e abre a porta no fim. */
public final class LightTemple {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	private static final Block[] BASES = { net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("orange_concrete")), net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("cyan_concrete")), net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("purple_concrete")) };
	private static final int DOOR_HEIGHT = 7;

	private LightTemple() {
	}

	public static void initialize() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player.isSpectator() || level.dimension() != PaintedKingdom.LEVEL && !level.isClientSide()
					&& at(level, hit.getBlockPos()) == null) {
				return InteractionResult.PASS;
			}

			LightTempleEntity temple = at(level, hit.getBlockPos());
			int mirror = temple == null ? -1 : temple.mirrorAt(hit.getBlockPos());

			if (mirror < 0) {
				return InteractionResult.PASS;
			}

			if (hand == InteractionHand.MAIN_HAND && level instanceof ServerLevel server) {
				temple.push(server, mirror);
			}

			return InteractionResult.SUCCESS;
		});
	}

	private static LightTempleEntity at(Level level, BlockPos pos) {
		int size = LightPuzzle.SIDE * LightPuzzle.CELL;
		return level.getEntitiesOfClass(LightTempleEntity.class, new AABB(pos).inflate(size, 6, size),
				temple -> temple.mirrorAt(pos) >= 0).stream().findFirst().orElse(null);
	}

	/** Meio da porta. */
	public static Vec3 door(BlockPos origin) {
		return new Vec3(origin.getX() - 3, origin.getY(), origin.getZ() + 2.5);
	}

	/** Monta o tabuleiro deste mundo. */
	public static LightTempleEntity place(ServerLevel level, BlockPos origin, int variant) {
		int size = LightPuzzle.SIDE * LightPuzzle.CELL;
		BossAreas.add(level, new BoundingBox(origin.getX() - 6, origin.getY() - 10, origin.getZ() - 6, origin.getX() + size + 5,
				origin.getY() + 40, origin.getZ() + size + 5));
		level.getEntitiesOfClass(LightTempleEntity.class, new AABB(origin).inflate(12)).forEach(Entity::discard);
		LightPuzzle puzzle = LightPuzzle.of(variant);
		BlockState air = Blocks.AIR.defaultBlockState();

		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				for (int y = 0; y < 9; y++) {
					set(level, origin, x, y, z, air);
				}
			}
		}

		for (int i = 0; i < puzzle.mirrors.length; i++) {
			int group = puzzle.group(i);
			pedestal(level, origin, puzzle.mirrors[i], group < 0 ? Blocks.SMOOTH_SANDSTONE : BASES[group]);
		}

		for (LightPuzzle.Spot spot : puzzle.splitters) {
			pedestal(level, origin, spot, Blocks.QUARTZ_BLOCK);
		}

		for (LightPuzzle.Spot spot : puzzle.glasses) {
			pedestal(level, origin, spot, Blocks.CUT_SANDSTONE);
		}

		for (LightPuzzle.Spot spot : puzzle.pillars) {
			int height = 4 + Math.floorMod(spot.x() * 7 + spot.z() * 13, 4);

			for (int y = 0; y < height; y++) {
				block(level, origin, spot, y, y == height - 1 ? Blocks.QUARTZ_BLOCK.defaultBlockState()
						: y % 3 == 2 ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.CUT_SANDSTONE.defaultBlockState());
			}
		}

		// a torre por onde o sol entra
		for (int z = 0; z < 4; z++) {
			for (int y = 0; y < 9; y++) {
				boolean lens = (z == 1 || z == 2) && (y == 1 || y == 2);

				for (int x = 0; x < 2; x++) {
					set(level, origin, size + 1 + x, y, puzzle.source * 4 + z, lens ? Blocks.OCHRE_FROGLIGHT.defaultBlockState()
							: (z + y) % 3 == 0 ? Blocks.CUT_SANDSTONE.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState());
				}
			}
		}

		for (int z = 0; z < 5; z++) {
			for (int y = 0; y < DOOR_HEIGHT; y++) {
				for (int x = -4; x <= -3; x++) {
					set(level, origin, x, y, z, (y + z) % 2 == 0 ? Blocks.CHISELED_SANDSTONE.defaultBlockState()
							: Blocks.CUT_SANDSTONE.defaultBlockState());
				}
			}
		}

		LightTempleEntity temple = ModEntities.LIGHT_TEMPLE.create(level, EntitySpawnReason.COMMAND);
		temple.setup(variant);
		temple.snapTo(origin.getX(), origin.getY(), origin.getZ(), 0, 0);
		level.addFreshEntity(temple);
		return temple;
	}

	private static void set(ServerLevel level, BlockPos origin, int x, int y, int z, BlockState state) {
		BlockPos pos = origin.offset(x, y, z);

		if (level.getBlockState(pos) != state) {
			level.setBlock(pos, state, FLAGS);
		}
	}

	private static void block(ServerLevel level, BlockPos origin, LightPuzzle.Spot spot, int y, BlockState state) {
		for (int i = 0; i < 4; i++) {
			set(level, origin, spot.x() * 4 + 1 + i % 2, y, spot.z() * 4 + 1 + i / 2, state);
		}
	}

	/** Base de um bloco de altura; o que fica em cima é desenhado, e barreiras dão corpo a ele. */
	private static void pedestal(ServerLevel level, BlockPos origin, LightPuzzle.Spot spot, Block base) {
		block(level, origin, spot, 0, base.defaultBlockState());
		block(level, origin, spot, 1, Blocks.BARRIER.defaultBlockState());
		block(level, origin, spot, 2, Blocks.BARRIER.defaultBlockState());
	}

	/** A porta some de cima para baixo. */
	public static void open(ServerLevel level, BlockPos origin, int tick) {
		if (tick < 0 || tick % 5 != 0 || tick / 5 >= DOOR_HEIGHT) {
			return;
		}

		int y = DOOR_HEIGHT - 1 - tick / 5;

		for (int z = 0; z < 5; z++) {
			for (int x = -4; x <= -3; x++) {
				BlockPos pos = origin.offset(x, y, z);

				if (!level.getBlockState(pos).isAir()) {
					level.levelEvent(2001, pos, Block.getId(level.getBlockState(pos)));
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
				}
			}
		}
	}
}
