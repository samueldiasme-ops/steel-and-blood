package com.steelandblood.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Gelo fino do tanque do meio: racha em quatro fases antes de quebrar. */
public class BathIceBlock extends Block {
	public static final IntegerProperty CRACKS = IntegerProperty.create("cracks", 0, 3);

	public BathIceBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(CRACKS, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(CRACKS);
	}
}
