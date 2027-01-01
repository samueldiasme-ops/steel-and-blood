package com.steelandblood.mixin;

import java.util.List;
import java.util.stream.Stream;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import com.steelandblood.item.ExtraLevel;

/** Na mesa, o item do mod às vezes sai com um nível a mais. */
@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
	@Inject(method = "selectEnchantment", at = @At("RETURN"))
	private static void sab$raise(RandomSource random, ItemStack stack, int cost, Stream<Holder<Enchantment>> source,
			CallbackInfoReturnable<List<EnchantmentInstance>> info) {
		ExtraLevel.raise(random, stack, info.getReturnValue());
	}
}
