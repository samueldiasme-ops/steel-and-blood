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
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;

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

	public static final Block FORGE_LADDER = register("forge_ladder", ForgeLadderBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_CHAIN).noCollision().noOcclusion()
					.lightLevel(state -> 7));
	public static final Block PAINT_MARK = register("paint_mark", PaintMarkBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.LADDER).noCollision().noOcclusion()
					.lightLevel(state -> 9));
	public static final Block SWORD_STAND = register("sword_stand", SwordStandBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.LADDER));

	/** O quadro que leva ao reino, e o desenho sem moldura que fica na casa do Moldureiro (ninguém quebra). */
	public static final Block DREAM_PAINTING = register("dream_painting", DreamPaintingBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_DOOR).strength(1).noCollision().noOcclusion().lightLevel(state -> 9),
			(block, properties) -> new com.steelandblood.item.DreamPaintingItem(block, properties.stacksTo(1).fireResistant()
					.rarity(net.minecraft.world.item.Rarity.RARE)));
	public static final Block DREAM_SKETCH = register("dream_sketch", DreamPaintingBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(-1, 3600000).noLootTable().noCollision()
					.noOcclusion().lightLevel(state -> 6));

	/** O desenho que chama o chefe de volta: ninguém quebra. */
	public static final Block BOSS_DRAWING = register("boss_drawing", BossDrawingBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(-1, 3600000).noLootTable().noOcclusion()
					.lightLevel(state -> state.getValue(BossDrawingBlock.TOP) ? 0 : state.getValue(BossDrawingBlock.FULL) ? 13 : 5));

	/** A moldura em volta do mapa: ninguém quebra. */
	public static final Block GILDED_FRAME = register("gilded_frame", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.GOLD_BLOCK).strength(-1, 3600000).noLootTable());
	public static final Block GILDED_WOOD = register("gilded_wood", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.DARK_OAK_PLANKS).strength(-1, 3600000).noLootTable());
	/** Ateliê: cobertor em bloco, escada e laje, máquina de costura e carretel de linha. */
	public static final Block PATCHWORK = register("patchwork", Block::new, wool());
	public static final Block PATCHWORK_STAIRS = register("patchwork_stairs",
			properties -> new PatchworkStairsBlock(PATCHWORK.defaultBlockState(), properties), wool());
	public static final Block PATCHWORK_SLAB = register("patchwork_slab", net.minecraft.world.level.block.SlabBlock::new, wool());
	public static final Block SEWING_MACHINE = register("sewing_machine", SewingBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(1).noOcclusion());
	public static final Block THREAD_SPOOL = register("thread_spool", SewingBlock.Spool::new, wool().noOcclusion());

	/** A Banheira do Patinho: azulejos, beirada de louça, sabonete, latão, tobogã, comporta, espuma, bolha acesa e gelo fino. */
	public static final Block BATH_TILE = register("bath_tile", Block::new, tile());
	public static final Block BATH_TILE_BLUE = register("bath_tile_blue", Block::new, tile());
	public static final Block BATH_TILE_MINT = register("bath_tile_mint", Block::new, tile());
	public static final Block BATH_TILE_DUCK = register("bath_tile_duck", Block::new, tile());
	public static final Block BATH_RIM = register("bath_rim", Block::new, tile());
	public static final Block BATH_SOAP = register("bath_soap", Block::new, tile().friction(0.98F));
	public static final Block BATH_BRASS = register("bath_brass", RotatedPillarBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.GOLD_BLOCK).strength(1.5F, 6));
	public static final Block BATH_SLIDE = register("bath_slide", Block::new, tile().friction(0.98F));
	public static final Block BATH_SLIDE_SLAB = register("bath_slide_slab", net.minecraft.world.level.block.SlabBlock::new, tile().friction(0.98F));
	public static final Block BATH_FOAM = register("bath_foam", Block::new, wool().strength(0.2F).noCollision().noOcclusion());
	public static final Block BATH_BUBBLE = register("bath_bubble", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(0.2F).noCollision().noOcclusion().lightLevel(state -> 14));
	public static final Block BATH_GATE = register("bath_gate", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(-1, 3600000).noLootTable());
	public static final Block BATH_ICE = register("bath_ice", BathIceBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.PACKED_ICE).strength(-1, 3600000).noLootTable());

	/** O gelo do Lago Espelhado: deixa ver o que dança embaixo, não escorrega e ninguém quebra. */
	public static final Block LAKE_ICE = register("lake_ice", net.minecraft.world.level.block.TransparentBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(-1, 3600000).noLootTable()
					.isValidSpawn((state, level, pos, type) -> false));
	/** O fundo e as paredes do lago, escuros, para o gelo parecer um espelho. */
	public static final Block LAKE_DEEP = register("lake_deep", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.PACKED_ICE).friction(0.6F).strength(-1, 3600000).noLootTable());
	/** Os degraus que sobem do lago quando a Bailarina cai. */
	public static final Block ICE_STEP = register("ice_step", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.PACKED_ICE).friction(0.6F).strength(-1, 3600000).noLootTable()
					.lightLevel(state -> 6));

	/** O portão do pátio do Soldado e a fechadura da Chave de Corda. */
	public static final Block TOY_GATE = register("toy_gate", Block::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS).strength(-1, 3600000).noLootTable());
	public static final Block TOY_LOCK = register("toy_lock", ToyLockBlock::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS).strength(-1, 3600000).noLootTable());

	public static final Block LEAVES_ORANGE = leaves("dream_leaves_orange");
	public static final Block LEAVES_RED = leaves("dream_leaves_red");
	public static final Block LEAVES_BLUE = leaves("dream_leaves_blue");

	public static final BlockEntityType<SwordStandBlockEntity> SWORD_STAND_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, SteelAndBlood.id("sword_stand"),
			FabricBlockEntityTypeBuilder.create(SwordStandBlockEntity::new, SWORD_STAND).build());

	private static BlockBehaviour.Properties tile() {
		return BlockBehaviour.Properties.ofFullCopy(Blocks.QUARTZ_BLOCK).strength(1, 6);
	}

	private static BlockBehaviour.Properties wool() {
		return BlockBehaviour.Properties.ofFullCopy(BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("white_wool")));
	}

	private static Block leaves(String name) {
		return register(name, Block::new,
				BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES).noLootTable());
	}

	private static Block register(String name) {
		return register(name, Block::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE));
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory,
			BlockBehaviour.Properties properties) {
		return register(name, factory, properties, BlockItem::new);
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory,
			BlockBehaviour.Properties properties, java.util.function.BiFunction<Block, Item.Properties, BlockItem> item) {
		Identifier id = SteelAndBlood.id(name);
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);

		Block block = factory.apply(properties.setId(blockKey));
		Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
		Registry.register(BuiltInRegistries.ITEM, itemKey,
				item.apply(block, new Item.Properties().useBlockDescriptionPrefix().setId(itemKey)));
		return block;
	}

	public static void initialize() {
		// Suporte travado não quebra fora do criativo (senão daria para pegar a espada antes da hora)
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> player.isCreative()
				|| !(state.getBlock() instanceof SwordStandBlock) || !state.getValue(SwordStandBlock.LOCKED));

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
				.register(tab -> {
					tab.accept(SWORD_STAND.asItem());
					tab.accept(DREAM_PAINTING.asItem());
				});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS)
				.register(tab -> tab.accept(FORGE_LADDER.asItem()));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> {
			tab.accept(ONIRITA_ORE.asItem());
			tab.accept(UMBRITA_ORE.asItem());
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> {
			tab.accept(GILDED_FRAME.asItem());
			tab.accept(GILDED_WOOD.asItem());
			tab.accept(PATCHWORK.asItem());
			tab.accept(PATCHWORK_STAIRS.asItem());
			tab.accept(PATCHWORK_SLAB.asItem());
			tab.accept(SEWING_MACHINE.asItem());
			tab.accept(THREAD_SPOOL.asItem());
			tab.accept(BATH_TILE.asItem());
			tab.accept(BATH_TILE_BLUE.asItem());
			tab.accept(BATH_TILE_MINT.asItem());
			tab.accept(BATH_TILE_DUCK.asItem());
			tab.accept(BATH_RIM.asItem());
			tab.accept(BATH_SOAP.asItem());
			tab.accept(BATH_BRASS.asItem());
			tab.accept(BATH_SLIDE.asItem());
			tab.accept(BATH_SLIDE_SLAB.asItem());
			tab.accept(BATH_FOAM.asItem());
			tab.accept(BATH_BUBBLE.asItem());
			tab.accept(LEAVES_ORANGE.asItem());
			tab.accept(LEAVES_RED.asItem());
			tab.accept(LEAVES_BLUE.asItem());
			tab.accept(FORGE_BRICKS.asItem());
			tab.accept(FORGE_PILLAR.asItem());
			tab.accept(FORGE_EMBER.asItem());
			tab.accept(PAINT_MARK.asItem());
		});
	}
}
