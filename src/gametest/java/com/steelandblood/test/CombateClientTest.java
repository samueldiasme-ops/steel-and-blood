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

/** Armas e armaduras feitas com o que os mobs soltam. */
public class CombateClientTest implements FabricClientGameTest {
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
			stands();
			sting();
			claw();
			spine();
			bow();
			diver();
			anvil();
			drops();
			cave();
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

	private void recipes() {
		List<String> names = new ArrayList<>(List.of("storm_sting", "nightmare_claw", "ember_spine", "storm_bow"));

		for (String set : List.of("diver", "anvil")) {
			for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
				names.add(set + "_" + piece);
			}
		}

		List<String> missing = server.computeOnServer(s -> names.stream().filter(name -> s.getRecipeManager()
				.byKey(ResourceKey.create(Registries.RECIPE, SteelAndBlood.id(name))).isEmpty()).toList());
		check("as 12 receitas existem", missing.isEmpty(), "faltam " + missing);
	}

	private void stand(String tag, double x, ModItems.ArmorSet set, Item main, Item off) {
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:armor_stand %.2f %d %.2f {ShowArms:1b,NoBasePlate:1b,Tags:[\"alvo\",\"%s\"],"
				+ "Pose:{RightArm:[-35f,0f,8f],LeftArm:[-35f,0f,-8f]}}", base.getX() + x, base.getY(), base.getZ() - 1.5, tag));
		server.runOnServer(s -> {
			LivingEntity stand = find(s, tag);
			stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(set.helmet()));
			stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(set.chestplate()));
			stand.setItemSlot(EquipmentSlot.LEGS, new ItemStack(set.leggings()));
			stand.setItemSlot(EquipmentSlot.FEET, new ItemStack(set.boots()));
			stand.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(main));
			stand.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(off));
		});
	}

	private void turn(float yaw) {
		server.runOnServer(s -> {
			for (String tag : List.of("um", "dois")) {
				if (find(s, tag) instanceof ArmorStand stand) {
					stand.setYRot(yaw);
					stand.setYHeadRot(yaw);
					stand.setYBodyRot(yaw);
				}
			}
		});
	}

	private void stands() {
		server.runCommand("gamemode spectator @p");
		tp(0.5, 0.9, 180, 8);
		stand("um", -0.6, ModItems.DIVER, ModItems.STORM_STING, ModItems.STORM_BOW);
		stand("dois", 1.6, ModItems.ANVIL, ModItems.EMBER_SPINE, ModItems.NIGHTMARE_CLAW);
		turn(0);
		context.waitTicks(30);
		photo("a1-armaduras-frente");
		turn(150);
		context.waitTicks(10);
		photo("a2-armaduras-costas");
		turn(0);
		context.waitTicks(10);
		film("varmaduras");

		for (int i = 0; i < 100; i++) {
			turn(i * 3.6F);
			tick();
		}

		film = null;
		turn(20);
		server.runCommand("time set 18000");
		context.waitTicks(30);
		photo("a3-armaduras-no-escuro");
		server.runCommand("time set 6000");
		clear();
	}

	private void sting() {
		server.runCommand("gamemode survival @p");
		tp(0.5, 2.5, 180, 8);
		hold(ModItems.STORM_STING);
		near("Ferrão: 10,8 de dano", attack(), 10.8, 0.01);
		near("Ferrão: 25% mais rápido", server.computeOnServer(s -> player(s).getAttributeValue(Attributes.ATTACK_SPEED)), 2.0, 0.01);
		dummy("um", 0.5, 0, 180);
		context.waitTicks(20);
		float before = life("um");

		for (int i = 1; i <= 4; i++) {
			hit();
			context.waitTicks(15);
		}

		near("quatro golpes sem raio", before - life("um"), 43.2, 0.3);
		check("quatro golpes guardados", server.computeOnServer(s -> BattleItems.stings(player(s))) == 4, "");
		photo("b1-ferrao-carregado");
		before = life("um");
		hit();
		context.waitTicks(3);
		photo("b2-ferrao-raio");
		context.waitTicks(12);
		near("no quinto cai o raio: mais 6", before - life("um"), 16.8, 0.3);
		// clicar sem parar não junta raio
		for (int i = 0; i < 6; i++) {
			hit();
			context.waitTicks(3);
		}

		check("golpe fraco não conta", server.computeOnServer(s -> BattleItems.stings(player(s))) <= 1,
				"guardados " + server.computeOnServer(s -> BattleItems.stings(player(s))));
		server.runOnServer(s -> find(s, "um").setHealth(180));
		clear();
	}

	private void claw() {
		tp(0.5, 2.5, 180, 8);
		hold(ModItems.NIGHTMARE_CLAW);
		near("Garra: 10,8 de dano", attack(), 10.8, 0.01);
		dummy("um", 0.5, 0, 180);
		context.waitTicks(30);
		health(10);
		float before = life("um");
		hit();
		context.waitTicks(18);
		near("de dia, dano normal", before - life("um"), 10.8, 0.2);
		near("cada golpe cura meio coração", health(), 11, 0.01);
		server.runCommand("time set 18000");
		context.waitTicks(45);
		check("à noite o olho acende", server.computeOnServer(s -> player(s).getMainHandItem().has(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA)), "");
		before = life("um");
		hit();
		context.waitTicks(3);
		photo("c1-garra-a-noite");
		context.waitTicks(15);
		near("à noite, 20% a mais", before - life("um"), 12.96, 0.2);
		near("e cura de novo", health(), 12, 0.01);
		server.runCommand("time set 6000");
		context.waitTicks(25);
		check("de dia ele apaga", server.computeOnServer(s -> !player(s).getMainHandItem().has(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA)), "");
		clear();
	}

	private void spine() {
		tp(0.5, 2.5, 180, 8);
		hold(ModItems.EMBER_SPINE);
		near("Espinha: 12,15 de dano", attack(), 12.15, 0.01);
		near("Espinha: 15% mais lenta", server.computeOnServer(s -> player(s).getAttributeValue(Attributes.ATTACK_SPEED)), 1.36, 0.01);
		dummy("um", 0.5, 0, 150);
		dummy("dois", 2.4, -0.4, 150);
		dummy("tres", -1.6, -0.6, 150);
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:cow %.2f %d %.2f {NoAI:1b,Silent:1b,Tags:[\"alvo\",\"vaca\"]}",
				base.getX() + 0.5, base.getY(), base.getZ() - 2.2));
		context.waitTicks(30);
		float cow = life("vaca");
		hit();
		context.waitTicks(2);
		photo("d1-espinha-varre");
		check("o alvo pega fogo", burning("um"), "");
		check("os vizinhos também", burning("dois") && burning("tres"), "");
		near("vizinho leva metade do golpe", 150 - life("dois"), 6.07, 1.1);
		near("o alvo leva o golpe inteiro", 150 - life("um"), 12.15, 1.1);
		check("a vaca não se machuca", life("vaca") == cow && !burning("vaca"), "vida " + life("vaca"));
		context.waitTicks(100);
		check("o fogo dura 4 segundos", !burning("um") && life("um") < 150 - 14, "vida " + life("um"));
		clear();
	}

	private void shoot(int pull) {
		context.getInput().holdKey(options -> options.keyUse);
		ticks(pull);
		context.getInput().releaseKey(options -> options.keyUse);
	}

	private void bow() {
		tp(0.5, 9, 180, 2);
		hold(ModItems.STORM_BOW);
		server.runOnServer(s -> player(s).getInventory().add(new ItemStack(Items.ARROW, 64)));
		dummy("um", 0.5, 0, 150);
		dummy("dois", 3, -1, 150);
		dummy("tres", -2.2, -1, 150);
		dummy("quatro", 1.5, -3, 150);
		dummy("longe", 0.5, -9, 150);
		context.waitTicks(20);
		shoot(8);
		context.waitTicks(20);
		check("com a corda a meio, sem faísca", life("dois") == 150 && life("tres") == 150, "vida " + life("dois"));
		context.waitTicks(10);
		server.runOnServer(s -> find(s, "um").setHealth(150));
		context.getInput().holdKey(options -> options.keyUse);
		context.waitTicks(25);
		photo("e1-arco-puxado");
		context.getInput().releaseKey(options -> options.keyUse);
		int wait = 0;

		while (life("um") == 150 && wait++ < 30) {
			context.waitTick();
		}

		photo("e2-arco-faiscas");
		context.waitTicks(4);
		check("a flecha acerta", life("um") < 150 - 8, "tirou " + (150 - life("um")));
		near("faísca no primeiro vizinho", 150 - life("dois"), 4, 0.01);
		near("faísca no segundo", 150 - life("tres"), 4, 0.01);
		near("faísca no terceiro", 150 - life("quatro"), 4, 0.01);
		check("quem está longe escapa", life("longe") == 150, "vida " + life("longe"));
		clear();
		server.runCommand("kill @e[type=arrow]");
	}

	private double swim() {
		tp(-9.5, 12, 180, 0);
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %d %.2f 180 0", base.getX() + 24.5, base.getY() + 3, base.getZ() + 11.5));
		context.waitTicks(10);
		double start = server.computeOnServer(s -> player(s).getZ());
		context.getInput().holdKey(options -> options.keySprint);
		context.getInput().holdKey(options -> options.keyUp);
		ticks(40);
		context.getInput().releaseKey(options -> options.keyUp);
		context.getInput().releaseKey(options -> options.keySprint);
		return start - server.computeOnServer(s -> player(s).getZ());
	}

	private void diver() {
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:dark_prismarine", base.getX() + 19, base.getY() - 1, base.getZ() - 14,
				base.getX() + 30, base.getY() + 8, base.getZ() + 14));
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:water", base.getX() + 20, base.getY(), base.getZ() - 13,
				base.getX() + 29, base.getY() + 7, base.getZ() + 13));
		hold(ModItems.STORM_STING);
		wear(null);
		double plain = swim();
		server.runOnServer(s -> player(s).setAirSupply(300));
		photo("f1-agua-sem-armadura");
		wear(ModItems.DIVER);
		near("Escafandrista: defesa 19", server.computeOnServer(s -> player(s).getAttributeValue(Attributes.ARMOR)), 19, 0.01);
		near("Escafandrista: +30% na espada", attack(), 10.8 * 1.3, 0.02);
		server.runOnServer(s -> player(s).setAirSupply(20));
		camera(CameraType.THIRD_PERSON_BACK);
		film("vescafandro");
		double fast = swim();
		film = null;
		photo("f2-agua-com-armadura");
		camera(CameraType.THIRD_PERSON_FRONT);
		context.waitTicks(10);
		photo("f3-escafandrista-na-agua");
		camera(CameraType.FIRST_PERSON);
		context.waitTicks(5);
		photo("f4-visao-na-agua");
		check("nada mais rápido", fast > plain * 1.3, String.format(Locale.ROOT, "%.1f contra %.1f blocos em 2 s", fast, plain));
		check("não falta ar", server.computeOnServer(s -> player(s).getAirSupply() == player(s).getMaxAirSupply()), "");
		check("enxerga no fundo", server.computeOnServer(s -> player(s).hasEffect(MobEffects.NIGHT_VISION)), "");
		tp(0.5, 2.5, 180, 8);
		context.waitTicks(10);
		check("fora da água a visão passa", server.computeOnServer(s -> !player(s).hasEffect(MobEffects.NIGHT_VISION)), "");
		near("e a velocidade volta", server.computeOnServer(s -> player(s).getAttributeValue(Attributes.MOVEMENT_SPEED)), 0.1, 0.001);
		server.runOnServer(s -> player(s).setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY));
		context.waitTicks(5);
		near("faltando uma peça, sem bônus", attack(), 10.8, 0.02);
	}

	private void anvil() {
		wear(ModItems.ANVIL);
		near("Bigorna Viva: defesa 20", server.computeOnServer(s -> player(s).getAttributeValue(Attributes.ARMOR)), 20, 0.01);
		near("Bigorna Viva: dano igual", attack(), 10.8, 0.02);
		health(20);
		server.runOnServer(s -> player(s).hurtServer(level(s), player(s).damageSources().magic(), 10));
		near("leva 20% menos dano", 20 - health(), 8, 0.05);
		dummy("um", 0.5, 0.6, 100);
		context.waitTicks(20);
		health(20);
		Vec3 before = server.computeOnServer(s -> player(s).position());
		server.runOnServer(s -> player(s).hurtServer(level(s), player(s).damageSources().mobAttack(find(s, "um")), 12));
		context.waitTicks(8);
		double moved = server.computeOnServer(s -> player(s).position().distanceTo(before));
		near("ninguém empurra", moved, 0, 0.02);
		check("quem bate pega fogo", burning("um"), "");
		tp(0.5, 3.4, 180, 4);
		camera(CameraType.THIRD_PERSON_FRONT);
		context.waitTicks(6);
		photo("g1-bigorna-viva-frente");
		camera(CameraType.THIRD_PERSON_BACK);
		context.waitTicks(6);
		photo("g2-bigorna-viva-costas");
		camera(CameraType.FIRST_PERSON);
		wear(null);
		context.waitTicks(60);
		check("sem a armadura a proteção acaba", server.computeOnServer(s -> !player(s).hasEffect(MobEffects.RESISTANCE)), "");
		clear();
	}

	private int dropped(EntityType<? extends Mob> type, Item item, int count, java.util.function.Consumer<Mob> setup) {
		server.runCommand("kill @e[type=item]");
		server.runCommand("gamemode creative @p");
		server.runOnServer(s -> {
			for (int i = 0; i < count; i++) {
				Mob mob = type.create(level(s), EntitySpawnReason.COMMAND);
				mob.snapTo(base.getX() + 0.5, base.getY() + 1, base.getZ() - 8.5, 0, 0);
				setup.accept(mob);
				level(s).addFreshEntity(mob);
				mob.hurtServer(level(s), player(s).damageSources().genericKill(), 10000);
			}
		});
		context.waitTicks(4);
		int total = server.computeOnServer(s -> {
			int sum = 0;

			for (Entity entity : level(s).getAllEntities()) {
				if (entity instanceof ItemEntity drop && drop.getItem().is(item)) {
					sum += drop.getItem().getCount();
				}
			}

			return sum;
		});
		context.waitTicks(110);
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(5);
		return total;
	}

	private void range(String name, int value, int min, int max) {
		check(name, value >= min && value <= max, value + ", entre " + min + " e " + max);
	}

	private void drops() {
		tp(0.5, 9, 180, 4);
		range("40 esqueletos soltam Osso em Brasa", dropped(ModEntities.SKELETON_GUARD, ModItems.EMBER_BONE, 40, mob -> { }), 42, 68);
		range("40 Bigorninhas soltam Casca", dropped(ModEntities.BIGORNINHA, ModItems.ANVIL_SHELL, 40, mob -> { }), 9, 31);
		range("40 Papa-Sonhos soltam Fio", dropped(ModEntities.PAPA_SONHOS, ModItems.NIGHTMARE_THREAD, 40, mob -> { }), 42, 75);
		range("40 Guardas-Chuvas soltam Vareta", dropped(ModEntities.UMBRELLA, ModItems.ELECTRIC_RIB, 40, mob -> { }), 9, 31);
		range("40 Marujos soltam Vidro", dropped(ModEntities.SAILOR, ModItems.SEA_GLASS, 40, mob -> { }), 9, 31);
		server.runOnServer(s -> {
			int i = 0;

			for (Item item : ModItems.DROPS) {
				player(s).getInventory().setItem(i++, new ItemStack(item, 3));
			}

			for (Item item : List.of(ModItems.STORM_STING, ModItems.NIGHTMARE_CLAW, ModItems.EMBER_SPINE, ModItems.STORM_BOW)) {
				player(s).getInventory().setItem(i++, new ItemStack(item));
			}

			for (ModItems.ArmorSet set : List.of(ModItems.DIVER, ModItems.ANVIL)) {
				for (Item item : set.pieces()) {
					player(s).getInventory().setItem(i++, new ItemStack(item));
				}
			}
		});
		server.runCommand("gamemode survival @p");
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		photo("h1-itens-no-inventario");
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(5);
	}

	private int keepers(MinecraftServer s) {
		return level(s).getEntities(ModEntities.BIGORNINHA, one -> one.isAlive() && !one.isTame()).size()
				+ level(s).getEntities(ModEntities.SKELETON_GUARD, LivingEntity::isAlive).size();
	}

	/** Na caverna de verdade, quem morre volta depois. */
	private void cave() {
		server.runCommand("gamemode spectator @p");
		server.runCommand("execute as @p run sab quadro");
		context.waitTicks(60);
		server.runCommand("execute in sab:quadro run tp @p 605.5 75 575.5");
		server.runCommand("gamemode creative @p");
		server.runOnServer(s -> {
			player(s).getAbilities().flying = true;
			player(s).onUpdateAbilities();
		});
		context.waitTicks(200);
		int first = server.computeOnServer(this::keepers);
		check("há mobs na caverna", first > 0, first + " mobs");
		int none = server.computeOnServer(s -> CaveKeepers.check(level(s), 0));
		check("com todos vivos, ninguém nasce a mais", none == 0, "nasceram " + none);
		server.runOnServer(s -> {
			for (BigorninhaEntity one : List.copyOf(level(s).getEntities(ModEntities.BIGORNINHA, e -> true))) {
				one.discard();
			}

			level(s).getEntities(ModEntities.SKELETON_GUARD, e -> true).forEach(Entity::discard);
		});
		context.waitTicks(5);
		int early = server.computeOnServer(s -> CaveKeepers.check(level(s), CaveKeepers.REST));
		check("antes de 10 minutos, ninguém volta", early == 0, "voltaram " + early);
		int back = server.computeOnServer(s -> CaveKeepers.check(level(s), 0));
		context.waitTicks(5);
		int now = server.computeOnServer(this::keepers);
		check("depois do tempo, eles voltam", back > 0 && now == back, back + " voltaram de " + first);
		int again = server.computeOnServer(s -> CaveKeepers.check(level(s), 0));
		check("e não nasce um a mais", again == 0, "nasceram " + again);
	}

	// ---------- vídeos, no reino, com a câmera de lado

	/** Um chão plano perto do ponto, fora das áreas de chefe. */
	private BlockPos flat(int cx, int cz, int from, boolean night) {
		server.runCommand("execute in sab:quadro run tp @p " + cx + " 110 " + cz);
		context.waitTicks(140);
		return server.computeOnServer(s -> {
			ServerLevel level = level(s);
			var top = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING;

			for (int r = from; r < from + 90; r += 3) {
				for (int k = 0; k < 24; k++) {
					int x = cx + (int) (Math.cos(k * Math.PI / 12) * r);
					int z = cz + (int) (Math.sin(k * Math.PI / 12) * r);

					if (!level.hasChunk(x >> 4, z >> 4)) {
						continue;
					}

					int y = level.getHeight(top, x, z);
					boolean ok = !com.steelandblood.world.BossAreas.contains(level, new BlockPos(x, y, z))
							&& (!night || com.steelandblood.world.EndlessNight.night(new Vec3(x, y, z)) > 0.95F);

					for (int dx = -7; dx <= 7 && ok; dx++) {
						for (int dz = -7; dz <= 7 && ok; dz++) {
							ok = Math.abs(level.getHeight(top, x + dx, z + dz) - y) <= 1
									&& level.getFluidState(new BlockPos(x + dx, y - 1, z + dz)).isEmpty();
						}
					}

					if (ok) {
						return new BlockPos(x, y, z);
					}
				}
			}

			return null;
		});
	}

	private void ktp(double x, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(),
				base.getZ() + z, yaw, pitch));
	}

	private void foe(String tag, double x, double z) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run summon sab:esqueleto_guarda %.2f %d %.2f {NoAI:1b,Silent:1b,PersistenceRequired:1b,"
				+ "Tags:[\"alvo\",\"%s\"],Health:190f,attributes:[{id:\"minecraft:max_health\",base:190}]}",
				base.getX() + x, base.getY(), base.getZ() + z, tag));
	}

	/** Um olho invisível ao lado da luta. */
	private void eye(double x, double y, double z, double tx, double ty, double tz) {
		Vec3 way = new Vec3(tx - x, ty - y, tz - z);
		server.runCommand("execute in sab:quadro run kill @e[tag=olho]");
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run summon minecraft:armor_stand %.2f %.2f %.2f {Marker:1b,Invisible:1b,NoGravity:1b,"
				+ "Tags:[\"olho\"],Rotation:[%.1ff,%.1ff]}", base.getX() + x, base.getY() + y, base.getZ() + z,
				Math.toDegrees(Math.atan2(-way.x, way.z)), -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()))));
		context.waitTicks(8);
		int id = server.computeOnServer(s -> find(s, "olho").getId());
		context.runOnClient(client -> client.setCameraEntity(client.level.getEntity(id)));
		context.waitTicks(3);
	}

	private void strike(String tag) {
		int id = server.computeOnServer(s -> find(s, tag) == null ? -1 : find(s, tag).getId());
		context.runOnClient(client -> {
			if (client.level.getEntity(id) != null) {
				client.gameMode.attack(client.player, client.level.getEntity(id));
				client.player.swing(InteractionHand.MAIN_HAND);
			}
		});
	}

	private void back() {
		context.runOnClient(client -> client.setCameraEntity(client.player));
		server.runCommand("execute in sab:quadro run kill @e[tag=olho]");
		server.runCommand("execute in sab:quadro run kill @e[tag=alvo]");
		context.waitTicks(5);
		server.runCommand("execute in sab:quadro run kill @e[type=item]");
	}

	private void films() {
		server.runCommand("gamemode creative @p");
		base = flat(724, 222, 0, false);
		log("praia " + base);
		ktp(0.5, 2.6, 180, 0);
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:saturation 1000 1 true");
		wear(ModItems.DIVER);
		hold(ModItems.STORM_STING);
		foe("um", 0.5, 0);
		eye(5.2, 2.2, 3.2, 0.3, 1.5, 1.0);
		film("vferrao");

		for (int i = 0; i < 10; i++) {
			strike("um");
			ticks(3);

			if (i == 4) {
				photo("k1-ferrao");
			}

			ticks(10);
		}

		ticks(12);
		film = null;
		back();

		// arco
		ktp(0.5, 6.6, 180, 1);
		hold(ModItems.STORM_BOW);
		server.runOnServer(s -> player(s).getInventory().add(new ItemStack(Items.ARROW, 64)));
		foe("um", 0.5, -3);
		foe("dois", 3.4, -3.6);
		foe("tres", -2.2, -4.2);
		foe("quatro", 1.6, -6);
		eye(6.6, 2.4, 3.4, -0.2, 1.1, -1.8);
		film("varco");

		for (int i = 0; i < 4; i++) {
			shoot(24);
			ticks(5);

			if (i == 1) {
				photo("k2-arco");
			}

			ticks(12);
		}

		film = null;
		back();

		// espinha
		ktp(0.5, 2.6, 180, 0);
		wear(ModItems.ANVIL);
		hold(ModItems.EMBER_SPINE);
		foe("um", 0.5, 0);
		foe("dois", 2.7, -0.5);
		foe("tres", -1.7, -0.6);
		eye(4.6, 2.6, 5.0, 0.3, 1.1, 0.4);
		film("vespinha");

		for (int i = 0; i < 6; i++) {
			strike("um");
			ticks(4);

			if (i == 1) {
				photo("k3-espinha");
			}

			ticks(17);
		}

		film = null;
		back();

		// garra, na Noite sem Fim
		server.runCommand("gamemode creative @p");
		BlockPos bed = server.computeOnServer(s -> com.steelandblood.world.PaintedMap.get().point("cama"));
		base = flat(bed.getX(), bed.getZ(), 20, true);
		log("noite " + base);

		if (base != null) {
			ktp(0.5, 2.6, 180, 0);
			server.runCommand("gamemode survival @p");
			hold(ModItems.NIGHTMARE_CLAW);
			context.waitTicks(25);
			foe("um", 0.5, 0);
			eye(4.4, 2.0, 3.0, 0.3, 1.5, 1.2);
			health(6);
			film("vgarra");

			for (int i = 0; i < 8; i++) {
				strike("um");
				ticks(4);

				if (i == 2) {
					photo("k4-garra");
				}

				ticks(13);
			}

			film = null;
			back();
		}
	}
}
