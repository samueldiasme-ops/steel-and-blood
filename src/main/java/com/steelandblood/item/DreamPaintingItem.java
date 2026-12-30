package com.steelandblood.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.steelandblood.block.DreamPaintingBlock;
import com.steelandblood.world.PaintedKingdom;

/** Pendura o quadro 3 x 3 na parede clicada, ajeitando para caber. */
public class DreamPaintingItem extends BlockItem {
	/** Do meio para as pontas: onde o bloco clicado fica dentro do quadro. */
	private static final int[] ORDER = { 1, 0, 2 };

	public DreamPaintingItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		Direction facing = context.getClickedFace();

		if (level.dimension() == PaintedKingdom.LEVEL) {
			return refuse(level, player, "message.sab.painting_inside");
		}

		if (facing.getAxis().isVertical()) {
			return refuse(level, player, "message.sab.painting_wall");
		}

		BlockPos at = context.getClickedPos().relative(facing);

		for (int row : ORDER) {
			for (int column : ORDER) {
				BlockState state = getBlock().defaultBlockState().setValue(DreamPaintingBlock.FACING, facing)
						.setValue(DreamPaintingBlock.PART, column + 3 * row);

				if (!fits(level, player, at, state)) {
					continue;
				}

				if (level instanceof ServerLevel server) {
					// primeiro todos os pedaços, depois os avisos, para nenhum achar que falta um vizinho
					for (int part = 0; part < 9; part++) {
						level.setBlock(DreamPaintingBlock.part(at, state, part), state.setValue(DreamPaintingBlock.PART, part),
								Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
					}

					server.playSound(null, at, SoundEvents.PAINTING_PLACE, SoundSource.BLOCKS, 1.2F, 0.8F);
					server.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 0.7F);
					context.getItemInHand().consume(1, player);
				}

				return InteractionResult.SUCCESS;
			}
		}

		return refuse(level, player, "message.sab.painting_wall");
	}

	private static boolean fits(Level level, Player player, BlockPos at, BlockState state) {
		for (int part = 0; part < 9; part++) {
			BlockPos pos = DreamPaintingBlock.part(at, state, part);
			BlockPos wall = pos.relative(state.getValue(DreamPaintingBlock.FACING).getOpposite());
			BlockState now = level.getBlockState(pos);

			if (!now.canBeReplaced() || !now.getFluidState().isEmpty() || level.isOutsideBuildHeight(pos)
					|| !level.getBlockState(wall).isFaceSturdy(level, wall, state.getValue(DreamPaintingBlock.FACING))
					|| player != null && !level.mayInteract(player, pos)) {
				return false;
			}
		}

		return true;
	}

	private static InteractionResult refuse(Level level, Player player, String message) {
		if (!level.isClientSide() && player != null) {
			player.sendOverlayMessage(Component.translatable(message));
		}

		return InteractionResult.FAIL;
	}
}
