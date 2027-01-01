package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.BigorninhaEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.PapaSonhosEntity;
import com.steelandblood.item.BattleItems;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.CaveKeepers;

/** Armas, ferramentas e armaduras em 3D, e o nível a mais de encantamento. */
public class ModelosClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private BlockPos base;
	private String film;
	private int frame;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.fov().set(70);
			client.options.renderDistance().set(8);
			client.getSoundManager().addListener((sound, events, range, silent) -> {
				if (film != null) {
					double far = sound.isRelative() || client.player == null ? 0 : client.gameRenderer.mainCamera().position().distanceTo(new Vec3(sound.getX(), sound.getY(), sound.getZ()));
					log(String.format(Locale.ROOT, "SOM %s %d %s %.3f %.2f %.1f %.1f", film, frame, sound.getIdentifier(), sound.getPitch(), sound.getVolume(), far, range));
				}
			});
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(60);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:show_advancement_messages false");
			server.runCommand("gamerule minecraft:natural_health_regeneration false");
			server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("time set 6000");
			base = server.computeOnServer(s -> player(s).blockPosition());
			server.runCommand("fill ~-14 ~-1 ~-14 ~14 ~-1 ~14 minecraft:deepslate_tiles");
			recipes();
			tools();
			anvil();
			table();
			stands();
			inventory();
			hands();
			films();
		}

		log("FIM falhas=" + failures.size());

		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("; ", failures));
		}
	}

	// ---------- ajudas

	private static void log(String message) {
		System.out.println("SABTEST " + message);
	}

	private void check(String name, boolean ok, String detail) {
		log((ok ? "OK    " : "FALHA ") + name + " (" + detail + ")");

		if (!ok) {
			failures.add(name + " " + detail);
		}
	}

	private void near(String name, double value, double wanted, double slack) {
		check(name, Math.abs(value - wanted) <= slack, String.format(Locale.ROOT, "%.2f, esperado %.2f", value, wanted));
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static ServerLevel level(MinecraftServer s) {
		return player(s).level();
	}

	private void tp(double x, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(), base.getZ() + z, yaw, pitch));
	}

	private void photo(String name) {
		context.takeScreenshot(name);
		log("foto " + name);
	}

	private void tick() {
		context.waitTicks(1);

		if (film != null) {
			String name = String.format("%05d_%s-%04d.png", 10000 + frame, film, frame++);
			context.runOnClient(client -> net.minecraft.client.Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
				try (image) {
					image.writeToFile(client.gameDirectory.toPath().resolve("screenshots").resolve(name));
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			}));
		}
	}

	private void ticks(int n) {
		for (int i = 0; i < n; i++) {
			tick();
		}
	}

	private void film(String name) {
		context.runOnClient(client -> new java.io.File(client.gameDirectory, "screenshots").mkdirs());
		film = name;
		frame = 0;
	}

	private void camera(CameraType type) {
		context.runOnClient(client -> client.options.setCameraType(type));
	}

	private void hold(Item item) {
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item)));
		context.waitTicks(16);
	}

	private void wear(ModItems.ArmorSet set) {
		server.runOnServer(s -> {
			EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

			for (int i = 0; i < 4; i++) {
				player(s).setItemSlot(slots[i], set == null ? ItemStack.EMPTY : new ItemStack(set.pieces().get(i)));
			}
		});
		context.waitTicks(25);
	}

	private void health(float value) {
		server.runOnServer(s -> {
			player(s).setHealth(value);
			player(s).setInvulnerableTime(0);
			player(s).getFoodData().setFoodLevel(10);
		});
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private void clear() {
		server.runCommand("kill @e[tag=alvo]");
		server.runCommand("kill @e[type=item]");
		context.waitTicks(25);
		server.runCommand("kill @e[type=item]");
	}

	/** Um monstro parado, sem armadura, com vida de sobra. */
	private void dummy(String tag, double x, double z, int life) {
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:husk %.2f %d %.2f {NoAI:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"alvo\",\"%s\"],"
				+ "Health:%df,attributes:[{id:\"minecraft:max_health\",base:%d},{id:\"minecraft:armor\",base:0}]}",
				base.getX() + x, base.getY(), base.getZ() + z, tag, life, life));
	}

	private static LivingEntity find(MinecraftServer s, String tag) {
		for (Entity entity : level(s).getAllEntities()) {
			if (entity.entityTags().contains(tag) && entity instanceof LivingEntity living) {
				return living;
			}
		}

		return null;
	}

	private float life(String tag) {
		return server.computeOnServer(s -> find(s, tag) == null ? -1F : find(s, tag).getHealth());
	}

	private boolean burning(String tag) {
		return server.computeOnServer(s -> find(s, tag) != null && find(s, tag).isOnFire());
	}

	private void hit() {
		context.getInput().pressKey(options -> options.keyAttack);
	}

	private double attack() {
		return server.computeOnServer(s -> player(s).getAttributeValue(Attributes.ATTACK_DAMAGE));
	}

	// ---------- provas

	private static final List<String> MINERALS = List.of("onirita", "umbrita");

	private void recipes() {
		List<String> names = new ArrayList<>();
		MINERALS.forEach(k -> List.of("axe", "shovel", "hoe").forEach(t -> names.add(k + "_" + t)));
		List<String> missing = server.computeOnServer(s -> names.stream().filter(name -> s.getRecipeManager()
				.byKey(ResourceKey.create(Registries.RECIPE, SteelAndBlood.id(name))).isEmpty()).toList());
		check("as 6 receitas das ferramentas existem", missing.isEmpty(), "faltam " + missing);
	}

	/** Usa a ferramenta num bloco, como o botão direito. */
	private String use(Item tool, String block, int up) {
		server.runCommand("setblock ~ ~" + up + " ~-3 " + block);
		return server.computeOnServer(s -> {
			BlockPos pos = base.offset(0, up, -3);
			player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
			player(s).getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(player(s), InteractionHand.MAIN_HAND,
					new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), net.minecraft.core.Direction.UP, pos, false)));
			return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level(s).getBlockState(pos).getBlock()).getPath();
		});
	}

	private void tools() {
		server.runCommand("gamemode survival @p");
		tp(0.5, 0.5, 180, 20);
		String[] axe = { "stripped_oak_log", "dirt_path", "farmland" };

		for (int i = 0; i < 2; i++) {
			String name = MINERALS.get(i);
			List<Item> set = ModItems.NEW_TOOLS.subList(i * 3, i * 3 + 3);
			String log = use(set.get(0), "minecraft:oak_log", 0);
			check("machado de " + name + " descasca tronco", log.equals(axe[0]), log);
			String path = use(set.get(1), "minecraft:grass_block", 0);
			check("pá de " + name + " faz caminho", path.equals(axe[1]), path);
			String farm = use(set.get(2), "minecraft:grass_block", 0);
			check("enxada de " + name + " ara a terra", farm.equals(axe[2]), farm);
			hold(set.get(0));
			near("machado de " + name + ": dano", attack(), i == 0 ? 10.8 : 14.04, 0.01);
			hold(set.get(1));
			near("pá de " + name + ": dano", attack(), i == 0 ? 5.4 : 7.02, 0.01);
			check("ferramentas de " + name + " aceitam encantamento", set.stream().allMatch(item -> server.computeOnServer(s ->
					new ItemStack(item).isEnchantable() && enchant(s, "efficiency").value().canEnchant(new ItemStack(item)))), "eficiência");
		}

		server.runCommand("setblock ~ ~ ~-3 minecraft:air");
	}

	private static net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchant(MinecraftServer s, String name) {
		return s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(ResourceKey.create(Registries.ENCHANTMENT,
				net.minecraft.resources.Identifier.withDefaultNamespace(name)));
	}

	private int combine(Item item, String name, int level, boolean book) {
		return server.computeOnServer(s -> {
			var menu = new net.minecraft.world.inventory.AnvilMenu(1, player(s).getInventory(),
					net.minecraft.world.inventory.ContainerLevelAccess.create(level(s), base));
			ItemStack left = new ItemStack(item);
			left.enchant(enchant(s, name), level);
			ItemStack right = book ? net.minecraft.world.item.enchantment.EnchantmentHelper.createBook(
					new net.minecraft.world.item.enchantment.EnchantmentInstance(enchant(s, name), level)) : left.copy();
			menu.getSlot(0).set(left);
			menu.getSlot(1).set(right);
			return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(enchant(s, name), menu.getSlot(2).getItem());
		});
	}

	private void anvil() {
		near("bigorna: Afiação V + V na espada de Umbrita dá VI", combine(ModItems.UMBRITA_SWORD, "sharpness", 5, false), 6, 0);
		near("e com livro também", combine(ModItems.STORM_STING, "sharpness", 5, true), 6, 0);
		near("mas VI + VI não passa de VI", combine(ModItems.UMBRITA_SWORD, "sharpness", 6, false), 6, 0);
		near("Proteção IV + IV na armadura dá V", combine(ModItems.ANVIL.chestplate(), "protection", 4, false), 5, 0);
		near("Eficiência V + V no machado dá VI", combine(ModItems.ONIRITA_AXE, "efficiency", 5, false), 6, 0);
		near("Força V + V no arco dá VI", combine(ModItems.STORM_BOW, "power", 5, false), 6, 0);
		near("espada de diamante continua em V", combine(Items.DIAMOND_SWORD, "sharpness", 5, false), 5, 0);
		near("Remendo continua em I", combine(ModItems.UMBRITA_SWORD, "mending", 1, true), 1, 0);
	}

	/** Quantos encantamentos passam do limite em muitas mesas de nível 30. */
	private int over(Item item) {
		return server.computeOnServer(s -> {
			var tag = net.minecraft.tags.EnchantmentTags.IN_ENCHANTING_TABLE;
			int count = 0;

			for (int seed = 0; seed < 600; seed++) {
				for (var one : net.minecraft.world.item.enchantment.EnchantmentHelper.selectEnchantment(net.minecraft.util.RandomSource.create(seed),
						new ItemStack(item), 30, s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(tag).stream())) {
					int max = one.enchantment().value().getMaxLevel();
					count += one.level() == max + 1 ? 1 : one.level() > max ? 10000 : 0;
				}
			}

			return count;
		});
	}

	private void table() {
		int ours = over(ModItems.UMBRITA_SWORD);
		check("na mesa, às vezes sai um nível acima", ours > 10 && ours < 600, ours + " em 600");
		int vanilla = over(Items.DIAMOND_SWORD);
		check("item comum não muda na mesa", vanilla == 0, vanilla + " em 600");
	}

	// ---------- fotos

	private static final String[] TAGS = { "um", "dois", "tres", "quatro", "cinco", "seis" };

	private void stand(String tag, double x, double z, ModItems.ArmorSet set, Item main, Item off) {
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:armor_stand %.2f %d %.2f {ShowArms:1b,NoBasePlate:1b,Tags:[\"alvo\",\"%s\"],"
				+ "Pose:{RightArm:[-38f,0f,12f],LeftArm:[-38f,0f,-12f]}}", base.getX() + x, base.getY(), base.getZ() + z, tag));
		server.runOnServer(s -> {
			LivingEntity stand = find(s, tag);
			EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

			for (int i = 0; i < 4; i++) {
				stand.setItemSlot(slots[i], new ItemStack(set.pieces().get(i)));
			}

			stand.setItemSlot(EquipmentSlot.MAINHAND, main == null ? ItemStack.EMPTY : new ItemStack(main));
			stand.setItemSlot(EquipmentSlot.OFFHAND, off == null ? ItemStack.EMPTY : new ItemStack(off));
		});
	}

	private void turn(float yaw) {
		server.runOnServer(s -> {
			for (String tag : TAGS) {
				if (find(s, tag) instanceof ArmorStand stand) {
					stand.setYRot(yaw);
					stand.setYHeadRot(yaw);
					stand.setYBodyRot(yaw);
				}
			}
		});
	}

	private void trio(String name, int from) {
		List<ModItems.ArmorSet> sets = List.of(ModItems.JADE, ModItems.ARCHER, ModItems.KNIGHT, ModItems.REAPER, ModItems.DIVER, ModItems.ANVIL);
		Item[] main = { ModItems.ONIRITA_SWORD, ModItems.ONIRITA_AXE, ModItems.UMBRITA_SWORD, ModItems.UMBRITA_AXE, ModItems.STORM_STING, ModItems.EMBER_SPINE };
		Item[] off = { ModItems.ONIRITA_PICKAXE, ModItems.ONIRITA_BOW, ModItems.UMBRITA_PICKAXE, ModItems.UMBRITA_BOW, ModItems.STORM_BOW, ModItems.NIGHTMARE_CLAW };
		server.runCommand("gamemode spectator @p");
		tp(0.5, 1.3, 180, 6);

		for (int i = 0; i < 2; i++) {
			stand(TAGS[i], i * 2.4 - 0.7, -1.6, sets.get(from + i), main[from + i], off[from + i]);
		}

		turn(0);
		context.waitTicks(30);
		photo("a" + name + "1-frente");
		turn(155);
		context.waitTicks(8);
		photo("a" + name + "2-costas");
		film("v" + name);

		for (int i = 0; i < 90; i++) {
			turn(i * 4F);
			tick();
		}

		film = null;
		clear();
	}

	private void stands() {
		trio("onirita", 0);
		trio("umbrita", 2);
		trio("mobs", 4);
		// no escuro, e com encantamento
		server.runCommand("gamemode spectator @p");
		tp(0.5, 1.3, 180, 6);
		stand("um", -0.7, -1.6, ModItems.KNIGHT, ModItems.UMBRITA_SWORD, null);
		stand("dois", 1.7, -1.6, ModItems.JADE, ModItems.ONIRITA_SWORD, null);
		turn(0);
		server.runCommand("time set 18000");
		context.waitTicks(30);
		photo("b1-no-escuro");
		server.runCommand("time set 6000");
		server.runOnServer(s -> {
			for (String tag : List.of("um", "dois")) {
				for (EquipmentSlot slot : EquipmentSlot.values()) {
					find(s, tag).getItemBySlot(slot).enchant(enchant(s, "unbreaking"), 4);
				}
			}
		});
		context.waitTicks(30);
		photo("b2-encantado");
		clear();
	}

	private static List<Item> weapons() {
		List<Item> list = new ArrayList<>(List.of(ModItems.ONIRITA_SWORD, ModItems.ONIRITA_BOW, ModItems.ONIRITA_PICKAXE, ModItems.ONIRITA_AXE,
				ModItems.ONIRITA_SHOVEL, ModItems.ONIRITA_HOE, ModItems.UMBRITA_SWORD, ModItems.UMBRITA_BOW, ModItems.UMBRITA_PICKAXE,
				ModItems.UMBRITA_AXE, ModItems.UMBRITA_SHOVEL, ModItems.UMBRITA_HOE, ModItems.STORM_STING, ModItems.NIGHTMARE_CLAW,
				ModItems.EMBER_SPINE, ModItems.STORM_BOW));
		return list;
	}

	private void inventory() {
		server.runCommand("gamemode survival @p");
		tp(0.5, 2.5, 180, 0);
		server.runOnServer(s -> {
			player(s).getInventory().clearContent();
			int i = 0;

			for (Item item : weapons()) {
				player(s).getInventory().setItem(i++, new ItemStack(item));
			}

			ItemStack best = new ItemStack(ModItems.UMBRITA_SWORD);
			best.enchant(enchant(s, "sharpness"), 6);
			best.enchant(enchant(s, "unbreaking"), 4);
			player(s).getInventory().setItem(27, best);
		});
		wear(ModItems.REAPER);
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		photo("c1-inventario");
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(5);
		// na moldura e no chão
		server.runCommand("gamemode spectator @p");
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:quartz_block", base.getX() - 4, base.getY(), base.getZ() - 3,
				base.getX() + 4, base.getY() + 3, base.getZ() - 3));
		List<Item> list = weapons();
		int i = 0;

		for (int y = 3; y >= 0; y--) {
			for (int x = -2; x <= 2 && i < list.size(); x++) {
				String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(list.get(i++)).toString();
				server.runCommand("summon minecraft:item_frame " + (base.getX() + x) + " " + (base.getY() + y) + " " + (base.getZ() - 2)
						+ " {Facing:3b,Tags:[\"alvo\"],Item:{id:\"" + id + "\",count:1}}");
			}
		}

		tp(0.5, 1.6, 180, -4);
		context.waitTicks(25);
		photo("c2-molduras");
		clear();
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", base.getX() - 4, base.getY(), base.getZ() - 3,
				base.getX() + 4, base.getY() + 3, base.getZ() - 3));
	}

	private void hands() {
		server.runCommand("gamemode survival @p");
		tp(0.5, 2.5, 180, 0);
		wear(null);

		for (Item item : weapons()) {
			hold(item);
			photo("d-" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath());
		}

		server.runOnServer(s -> player(s).getInventory().add(new ItemStack(Items.ARROW, 64)));
		int n = 0;

		for (Item item : List.of(ModItems.STORM_BOW, ModItems.ONIRITA_BOW, ModItems.UMBRITA_BOW)) {
			hold(item);
			context.getInput().holdKey(options -> options.keyUse);
			context.waitTicks(25);
			photo("e" + n + "-arco-puxado");
			camera(CameraType.THIRD_PERSON_FRONT);
			context.waitTicks(3);
			photo("e" + n++ + "-arco-puxado-fora");
			camera(CameraType.FIRST_PERSON);
			context.getInput().releaseKey(options -> options.keyUse);
			context.waitTicks(10);
		}

		ModItems.ArmorSet[] sets = { ModItems.JADE, ModItems.KNIGHT, ModItems.DIVER };
		Item[] items = { ModItems.ONIRITA_AXE, ModItems.UMBRITA_SWORD, ModItems.STORM_STING };

		for (int i = 0; i < 3; i++) {
			wear(sets[i]);
			hold(items[i]);
			camera(CameraType.THIRD_PERSON_FRONT);
			context.waitTicks(5);
			photo("f" + i + "-vestido-frente");
			camera(CameraType.THIRD_PERSON_BACK);
			context.waitTicks(5);
			photo("f" + i + "-vestido-costas");
			camera(CameraType.FIRST_PERSON);
		}
	}

	/** Andando e batendo, para ver as peças acompanharem o corpo. */
	private void films() {
		ModItems.ArmorSet[] sets = { ModItems.KNIGHT, ModItems.ANVIL };
		Item[] items = { ModItems.UMBRITA_AXE, ModItems.EMBER_SPINE };

		for (int i = 0; i < 2; i++) {
			wear(sets[i]);
			hold(items[i]);
			tp(-3.5, -1.5, -90, 0);
			camera(CameraType.THIRD_PERSON_BACK);
			Vec3 zero = new Vec3(base.getX(), base.getY(), base.getZ());
			FilmCamera.look(zero.add(0.5, 1.9, 3.4), zero.add(0.5, 1.0, -1.5));
			context.waitTicks(10);
			film("vandando" + i);
			context.getInput().holdKey(options -> options.keyUp);

			for (int t = 0; t < 36; t++) {
				if (t % 12 == 4) {
					hit();
				}

				tick();
			}

			context.getInput().releaseKey(options -> options.keyUp);
			film = null;
			FilmCamera.at = null;
			camera(CameraType.FIRST_PERSON);
		}
	}
}
