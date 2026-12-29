package com.steelandblood.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Suporte de espada na parede (cabo para cima, ponta para o chão). Shift + botão direito com a mão
 * vazia troca o modelo. Travado = só o criativo pega a espada ou quebra.
 */
public class SwordStandBlock extends Block implements EntityBlock {
	public enum Model implements StringRepresentable {
		A, B, C;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final EnumProperty<Model> MODEL = EnumProperty.create("model", Model.class);
	public static final BooleanProperty LOCKED = BooleanProperty.create("locked");

	public SwordStandBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any()
				.setValue(FACING, Direction.NORTH).setValue(MODEL, Model.A).setValue(LOCKED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, MODEL, LOCKED);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		Direction facing = face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
		return defaultBlockState().setValue(FACING, facing);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> Block.box(1, 1, 0, 15, 15, 6);
			case WEST -> Block.box(10, 1, 1, 16, 15, 15);
			case EAST -> Block.box(0, 1, 1, 6, 15, 15);
			default -> Block.box(1, 1, 10, 15, 15, 16);
		};
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SwordStandBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
			Player player, InteractionHand hand, BlockHitResult hit) {
		if (!stack.is(ItemTags.SWORDS) || !(level.getBlockEntity(pos) instanceof SwordStandBlockEntity stand)) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}

		if (!level.isClientSide()) {
			if (state.getValue(LOCKED) && !player.isCreative()) {
				player.sendOverlayMessage(Component.translatable("message.sab.stand_locked"));
			} else if (stand.getSword().isEmpty()) {
				stand.setSword(stack.copyWithCount(1));

				if (!player.isCreative()) {
					stack.shrink(1);
				}
			}
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
			BlockHitResult hit) {
		if (!(level.getBlockEntity(pos) instanceof SwordStandBlockEntity stand)) {
			return InteractionResult.PASS;
		}

		if (!level.isClientSide()) {
			if (state.getValue(LOCKED) && !player.isCreative()) {
				player.sendOverlayMessage(Component.translatable("message.sab.stand_locked"));
			} else if (player.isSecondaryUseActive()) {
				Model next = Model.values()[(state.getValue(MODEL).ordinal() + 1) % Model.values().length];
				level.setBlock(pos, state.setValue(MODEL, next), Block.UPDATE_ALL);
				player.sendOverlayMessage(Component.translatable("message.sab.stand_" + next.getSerializedName()));
			} else if (!stand.getSword().isEmpty()) {
				ItemStack sword = stand.getSword().copy();
				stand.setSword(ItemStack.EMPTY);

				if (!player.addItem(sword)) {
					Containers.dropItemStack(level, player.getX(), player.getY(), player.getZ(), sword);
				}
			}
		}

		return InteractionResult.SUCCESS;
	}
}
