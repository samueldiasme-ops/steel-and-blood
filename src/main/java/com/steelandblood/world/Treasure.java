package com.steelandblood.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import com.steelandblood.item.ModItems;

/** O que tem nos baús do Reino do Quadro. Os chefes batem forte, então todo baú ajuda na luta; os do deserto, mais ainda. */
public final class Treasure {
	/** Maçãs douradas em cada baú das Areias Vazias. */
	public static final int LEAST_APPLES = 3;
	public static final int MOST_APPLES = 7;

	private Treasure() {
	}

	/** Os baús novos das Areias Vazias. */
	public static List<BlockPos> spots() {
		return PaintedMap.get().notes("bau").stream().map(PaintedMap.Note::pos).toList();
	}

	static void fill(ServerLevel level, BlockPos at, Random random) {
		if (!(level.getBlockEntity(at) instanceof Container container)) {
			return;
		}

		if (PaintedMap.get().isDesert(at.getX(), at.getZ()) || spots().contains(at)) {
			put(container, random, desert(random));
			return;
		}

		ForgeCave.loot(level, at, random);

		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (container.getItem(slot).isEmpty()) {
				container.setItem(slot, new ItemStack(Items.GOLDEN_APPLE, 1 + random.nextInt(2)));
				return;
			}
		}
	}

	/** Um baú que apareceu num mundo antigo: só recebe itens se estiver vazio. */
	static void fillEmpty(ServerLevel level, BlockPos at) {
		if (level.getBlockEntity(at) instanceof Container container && container.isEmpty()) {
			fill(level, at, new Random(level.getSeed() ^ at.asLong()));
		}
	}

	private static List<ItemStack> desert(Random random) {
		List<ItemStack> extras = new ArrayList<>(List.of(
				some(random, Items.DIAMOND, 2, 5),
				some(random, Items.GOLD_INGOT, 5, 12),
				some(random, ModItems.ONIRITA_INGOT, 2, 4),
				some(random, ModItems.UMBRITA_INGOT, 1, 3),
				some(random, Items.ARROW, 16, 32),
				some(random, Items.COOKED_BEEF, 6, 12),
				some(random, Items.EXPERIENCE_BOTTLE, 6, 14),
				some(random, Items.ENDER_PEARL, 2, 4),
				PotionContents.createItemStack(Items.POTION, Potions.STRONG_HEALING),
				PotionContents.createItemStack(Items.POTION, Potions.LONG_REGENERATION)));
		Collections.shuffle(extras, random);
		List<ItemStack> all = new ArrayList<>(extras.subList(0, 4 + random.nextInt(3)));
		all.add(some(random, Items.GOLDEN_APPLE, LEAST_APPLES, MOST_APPLES));

		if (random.nextInt(8) == 0) {
			all.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
		}

		return all;
	}

	private static ItemStack some(Random random, Item item, int least, int most) {
		return new ItemStack(item, least + random.nextInt(most - least + 1));
	}

	/** Cada coisa num lugar só dela: nada cai por cima de nada. */
	private static void put(Container container, Random random, List<ItemStack> things) {
		List<Integer> slots = new ArrayList<>();

		for (int i = 0; i < container.getContainerSize(); i++) {
			slots.add(i);
		}

		Collections.shuffle(slots, random);

		for (int i = 0; i < things.size() && i < slots.size(); i++) {
			container.setItem(slots.get(i), things.get(i));
		}
	}
}
