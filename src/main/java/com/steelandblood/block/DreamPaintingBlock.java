package com.steelandblood.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * O quadro do sonho: 3 x 3 blocos na parede. Emoldurado, quem encosta na tela entra no Reino do Quadro
 * (ver {@link com.steelandblood.world.DreamPaintings}). Sem moldura, é o desenho que fica na casa do Moldureiro.
 */
public class DreamPaintingBlock extends Block {
	/** Para onde a pintura olha. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	/** Pedaço do quadro: coluna (da esquerda de quem olha) + 3 x linha (de baixo para cima). */
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);
	/** O pedaço do meio é o que devolve o item. */
	public static final int CENTER = 4;
	private static final VoxelShape NORTH = Block.box(0, 0, 13, 16, 16, 16);
	private static final VoxelShape SOUTH = Block.box(0, 0, 0, 16, 16, 3);
	private static final VoxelShape WEST = Block.box(13, 0, 0, 16, 16, 16);
	private static final VoxelShape EAST = Block.box(0, 0, 0, 3, 16, 16);

	public DreamPaintingBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, PART);
	}

	/** Direita de quem olha para o quadro. */
	public static Direction right(Direction facing) {
		return facing.getCounterClockWise();
	}

	/** Onde fica outro pedaço do mesmo quadro. */
	public static BlockPos part(BlockPos pos, BlockState state, int part) {
		int now = state.getValue(PART);
		return pos.relative(right(state.getValue(FACING)), part % 3 - now % 3).above(part / 3 - now / 3);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> SOUTH;
			case WEST -> WEST;
			case EAST -> EAST;
			default -> NORTH;
		};
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		BlockPos wall = pos.relative(facing.getOpposite());
		return level.getBlockState(wall).isFaceSturdy(level, wall, facing);
	}

	/** Sem a parede ou sem um pedaço vizinho, o quadro inteiro cai. */
	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		Direction facing = state.getValue(FACING);
		int part = state.getValue(PART);

		if (direction == facing.getOpposite()) {
			return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
		}

		int column = part % 3;
		int row = part / 3;

		if (direction == right(facing)) {
			column++;
		} else if (direction == right(facing).getOpposite()) {
			column--;
		} else if (direction == Direction.UP) {
			row++;
		} else if (direction == Direction.DOWN) {
			row--;
		} else {
			return state;
		}

		if (column < 0 || column > 2 || row < 0 || row > 2) {
			return state;
		}

		return neighbor == state.setValue(PART, column + 3 * row) ? state : Blocks.AIR.defaultBlockState();
	}

	/** Um quadro, um item: só o pedaço do meio devolve. */
	@Override
	protected java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state,
			net.minecraft.world.level.storage.loot.LootParams.Builder params) {
		return this == ModBlocks.DREAM_PAINTING && state.getValue(PART) == CENTER
				? java.util.List.of(new net.minecraft.world.item.ItemStack(asItem())) : java.util.List.of();
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		// no criativo some inteiro, sem deixar item
		if (!level.isClientSide() && player.hasInfiniteMaterials()) {
			for (int part = 0; part < 9; part++) {
				BlockPos at = part(pos, state, part);

				if (part != state.getValue(PART) && level.getBlockState(at).is(this)) {
					level.setBlock(at, Blocks.AIR.defaultBlockState(),
							Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
				}
			}
		}

		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (this == ModBlocks.DREAM_PAINTING && random.nextInt(9) == 0) {
			Direction facing = state.getValue(FACING);
			Direction side = right(facing);
			double along = random.nextDouble() - 0.5;
			double out = -0.25;
			level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5 + facing.getStepX() * out + side.getStepX() * along,
					pos.getY() + random.nextDouble(), pos.getZ() + 0.5 + facing.getStepZ() * out + side.getStepZ() * along,
					facing.getStepX() * 0.03, 0.01, facing.getStepZ() * 0.03);
		}
	}
}
