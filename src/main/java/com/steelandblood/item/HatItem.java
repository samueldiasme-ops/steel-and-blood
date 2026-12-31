package com.steelandblood.item;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Chapéu ou boné: vai no espaço de acessório, por cima do capacete, sem tirar a armadura. */
public class HatItem extends Item {
	private final int model;

	public HatItem(Properties properties, int model) {
		super(properties);
		this.model = model;
	}

	/** Posição na lista de chapéus do modelo e das telas de troca. */
	public int model() {
		return model;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}

		ItemStack before = Accessory.get(player).copy();
		Accessory.set(player, player.getItemInHand(hand).copyWithCount(1));
		player.setItemInHand(hand, before);
		level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), player.getSoundSource(), 1, 1.2F);
		return InteractionResult.SUCCESS.heldItemTransformedTo(before);
	}
}
