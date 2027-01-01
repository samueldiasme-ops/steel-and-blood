package com.steelandblood.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.inventory.AnvilMenu;

import com.steelandblood.item.ExtraLevel;

/** Na bigorna, o item do mod passa um nível do limite. */
@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
	@ModifyExpressionValue(method = "createResult", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/enchantment/Enchantment;getMaxLevel()I"))
	private int sab$limit(int max) {
		return ExtraLevel.limit(((AnvilMenu) (Object) this).getSlot(AnvilMenu.INPUT_SLOT).getItem(), max);
	}
}
