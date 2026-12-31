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

	// O arco comum tem durabilidade 384. O dano extra é aplicado em SetBonus.
	public static final Item ONIRITA_BOW = register("onirita_bow", BowItem::new,
			new Item.Properties().durability(461).enchantable(15).repairable(REPAIRS_ONIRITA));
	public static final Item UMBRITA_BOW = register("umbrita_bow", BowItem::new,
			new Item.Properties().durability(599).enchantable(18).repairable(REPAIRS_UMBRITA));

	public static final float ONIRITA_BOW_DAMAGE = 1.2F;
	public static final float UMBRITA_BOW_DAMAGE = 1.56F;

	private static final Map<ArmorType, Integer> ONIRITA_DEFENSE = Map.of(
			ArmorType.HELMET, 2, ArmorType.CHESTPLATE, 7, ArmorType.LEGGINGS, 6, ArmorType.BOOTS, 3);
	private static final Map<ArmorType, Integer> UMBRITA_DEFENSE = Map.of(
			ArmorType.HELMET, 3, ArmorType.CHESTPLATE, 8, ArmorType.LEGGINGS, 6, ArmorType.BOOTS, 3);

	public static final ArmorSet JADE = armorSet("jade", false, false);
	public static final ArmorSet ARCHER = armorSet("archer", false, true);
	public static final ArmorSet KNIGHT = armorSet("knight", true, false);
	public static final ArmorSet REAPER = armorSet("reaper", true, true);
	public static final List<ArmorSet> ARMOR_SETS = List.of(JADE, ARCHER, KNIGHT, REAPER);

	/** Um conjunto de armadura e o tipo de arma que ele fortalece. */
	public record ArmorSet(float bonus, boolean bow, Item helmet, Item chestplate, Item leggings, Item boots) {
		public List<Item> pieces() {
			return List.of(helmet, chestplate, leggings, boots);
		}
	}

	private static ArmorSet armorSet(String name, boolean umbrita, boolean bow) {
		int durability = umbrita ? 24 : 18;
		ArmorMaterial material = new ArmorMaterial(
				durability,
				umbrita ? UMBRITA_DEFENSE : ONIRITA_DEFENSE,
				umbrita ? 18 : 15,
				SoundEvents.ARMOR_EQUIP_IRON,
				umbrita ? 2.0F : 0.0F,
				0.0F,
				umbrita ? REPAIRS_UMBRITA : REPAIRS_ONIRITA,
				ResourceKey.create(EquipmentAssets.ROOT_ID, SteelAndBlood.id(name)));
		float bonus = umbrita ? 0.50F : 0.25F;
		Component tooltip = Component.translatable("tooltip.sab.set_" + (bow ? "bow" : "sword"), Math.round(bonus * 100))
				.withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false));

		return new ArmorSet(bonus, bow,
				armorPiece(name + "_helmet", material, ArmorType.HELMET, durability, tooltip),
				armorPiece(name + "_chestplate", material, ArmorType.CHESTPLATE, durability, tooltip),
				armorPiece(name + "_leggings", material, ArmorType.LEGGINGS, durability, tooltip),
				armorPiece(name + "_boots", material, ArmorType.BOOTS, durability, tooltip));
	}

	private static Item armorPiece(String name, ArmorMaterial material, ArmorType type, int durability, Component tooltip) {
		return register(name, Item::new, new Item.Properties()
				.humanoidArmor(material, type)
				.durability(type.getDurability(durability))
				.component(DataComponents.LORE, new ItemLore(List.of(tooltip))));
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
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
				.register(tab -> {
					tab.accept(FORGE_EYE);
					tab.accept(TEDDY_BUTTON);
					tab.accept(DRAIN_PLUG);
					tab.accept(CASTLE_FLAG);
				});
		PatchworkBlanketItem.initialize();
		LakeItems.initialize();
		SandBucketItem.initialize();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> {
			tab.accept(ONIRITA_INGOT);
			tab.accept(UMBRITA_INGOT);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> {
			tab.accept(ONIRITA_PICKAXE);
			tab.accept(UMBRITA_PICKAXE);
			tab.accept(PATCHWORK_BLANKET);
			HATS.forEach(tab::accept);
			COGS.forEach(tab::accept);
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
			ARMOR_SETS.forEach(set -> set.pieces().forEach(tab::accept));
		});
	}
}
