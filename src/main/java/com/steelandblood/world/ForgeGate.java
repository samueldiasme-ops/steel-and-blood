package com.steelandblood.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;

import com.steelandblood.block.ModBlocks;
import com.steelandblood.entity.ModEntities;

/** Grade da porta da arena (desce quando a luta começa) e a escada que desce quando o Ferreiro cai. */
public final class ForgeGate {
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	/** O chefe está preso à arena construída por último (e não solto num campo)? */
	public static boolean isArena(ServerLevel level, BlockPos anchor) {
		return ForgeData.center(level).filter(anchor::equals).isPresent() && ForgeData.door(level).isPresent();
	}

	public static boolean shut(ServerLevel level, BlockPos anchor) {
		return isArena(level, anchor) && fill(level, anchor, true);
	}

	public static void open(ServerLevel level, BlockPos anchor) {
		if (isArena(level, anchor)) {
			fill(level, anchor, false);
		}
	}

	private static Direction outward(BlockPos anchor, BlockPos door) {
		BlockPos way = door.subtract(anchor);
		return Math.abs(way.getX()) > Math.abs(way.getZ()) ? way.getX() > 0 ? Direction.EAST : Direction.WEST
				: way.getZ() > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	private static boolean fill(ServerLevel level, BlockPos anchor, boolean shut) {
		BlockPos door = ForgeData.door(level).orElseThrow();
		Direction side = outward(anchor, door).getClockWise();
		boolean alongX = side.getAxis() == Direction.Axis.X;
		BlockState bars = Blocks.IRON_BARS.defaultBlockState()
				.setValue(IronBarsBlock.EAST, alongX).setValue(IronBarsBlock.WEST, alongX)
				.setValue(IronBarsBlock.NORTH, !alongX).setValue(IronBarsBlock.SOUTH, !alongX);
		boolean changed = false;

		for (int a = -2; a <= 2; a++) {
			for (int y = 0; y < 6; y++) {
				BlockPos pos = door.relative(side, a).above(y);
				BlockState now = level.getBlockState(pos);

				if (shut ? now.isAir() : now.is(Blocks.IRON_BARS)) {
					level.setBlock(pos, shut ? bars : Blocks.AIR.defaultBlockState(), FLAGS);
					changed = true;
				}
			}
		}

		return changed;
	}

	/** Refaz o poste onde a corrente fica presa (ele se quebra quando o Ferreiro morre). */
	static void raisePost(ServerLevel level, BlockPos anchor) {
		if (!isArena(level, anchor) || !level.getBlockState(anchor).isAir()) {
			return;
		}

		level.setBlock(anchor, ModBlocks.FORGE_PILLAR.defaultBlockState(), FLAGS);
		level.setBlock(anchor.above(), ModBlocks.FORGE_PILLAR.defaultBlockState(), FLAGS);
		level.setBlock(anchor.above(2), Blocks.IRON_CHAIN.defaultBlockState(), FLAGS);

		for (Direction side : Direction.Plane.HORIZONTAL) {
			level.setBlock(anchor.relative(side), Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState(), FLAGS);
		}
	}

	/** Um degrau por vez, do piso da varanda (0) até o chão (6). */
	public static void lowerLadder(ServerLevel level, BlockPos anchor, int step) {
		if (!isArena(level, anchor)) {
			return;
		}

		BlockPos door = ForgeData.door(level).orElseThrow();
		Direction out = outward(anchor, door);
		BlockPos pos = door.relative(out.getOpposite()).relative(out.getClockWise(), 5).above(6 - step);
		level.setBlock(pos, ModBlocks.FORGE_LADDER.defaultBlockState()
				.setValue(LadderBlock.FACING, out.getOpposite()), FLAGS);
		level.playSound(null, pos, ModEntities.CHAIN_DRAG, SoundSource.BLOCKS, 1.5F, 0.9F + step * 0.05F);
	}

	/** Recolhe a escada antes de uma luta nova. */
	static void raiseLadder(ServerLevel level, BlockPos anchor) {
		if (!isArena(level, anchor)) {
			return;
		}

		BlockPos door = ForgeData.door(level).orElseThrow();
		Direction out = outward(anchor, door);

		for (int y = 0; y <= 6; y++) {
			BlockPos pos = door.relative(out.getOpposite()).relative(out.getClockWise(), 5).above(y);

			if (level.getBlockState(pos).is(ModBlocks.FORGE_LADDER)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
			}
		}
	}

	private ForgeGate() {
	}
}
