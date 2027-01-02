package com.steelandblood.item;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.block.Block;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;

import com.steelandblood.SteelAndBlood;

public class ModItems {
	public static final Item ONIRITA_INGOT = register("onirita_ingot", Item::new, new Item.Properties());
	public static final Item UMBRITA_INGOT = register("umbrita_ingot", Item::new, new Item.Properties());
	// Item único do Ferreiro Caído (uma das 5 peças da espada do último chefe)
	public static final Item FORGE_EYE = register("forge_eye", Item::new,
			new Item.Properties().fireResistant().component(DataComponents.LORE, lore("piece")));

	// Item único da Cama Andante: o olho que ela roubou do ursinho
	public static final Item TEDDY_BUTTON = register("teddy_button", Item::new,
			new Item.Properties().fireResistant().component(DataComponents.LORE, lore("piece")));
	public static final Item PATCHWORK_BLANKET = register("patchwork_blanket", PatchworkBlanketItem::new,
			new Item.Properties().stacksTo(1).component(DataComponents.LORE, new ItemLore(List.of(
					Component.translatable("tooltip.sab.blanket")
							.withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)),
					Component.translatable("tooltip.sab.blanket_boss")
							.withStyle(style -> style.withColor(ChatFormatting.DARK_GRAY).withItalic(false))))));

	// Mini chefe e chefe do Lago Fundo
	public static final Item KEEPER_LANTERN = register("keeper_lantern", Item::new,
			new Item.Properties().stacksTo(1).fireResistant().component(DataComponents.LORE, lore("lantern", "lantern2")));
	public static final Item DRAIN_PLUG = register("drain_plug", Item::new,
			new Item.Properties().fireResistant().component(DataComponents.LORE, lore("piece")));
	public static final Item DRAIN_CHAIN = register("drain_chain", LakeItems.DrainChainItem::new,
			new Item.Properties().stacksTo(1).fireResistant().component(DataComponents.LORE, lore("chain")));
	public static final Item STORM_UMBRELLA = register("storm_umbrella", Item::new,
			new Item.Properties().stacksTo(1).component(DataComponents.LORE, lore("umbrella")));

	// Itens do Castelo Esquecido: a bandeira é a peça da espada; o baldinho ergue uma redoma de areia
	public static final Item CASTLE_FLAG = register("castle_flag", Item::new,
			new Item.Properties().fireResistant().component(DataComponents.LORE, lore("piece")));
	public static final Item SAND_BUCKET = register("sand_bucket", SandBucketItem::new,
			new Item.Properties().stacksTo(1).fireResistant().component(DataComponents.LORE, lore("sand_bucket")));

	// Itens da Bailarina de Gelo: a chave abre o portão do Soldado; a caixinha segura quem estiver perto
	public static final Item WIND_UP_KEY = register("wind_up_key", Item::new,
			new Item.Properties().fireResistant().component(DataComponents.LORE, lore("wind_up_key")));
	public static final Item MUSIC_BOX = register("music_box", MusicBoxItem::new,
			new Item.Properties().stacksTo(1).fireResistant().component(DataComponents.LORE, lore("music_box", "music_box2")));

	// Itens do Soldado que Esperou: o coração é a quinta peça da espada; a corneta anima quem estiver por perto
	public static final Item SOLDIER_HEART = register("soldier_heart", Item::new,
			new Item.Properties().fireResistant().component(DataComponents.LORE, lore("piece")));
	public static final Item SOLDIER_BUGLE = register("soldier_bugle", BugleItem::new,
			new Item.Properties().stacksTo(1).fireResistant().component(DataComponents.LORE, lore("soldier_bugle", "soldier_bugle2")));

	private static ItemLore lore(String... lines) {
		return new ItemLore(java.util.Arrays.stream(lines).map(line -> (Component) Component.translatable("tooltip.sab." + line)
				.withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false))).toList());
	}

	private static final TagKey<Item> REPAIRS_ONIRITA = TagKey.create(Registries.ITEM, SteelAndBlood.id("repairs_onirita"));
	private static final TagKey<Item> REPAIRS_UMBRITA = TagKey.create(Registries.ITEM, SteelAndBlood.id("repairs_umbrita"));
	private static final TagKey<Block> INCORRECT_FOR_ONIRITA = TagKey.create(Registries.BLOCK, SteelAndBlood.id("incorrect_for_onirita_tool"));
	private static final TagKey<Block> INCORRECT_FOR_UMBRITA = TagKey.create(Registries.BLOCK, SteelAndBlood.id("incorrect_for_umbrita_tool"));

	// Ferro: durabilidade 250, velocidade 6, espada 6 de dano, picareta 4.
	// Onirita = ferro + 20%. Umbrita = Onirita + 30%.
	private static final ToolMaterial ONIRITA_TOOL = new ToolMaterial(INCORRECT_FOR_ONIRITA, 300, 7.2F, 3.2F, 15, REPAIRS_ONIRITA);
	private static final ToolMaterial UMBRITA_TOOL = new ToolMaterial(INCORRECT_FOR_UMBRITA, 390, 9.36F, 5.36F, 18, REPAIRS_UMBRITA);

	public static final Item ONIRITA_SWORD = register("onirita_sword", Item::new, new Item.Properties().sword(ONIRITA_TOOL, 3.0F, -2.4F));
	public static final Item UMBRITA_SWORD = register("umbrita_sword", Item::new, new Item.Properties().sword(UMBRITA_TOOL, 3.0F, -2.4F));
	public static final Item ONIRITA_PICKAXE = register("onirita_pickaxe", Item::new, new Item.Properties().pickaxe(ONIRITA_TOOL, 0.6F, -2.8F));
	public static final Item UMBRITA_PICKAXE = register("umbrita_pickaxe", Item::new, new Item.Properties().pickaxe(UMBRITA_TOOL, -0.12F, -2.8F));

	// Mesma regra da espada: 20% acima do ferro, e a Umbrita 30% acima da Onirita
	public static final Item ONIRITA_AXE = register("onirita_axe", Item::new, new Item.Properties().axe(ONIRITA_TOOL, 6.6F, -3.1F));
	public static final Item UMBRITA_AXE = register("umbrita_axe", Item::new, new Item.Properties().axe(UMBRITA_TOOL, 7.68F, -3.0F));
	public static final Item ONIRITA_SHOVEL = register("onirita_shovel", Item::new, new Item.Properties().shovel(ONIRITA_TOOL, 1.2F, -3.0F));
	public static final Item UMBRITA_SHOVEL = register("umbrita_shovel", Item::new, new Item.Properties().shovel(UMBRITA_TOOL, 0.66F, -3.0F));
	public static final Item ONIRITA_HOE = register("onirita_hoe", Item::new, new Item.Properties().hoe(ONIRITA_TOOL, -3.2F, -1.0F));
	public static final Item UMBRITA_HOE = register("umbrita_hoe", Item::new, new Item.Properties().hoe(UMBRITA_TOOL, -5.36F, 0.0F));
	public static final List<Item> NEW_TOOLS = List.of(ONIRITA_AXE, ONIRITA_SHOVEL, ONIRITA_HOE, UMBRITA_AXE, UMBRITA_SHOVEL, UMBRITA_HOE);

	// O arco comum tem durabilidade 384. O dano extra é aplicado em SetBonus.
	public static final Item ONIRITA_BOW = register("onirita_bow", BowItem::new,
			new Item.Properties().durability(461).enchantable(15).repairable(REPAIRS_ONIRITA));
	public static final Item UMBRITA_BOW = register("umbrita_bow", BowItem::new,
			new Item.Properties().durability(599).enchantable(18).repairable(REPAIRS_UMBRITA));

	public static final float ONIRITA_BOW_DAMAGE = 1.2F;
	public static final float UMBRITA_BOW_DAMAGE = 1.56F;

	// O que os mobs soltam: cada um tem o seu material
	public static final Item EMBER_BONE = register("ember_bone", Item::new, new Item.Properties().component(DataComponents.LORE, lore("drop_guard")));
	public static final Item ANVIL_SHELL = register("anvil_shell", Item::new, new Item.Properties().component(DataComponents.LORE, lore("drop_anvil")));
	public static final Item NIGHTMARE_THREAD = register("nightmare_thread", Item::new, new Item.Properties().component(DataComponents.LORE, lore("drop_papa")));
	public static final Item ELECTRIC_RIB = register("electric_rib", Item::new, new Item.Properties().component(DataComponents.LORE, lore("drop_umbrella")));
	public static final Item SEA_GLASS = register("sea_glass", Item::new, new Item.Properties().component(DataComponents.LORE, lore("drop_sailor")));
	/** Estes dois esperam pela armadura final. */
	public static final Item CRACKED_LENS = register("cracked_lens", Item::new, new Item.Properties().component(DataComponents.LORE, lore("drop_lizard", "final_armor")));
	public static final Item BUTTON_EYE = register("button_eye", Item::new, new Item.Properties().component(DataComponents.LORE, lore("drop_bear", "final_armor")));
	public static final List<Item> DROPS = List.of(EMBER_BONE, ANVIL_SHELL, NIGHTMARE_THREAD, ELECTRIC_RIB, SEA_GLASS, CRACKED_LENS, BUTTON_EYE);

	// Armas dos mobs: 35% acima do primeiro plano (8, 8 e 9), e cada uma com um poder em BattleItems
	public static final Item STORM_STING = register("storm_sting", BattleItems.StormSting::new, power("sting", "sting2")
			.sword(mobTool("sting", 6.8F), 3.0F, -2.0F));
	public static final Item NIGHTMARE_CLAW = register("nightmare_claw", BattleItems.NightmareClaw::new, power("claw", "claw2")
			.sword(mobTool("claw", 6.8F), 3.0F, -2.4F));
	public static final Item EMBER_SPINE = register("ember_spine", BattleItems.EmberSpine::new, power("spine", "spine2")
			.sword(mobTool("spine", 8.15F), 3.0F, -2.64F));
	public static final Item STORM_BOW = register("storm_bow", BowItem::new, power("storm_bow", "storm_bow2")
			.durability(560).enchantable(18).repairable(repairs("storm_bow")));
	public static final float STORM_BOW_DAMAGE = 1.35F;

	private static TagKey<Item> repairs(String name) {
		return TagKey.create(Registries.ITEM, SteelAndBlood.id("repairs_" + name));
	}

	private static ToolMaterial mobTool(String name, float damage) {
		return new ToolMaterial(INCORRECT_FOR_UMBRITA, 480, 7.2F, damage, 18, repairs(name));
	}

	private static Item.Properties power(String... lines) {
		return new Item.Properties().component(DataComponents.LORE, lore(lines));
	}

	private static Map<ArmorType, Integer> defense(int helmet, int chestplate, int leggings, int boots) {
		return Map.of(ArmorType.HELMET, helmet, ArmorType.CHESTPLATE, chestplate, ArmorType.LEGGINGS, leggings, ArmorType.BOOTS, boots);
	}

	public static final ArmorSet JADE = metalSet("jade", false, false);
	public static final ArmorSet ARCHER = metalSet("archer", false, true);
	public static final ArmorSet KNIGHT = metalSet("knight", true, false);
	public static final ArmorSet REAPER = metalSet("reaper", true, true);
	/** Explorador: respira, enxerga e nada rápido debaixo d'água; 30% a mais com espada e com arco. */
	public static final ArmorSet DIVER = armorSet("diver", 22, defense(3, 7, 6, 3), 16, 1.0F, repairs("diver"), 0.3F, 0.3F, lore("set_diver", "set_diver2"));
	/** Tanque: leva 20% menos dano, ninguém empurra, e quem bate pega fogo. */
	public static final ArmorSet ANVIL = armorSet("anvil", 28, defense(3, 8, 6, 3), 14, 2.0F, repairs("anvil"), 0, 0, lore("set_anvil", "set_anvil2"));
	public static final List<ArmorSet> ARMOR_SETS = List.of(JADE, ARCHER, KNIGHT, REAPER, DIVER, ANVIL);

	/** Um conjunto de armadura e quanto ele fortalece a espada e o arco. */
	public record ArmorSet(float sword, float bow, Item helmet, Item chestplate, Item leggings, Item boots) {
		public List<Item> pieces() {
			return List.of(helmet, chestplate, leggings, boots);
		}

		/** O jogador veste as quatro peças? */
		public boolean isWornBy(net.minecraft.world.entity.LivingEntity entity) {
			return entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(helmet)
					&& entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(chestplate)
					&& entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).is(leggings)
					&& entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(boots);
		}
	}

	private static ArmorSet metalSet(String name, boolean umbrita, boolean bow) {
		float bonus = umbrita ? 0.50F : 0.25F;
		Component tooltip = Component.translatable("tooltip.sab.set_" + (bow ? "bow" : "sword"), Math.round(bonus * 100))
				.withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false));
		return armorSet(name, umbrita ? 24 : 18, umbrita ? defense(3, 8, 6, 3) : defense(2, 7, 6, 3), umbrita ? 18 : 15,
				umbrita ? 2.0F : 0.0F, umbrita ? REPAIRS_UMBRITA : REPAIRS_ONIRITA, bow ? 0 : bonus, bow ? bonus : 0,
				new ItemLore(List.of(tooltip)));
	}

	private static ArmorSet armorSet(String name, int durability, Map<ArmorType, Integer> defense, int enchant, float toughness,
			TagKey<Item> repairs, float sword, float bow, ItemLore lore) {
		ArmorMaterial material = new ArmorMaterial(durability, defense, enchant, SoundEvents.ARMOR_EQUIP_IRON, toughness, 0.0F, repairs,
				ResourceKey.create(EquipmentAssets.ROOT_ID, SteelAndBlood.id(name)));
		return new ArmorSet(sword, bow,
				armorPiece(name + "_helmet", material, ArmorType.HELMET, durability, lore),
				armorPiece(name + "_chestplate", material, ArmorType.CHESTPLATE, durability, lore),
				armorPiece(name + "_leggings", material, ArmorType.LEGGINGS, durability, lore),
				armorPiece(name + "_boots", material, ArmorType.BOOTS, durability, lore));
	}

	private static Item armorPiece(String name, ArmorMaterial material, ArmorType type, int durability, ItemLore lore) {
		return register(name, Item::new, new Item.Properties()
				.humanoidArmor(material, type)
				.durability(type.getDurability(durability))
				.component(DataComponents.LORE, lore));
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, SteelAndBlood.id(name));
		Item item = factory.apply(properties.setId(key));
		Registry.register(BuiltInRegistries.ITEM, key, item);
		return item;
	}

	/** Os cinco chapéus do Cabideiro e, depois, os cinco bonés do Seu Carretel. */
	public static final List<HatItem> HATS = hats("straw_hat", "explorer_hat", "parasol_hat", "bucket_hat", "patchwork_hat",
			"patchwork_cap", "tape_cap", "neck_cap", "propeller_cap", "duck_cap");

	/** As quatro engrenagens do portão do Ferreiro: ferro, jade, cobre e latão. */
	public static final List<Item> COGS = cogs("iron_cog", "jade_cog", "copper_cog", "brass_cog");

	/** Vendido pelo Garimpeiro: o caminho, as engrenagens e onde o jogador está. */
	public static final Item CAVE_MAP = register("cave_map", CaveMapItem::new,
			new Item.Properties().stacksTo(1).component(DataComponents.LORE, lore("cave_map")));

	/** Vendido pela Padeira da vila: o reino inteiro. */
	public static final Item KINGDOM_MAP = register("kingdom_map", KingdomMapItem::new,
			new Item.Properties().stacksTo(1).component(DataComponents.LORE, lore("kingdom_map")));

	private static List<Item> cogs(String... names) {
		java.util.ArrayList<Item> list = new java.util.ArrayList<>();

		for (String name : names) {
			int kind = list.size();
			list.add(register(name, properties -> new CogItem(properties, kind), new Item.Properties().stacksTo(1)));
		}

		return List.copyOf(list);
	}

	private static List<HatItem> hats(String... names) {
		java.util.ArrayList<HatItem> list = new java.util.ArrayList<>();

		for (String name : names) {
			int model = list.size();
			list.add((HatItem) register(name, properties -> new HatItem(properties, model),
					new Item.Properties().stacksTo(1).component(DataComponents.LORE, lore("hat"))));
		}

		return List.copyOf(list);
	}

	public static void initialize() {
		Accessory.initialize();
		BattleItems.initialize();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
				.register(tab -> {
					tab.accept(FORGE_EYE);
					tab.accept(TEDDY_BUTTON);
					tab.accept(DRAIN_PLUG);
					tab.accept(CASTLE_FLAG);
					tab.accept(WIND_UP_KEY);
					tab.accept(SOLDIER_HEART);
				});
		PatchworkBlanketItem.initialize();
		LakeItems.initialize();
		SandBucketItem.initialize();
		MusicBoxItem.initialize();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> {
			tab.accept(ONIRITA_INGOT);
			tab.accept(UMBRITA_INGOT);
			DROPS.forEach(tab::accept);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> {
			tab.accept(ONIRITA_PICKAXE);
			tab.accept(UMBRITA_PICKAXE);
			NEW_TOOLS.forEach(tab::accept);
			tab.accept(PATCHWORK_BLANKET);
			HATS.forEach(tab::accept);
			COGS.forEach(tab::accept);
			tab.accept(MUSIC_BOX);
			tab.accept(SOLDIER_BUGLE);
			tab.accept(CAVE_MAP);
			tab.accept(KINGDOM_MAP);
			tab.accept(KEEPER_LANTERN);
			tab.accept(DRAIN_CHAIN);
			tab.accept(STORM_UMBRELLA);
			tab.accept(SAND_BUCKET);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(tab -> {
			tab.accept(ONIRITA_SWORD);
			tab.accept(UMBRITA_SWORD);
			tab.accept(ONIRITA_BOW);
			tab.accept(UMBRITA_BOW);
			tab.accept(STORM_STING);
			tab.accept(NIGHTMARE_CLAW);
			tab.accept(EMBER_SPINE);
			tab.accept(STORM_BOW);
			ARMOR_SETS.forEach(set -> set.pieces().forEach(tab::accept));
		});
	}
}
