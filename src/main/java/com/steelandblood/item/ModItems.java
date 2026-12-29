package com.steelandblood.item;

import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;

import com.steelandblood.SteelAndBlood;

public class ModItems {
	public static final Item ONIRITA_INGOT = register("onirita_ingot", Item::new, new Item.Properties());
	public static final Item UMBRITA_INGOT = register("umbrita_ingot", Item::new, new Item.Properties());

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, SteelAndBlood.id(name));
		Item item = factory.apply(properties.setId(key));
		Registry.register(BuiltInRegistries.ITEM, key, item);
		return item;
	}

	public static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
				.register(tab -> {
			tab.accept(ONIRITA_INGOT);
			tab.accept(UMBRITA_INGOT);
		});
	}
}
