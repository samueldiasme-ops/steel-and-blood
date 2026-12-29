package com.steelandblood.block;

import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;

import com.steelandblood.SteelAndBlood;

public class ModBlocks {
	public static final Block ONIRITA_ORE = register("onirita_ore");
	public static final Block UMBRITA_ORE = register("umbrita_ore");

	public static final Block FORGE_BRICKS = register("forge_bricks", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.POLISHED_BLACKSTONE_BRICKS));
	public static final Block FORGE_PILLAR = register("forge_pillar", RotatedPillarBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.POLISHED_BLACKSTONE_BRICKS));
	public static final Block FORGE_EMBER = register("forge_ember", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.POLISHED_BLACKSTONE_BRICKS).lightLevel(state -> 15));

	private static Block register(String name) {
		return register(name, Block::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE));
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory,
			BlockBehaviour.Properties properties) {
		Identifier id = SteelAndBlood.id(name);
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);

		Block block = factory.apply(properties.setId(blockKey));
		Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
		Registry.register(BuiltInRegistries.ITEM, itemKey,
				new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(itemKey)));
		return block;
	}

	public static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> {
			tab.accept(ONIRITA_ORE.asItem());
			tab.accept(UMBRITA_ORE.asItem());
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> {
			tab.accept(FORGE_BRICKS.asItem());
			tab.accept(FORGE_PILLAR.asItem());
			tab.accept(FORGE_EMBER.asItem());
		});
	}
}
