package com.steelandblood.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.steelandblood.world.BossDrawings;

/** O desenho da criança na porta de cada chefe: quando ele morre, volta para o papel; tocando, ele sai de novo. */
public class BossDrawingBlock extends Block {
	public enum Boss implements StringRepresentable {
		FERREIRO, CAMA, POLVO, JAMES, CASTELO, BAILARINA, SOLDADO;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final EnumProperty<Boss> BOSS = EnumProperty.create("boss", Boss.class);
	/** O chefe está no papel, pronto para ser chamado. */
	public static final BooleanProperty FULL = BooleanProperty.create("full");
	/** O bloco de cima: não desenha nada, só deixa tocar na parte alta do papel. */
	public static final BooleanProperty TOP = BooleanProperty.create("top");
	private static final VoxelShape WIDE = Block.box(0, 0, 4, 16, 16, 12);
	private static final VoxelShape DEEP = Block.box(4, 0, 0, 12, 16, 16);
	private static final VoxelShape WIDE_TOP = Block.box(0, 0, 4, 16, 12, 12);
	private static final VoxelShape DEEP_TOP = Block.box(4, 0, 0, 12, 12, 16);

	public BossDrawingBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BOSS, Boss.FERREIRO)
				.setValue(FULL, false).setValue(TOP, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, BOSS, FULL, TOP);
	}

	@Override
	protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		boolean top = state.getValue(TOP);
		return state.getValue(FACING).getAxis() == Direction.Axis.Z ? top ? WIDE_TOP : WIDE : top ? DEEP_TOP : DEEP;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
			BlockHitResult hit) {
		if (level instanceof ServerLevel server) {
			BlockPos base = state.getValue(TOP) ? pos.below() : pos;
			BlockState drawing = level.getBlockState(base);

			if (drawing.is(this)) {
				BossDrawings.touch(server, base, drawing, player);
			}
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (state.getValue(FULL) && !state.getValue(TOP) && random.nextInt(3) == 0) {
			level.addParticle(ParticleTypes.WAX_ON, pos.getX() + random.nextDouble(), pos.getY() + 0.7 + random.nextDouble(),
					pos.getZ() + random.nextDouble(), 0, 0.4, 0);
		}
	}
}
