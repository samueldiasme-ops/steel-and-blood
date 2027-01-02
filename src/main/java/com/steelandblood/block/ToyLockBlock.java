package com.steelandblood.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import com.steelandblood.item.ModItems;
import com.steelandblood.world.SoldierYard;

/** A fechadura do portão do Soldado: só abre com a Chave de Corda da Bailarina, que não se gasta. */
public class ToyLockBlock extends Block {
	public ToyLockBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
			BlockHitResult hit) {
		if (!stack.is(ModItems.WIND_UP_KEY)) {
			return super.useItemOn(stack, state, level, pos, player, hand, hit);
		}

		if (level instanceof ServerLevel server) {
			SoldierYard.open(server);
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer reader) {
			// com a chave guardada na mochila também serve
			if (player.getInventory().contains(new ItemStack(ModItems.WIND_UP_KEY))) {
				SoldierYard.open((ServerLevel) level);
			} else {
				reader.sendOverlayMessage(Component.translatable("message.sab.soldier_locked"));
				level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1, 0.8F);
			}
		}

		return InteractionResult.SUCCESS;
	}
}
