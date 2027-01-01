package com.steelandblood.item;

import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import com.steelandblood.SteelAndBlood;

/** Armas, ferramentas e armaduras do mod aceitam um nível de encantamento acima do limite do jogo. */
public final class ExtraLevel {
	/** Na mesa, a chance de cada encantamento sair um nível acima. */
	private static final int TABLE_CHANCE = 3;

	private ExtraLevel() {
	}

	public static boolean isOurs(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(SteelAndBlood.MOD_ID);
	}

	/** O limite de um encantamento neste item. Os que só têm um nível, como Remendo, continuam com um. */
	public static int limit(ItemStack stack, int max) {
		return max > 1 && isOurs(stack) ? max + 1 : max;
	}

	/** A mesa de encantamento: às vezes o resultado sobe um nível. */
	public static void raise(RandomSource random, ItemStack stack, List<EnchantmentInstance> list) {
		if (!isOurs(stack)) {
			return;
		}

		list.replaceAll(one -> {
			int max = one.enchantment().value().getMaxLevel();
			return max > 1 && random.nextInt(TABLE_CHANCE) == 0 ? new EnchantmentInstance(one.enchantment(), Math.min(one.level() + 1, max + 1)) : one;
		});
	}
}
