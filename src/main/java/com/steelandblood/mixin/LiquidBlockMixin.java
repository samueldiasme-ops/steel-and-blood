package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.steelandblood.item.LakeItems;

/** A água vira chão para quem segura a Lanterna do Faroleiro. */
@Mixin(LiquidBlock.class)
abstract class LiquidBlockMixin {
	/** Um fio acima da água (que vai até 14,2/16), para o jogador ficar seco. */
	@Unique
	private static final VoxelShape SAB$FLOOR = Block.box(0, 0, 0, 16, 14.8, 16);

	@Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
	private void sab$lantern(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
			CallbackInfoReturnable<VoxelShape> info) {
		if (context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player
				&& state.getFluidState().is(FluidTags.WATER) && level.getFluidState(pos.above()).isEmpty()
				&& LakeItems.walksOnWater(player) && context.isAbove(SAB$FLOOR, pos, true)) {
			info.setReturnValue(SAB$FLOOR);
		}
	}
}
