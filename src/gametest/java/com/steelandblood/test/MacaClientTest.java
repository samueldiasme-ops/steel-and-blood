package com.steelandblood.test;

import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.tags.BlockTags;
import com.steelandblood.world.BossAreas;
import com.steelandblood.entity.LastAppleEntity;
import com.steelandblood.world.MapPatch;
import com.steelandblood.world.OakShape;
import com.steelandblood.world.PeakSpawner;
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

/** A Última Maçã: disfarce, despertar, braçada, neve, perseguição, sono, morte que vira árvore, maçãs e os bosques dos Picos. */
public class MacaClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private BlockPos base;
	private String world = "minecraft:overworld";
	private String film;
	private int frame;
	/** A câmera do filme acompanha os dois. */
	private boolean follow;
	private Vec3 aim;
	private Vec3 last;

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
			stage();
			disguise();
			wakes();
			arm();
			snow();
			chase();
			sleepsAgain();
			death();
			drops();
			film();
			peaks();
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
		server.runCommand(String.format(Locale.ROOT, "execute in " + world + " run tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(), base.getZ() + z, yaw, pitch));
	}

	private void photo(String name) {
		context.takeScreenshot(name);
		log("foto " + name);
	}

	private void tick() {
		context.waitTicks(1);

		if (follow) {
			Vec3[] two = server.computeOnServer(s -> new Vec3[] { tree(s) == null ? null : tree(s).position(), player(s).position() });
			Vec3 tree = two[0] == null ? last : two[0];
			last = tree;
			Vec3 middle = tree.lerp(two[1], Math.min(0.42, 3 / Math.max(0.1, tree.distanceTo(two[1])))).add(0, 2.9, 0);
			aim = aim == null ? middle : aim.lerp(middle, 0.09);
			FilmCamera.look(aim.add(-6.9, 0.5, 6.1), aim);
		}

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
			player(s).damageCooldownTime = 0;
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

	private void hit() {
		context.getInput().pressKey(options -> options.keyAttack);
	}

	private static LastAppleEntity tree(MinecraftServer s) {
		return level(s).getEntities(ModEntities.LAST_APPLE, g -> true).stream()
				.min(java.util.Comparator.comparingDouble(g -> g.distanceTo(player(s)))).orElse(null);
	}

	private int anim() {
		return server.computeOnServer(s -> tree(s) == null ? -1 : tree(s).animId());
	}

	/** Coloca uma no lugar; a anterior some antes. */
	private void put(double x, double z, float yaw, int anim) {
		server.runOnServer(s -> {
			level(s).getEntities(ModEntities.LAST_APPLE, g -> true).forEach(Entity::discard);
			LastAppleEntity mob = ModEntities.LAST_APPLE.create(level(s), EntitySpawnReason.COMMAND);
			mob.snapTo(base.getX() + x, base.getY(), base.getZ() + z, yaw, 0);
			mob.setYBodyRot(yaw);
			mob.setYHeadRot(yaw);
			mob.setPersistenceRequired();
			mob.play(anim);
			level(s).addFreshEntity(mob);
		});
	}

	private boolean until(java.util.function.BooleanSupplier ready, int limit) {
		for (int i = 0; i < limit; i++) {
			if (ready.getAsBoolean()) {
				return true;
			}

			tick();
		}

		return ready.getAsBoolean();
	}

	private void mode(String name) {
		server.runCommand("gamemode " + name + " @p");
	}

	private void frames(String prefix, int... marks) {
		int now = 0;

		for (int mark : marks) {
			context.waitTicks(mark - now);
			now = mark;
			photo(String.format(Locale.ROOT, "%s%02d", prefix, mark));
		}
	}

	// ---------- palco

	private void oak(double x, double z, int quarter) {
		server.runOnServer(s -> OakShape.plant(level(s), base.offset((int) x, 0, (int) z), quarter));
	}

	private void clean() {
		server.runCommand("execute in " + world + " run " + String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", base.getX() - 15, base.getY(), base.getZ() - 15,
				base.getX() + 15, base.getY() + 9, base.getZ() + 15));
		server.runCommand("kill @e[type=item]");
	}

	private void stage() {
		mode("creative");

		for (int dx = -32; dx < 32; dx += 16) {
			for (int dz = -32; dz < 32; dz += 16) {
				server.runCommand(String.format(Locale.ROOT, "fillbiome %d %d %d %d %d %d minecraft:snowy_plains", base.getX() + dx, base.getY() - 2, base.getZ() + dz,
						base.getX() + dx + 15, base.getY() + 12, base.getZ() + dz + 15));
			}
		}

		server.runCommand("fill ~-24 ~-1 ~-24 ~24 ~-1 ~24 minecraft:snow_block");
		clean();
		context.waitTicks(60);
	}

	private void disguise() {
		oak(-7, 0, 0);
		oak(7, 0, 1);
		put(0.5, 0.5, 0, LastAppleEntity.SLEEP);
		tp(0.5, 13, 180, -6);
		context.waitTicks(30);
		photo("a01-do-meio-e-o-mob");
		tp(-9, 9, 225, -4);
		context.waitTicks(15);
		photo("a02-de-lado");
		put(0.5, 0.5, 90, LastAppleEntity.SLEEP);
		tp(0.5, 13, 180, -6);
		context.waitTicks(20);
		photo("a03-virada-90");
		tp(0.5, 3.4, 180, -48);
		context.waitTicks(15);
		photo("a04-por-baixo");
		tp(7.5, 3.4, 180, -48);
		context.waitTicks(15);
		photo("a05-arvore-por-baixo");
		tp(4.3, 9, 180, -18);
		context.waitTicks(15);
		photo("a06-lado-a-lado");
		put(0.5, 0.5, 0, LastAppleEntity.SLEEP);
		context.waitTicks(10);
		tp(0.5, 4, 180, 0);
		context.getInput().holdKey(options -> options.keyUp);
		context.waitTicks(40);
		context.getInput().releaseKey(options -> options.keyUp);
		double z = server.computeOnServer(s -> player(s).getZ() - base.getZ());
		check("o tronco dormindo é sólido", z > 1.2 && z < 1.6, "parou em " + z);
		put(0.8, 0.2, 77, LastAppleEntity.SLEEP);
		context.waitTicks(10);
		check("dormindo fica no meio do bloco e reta", server.computeOnServer(s -> Math.abs(tree(s).getX() - base.getX() - 0.5) < 0.01 && Math.abs(tree(s).getZ() - base.getZ() - 0.5) < 0.01
				&& Math.abs(tree(s).getYRot() - 90) < 0.1), "lugar");
	}

	private void wakes() {
		clean();
		mode("survival");
		tp(0.5, 7.5, 180, -4);
		health(20);
		put(0.5, 0.5, 0, LastAppleEntity.SLEEP);
		context.waitTicks(50);
		check("a 7 blocos ela continua dormindo", anim() == LastAppleEntity.SLEEP, "gesto " + anim());
		photo("b00-dormindo");
		tp(0.5, 4.8, 180, -6);
		check("chegou perto, ela acorda", until(() -> anim() == LastAppleEntity.WAKE, 10), "gesto " + anim());
		frames("b-acorda-", 4, 9, 14, 19, 25, 32);
		check("e vem atrás", until(() -> anim() != LastAppleEntity.WAKE && anim() != LastAppleEntity.SLEEP, 20), "gesto " + anim());
		tp(0.5, 7.5, 180, -4);
		put(0.5, 0.5, 0, LastAppleEntity.SLEEP);
		context.waitTicks(20);
		server.runOnServer(s -> tree(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 5));
		check("bater nela acorda também", anim() == LastAppleEntity.WAKE, "gesto " + anim());
	}

	private void arm() {
		health(20);
		tp(0.5, 3.3, 180, -6);
		put(0.5, 0.5, 0, LastAppleEntity.IDLE);
		server.runOnServer(s -> {
			tree(s).setTarget(player(s));
			tree(s).swing();
		});
		context.waitTicks(10);
		photo("c01-braco-para-tras");
		check("dá tempo de ver o golpe vindo", health() == 20, "vida " + health());
		context.waitTicks(7);
		photo("c02-braco-acerta");
		context.waitTicks(4);
		near("braçada tira 5 corações", 20 - health(), 10, 0.1);
		check("e joga longe", server.computeOnServer(s -> player(s).getZ() - base.getZ()) > 5, "z " + server.computeOnServer(s -> player(s).getZ() - base.getZ()));
		context.waitTicks(20);
		health(20);
		tp(0.5, -2.2, 0, 0);
		put(0.5, 0.5, 0, LastAppleEntity.IDLE);
		server.runOnServer(s -> {
			tree(s).play(LastAppleEntity.SWING);
			tree(s).setTarget(null);
		});
		context.waitTicks(3);
		server.runOnServer(s -> player(s).teleportTo(level(s), base.getX() + 0.5, base.getY(), base.getZ() + 7.2, java.util.Set.of(), 180, 0, true));
		context.waitTicks(20);
		near("de longe o braço não alcança", 20 - health(), 0, 0.01);
	}

	private void snow() {
		health(20);
		tp(0.5, 2.6, 180, -10);
		put(0.5, 0.5, 0, LastAppleEntity.IDLE);
		server.runOnServer(s -> {
			tree(s).setTarget(player(s));
			tree(s).shake();
		});
		camera(CameraType.THIRD_PERSON_BACK);
		context.waitTicks(12);
		photo("d01-copa-treme");
		near("antes da neve cair, nada", 20 - health(), 0, 0.01);
		context.waitTicks(9);
		photo("d02-neve-cai");
		near("embaixo da copa a neve tira 2,5 corações", 20 - health(), 5, 0.1);
		check("e deixa lento", server.computeOnServer(s -> player(s).hasEffect(MobEffects.SLOWNESS)), "efeito");
		tp(0.5, 4.6, 180, -10);
		health(20);
		context.waitTicks(10);
		photo("d03-neve-de-fora");
		context.waitTicks(16);
		near("fora da copa a neve não pega", 20 - health(), 0, 0.01);
		camera(CameraType.FIRST_PERSON);
	}

	private void chase() {
		health(20);
		server.runCommand("effect clear @p");
		tp(0.5, 12, 180, 0);
		put(0.5, 0.5, 0, LastAppleEntity.IDLE);
		server.runOnServer(s -> tree(s).setTarget(player(s)));
		context.waitTicks(40);
		photo("e01-andando");
		double z = server.computeOnServer(s -> tree(s).getZ() - base.getZ() - 0.5);
		context.waitTicks(7);
		photo("e02-andando");
		check("anda atrás, mais devagar que o jogador", z > 1.5 && z < 7, z + " blocos em 2 segundos (o jogador faz 8,6)");
	}

	private void sleepsAgain() {
		put(0.9, 0.1, 30, LastAppleEntity.IDLE);
		mode("creative");
		tp(0.5, 9, 180, 0);
		check("sem ninguém ela volta a fincar as raízes", until(() -> anim() == LastAppleEntity.ROOT, 140), "gesto " + anim());
		context.waitTicks(18);
		photo("f01-fincando");
		check("e dorme de novo", until(() -> anim() == LastAppleEntity.SLEEP, 40), "gesto " + anim());
		context.waitTicks(6);
		photo("f02-dormiu");
	}

	private int logs() {
		return server.computeOnServer(s -> {
			int sum = 0;

			for (BlockPos pos : BlockPos.betweenClosed(base.offset(-6, 0, -6), base.offset(6, 8, 6))) {
				sum += level(s).getBlockState(pos).is(net.minecraft.world.level.block.Blocks.OAK_LOG) ? 1 : 0;
			}

			return sum;
		});
	}

	private int leaves() {
		return server.computeOnServer(s -> {
			int sum = 0;

			for (BlockPos pos : BlockPos.betweenClosed(base.offset(-6, 0, -6), base.offset(6, 8, 6))) {
				sum += level(s).getBlockState(pos).is(net.minecraft.world.level.block.Blocks.OAK_LEAVES) ? 1 : 0;
			}

			return sum;
		});
	}

	private int apples() {
		return server.computeOnServer(s -> {
			int sum = 0;

			for (Entity entity : level(s).getAllEntities()) {
				if (entity instanceof ItemEntity drop && drop.getItem().is(Items.GOLDEN_APPLE)) {
					sum += drop.getItem().getCount();
				}
			}

			return sum;
		});
	}

	private void kill() {
		server.runOnServer(s -> tree(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 1000));
	}

	private void death() {
		clean();
		mode("creative");
		tp(0.5, 8.5, 180, -6);
		put(0.9, 0.2, 20, LastAppleEntity.IDLE);
		context.waitTicks(20);
		kill();
		context.waitTicks(3);
		photo("g-morre-03");
		context.waitTicks(15);
		photo("g-morre-18");
		context.waitTicks(12);
		photo("g-morre-30");
		check("a maçã ainda está no galho", apples() == 0, apples() + " no chão");
		context.waitTicks(13);
		photo("g-morre-43");
		check("a maçã cai", apples() >= 1 && apples() <= 2, apples() + " maçãs");
		check("ainda não é árvore de verdade", logs() == 0, logs() + " troncos");
		context.waitTicks(15);
		photo("g-morre-58");
		context.waitTicks(5);
		photo("g-morre-63-arvore");
		check("vira uma árvore de verdade", logs() == 6 && leaves() == 54 && tree0(), logs() + " troncos e " + leaves() + " folhas");
		server.runCommand("gamerule minecraft:random_tick_speed 300");
		context.waitTicks(60);
		check("as folhas ficam enquanto tem tronco", leaves() == 54, leaves() + " folhas");
		server.runCommand(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air replace minecraft:oak_log", base.getX() - 3, base.getY(), base.getZ() - 3, base.getX() + 3,
				base.getY() + 7, base.getZ() + 3));
		context.waitTicks(160);
		check("cortou o tronco, as folhas secam", leaves() < 20, leaves() + " folhas");
		server.runCommand("gamerule minecraft:random_tick_speed 3");
		clean();
		// sem espaço: um teto de vidro logo acima
		server.runCommand(String.format(Locale.ROOT, "setblock %d %d %d minecraft:glass", base.getX() + 1, base.getY() + 4, base.getZ()));
		put(0.5, 0.5, 0, LastAppleEntity.IDLE);
		context.waitTicks(5);
		kill();
		context.waitTicks(61);
		photo("g-sem-espaco");
		check("sem espaço ela se desmancha e não mexe em nada", logs() == 0 && leaves() == 0 && server.computeOnServer(s -> level(s).getBlockState(base.offset(1, 4, 0))
				.is(net.minecraft.world.level.block.Blocks.GLASS)) && tree0(), logs() + " troncos");
		clean();
	}

	/** Nenhuma viva por aqui. */
	private boolean tree0() {
		return server.computeOnServer(s -> tree(s) == null);
	}

	private void drops() {
		server.runOnServer(s -> {
			for (int i = 0; i < 60; i++) {
				LastAppleEntity mob = ModEntities.LAST_APPLE.create(level(s), EntitySpawnReason.COMMAND);
				mob.snapTo(base.getX() + 0.5, base.getY(), base.getZ() - 6.5, 0, 0);
				level(s).addFreshEntity(mob);
				mob.hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 10000);
			}
		});
		context.waitTicks(46);
		int total = apples();
		check("60 delas soltam de 60 a 90 maçãs", total >= 64 && total <= 90, total + " maçãs");
		context.waitTicks(30);
		server.runCommand("kill @e[type=!player]");
		clean();
	}

	// ---------- filme

	private void eye(double x, double y, double z, double tx, double ty, double tz) {
		Vec3 zero = new Vec3(base.getX(), base.getY(), base.getZ());
		camera(CameraType.THIRD_PERSON_BACK);
		FilmCamera.look(zero.add(x, y, z), zero.add(tx, ty, tz));
		context.waitTicks(25);
	}

	private void press(Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> key, int length) {
		context.getInput().holdKey(key);
		ticks(length);
		context.getInput().releaseKey(key);
	}

	/** Vira o jogador para ela. */
	private void aim() {
		server.runOnServer(s -> {
			float yaw = (float) Math.toDegrees(Math.atan2(tree(s).getZ() - player(s).getZ(), tree(s).getX() - player(s).getX())) - 90;
			player(s).teleportTo(level(s), player(s).getX(), player(s).getY(), player(s).getZ(), java.util.Set.of(), yaw, -6, true);
		});
	}

	private void film() {
		mode("survival");
		server.runCommand("effect give @p minecraft:resistance infinite 2 true");
		hold(ModItems.UMBRITA_SWORD);
		wear(ModItems.KNIGHT);
		double[][] spots = { { 8, -3 }, { 2, -9 }, { -5, -12 }, { 11, -11 }, { 9, 6 }, { 14, 1 }, { -11, -10 } };

		for (int i = 0; i < spots.length; i++) {
			oak(spots[i][0], spots[i][1], i);
		}

		context.runOnClient(client -> client.options.fov().set(58));
		tp(0.5, 11.5, 180, -2);
		put(0.5, 0.5, 0, LastAppleEntity.SLEEP);
		health(20);
		eye(-7.6, 3.3, 9.4, 0.8, 3, 2.2);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
		follow = true;
		context.waitTicks(20);
		film("vmaca");
		ticks(24);
		press(options -> options.keyUp, 32);
		until(() -> anim() == LastAppleEntity.WAKE, 20);
		until(() -> anim() != LastAppleEntity.WAKE, 50);
		server.runOnServer(s -> {
			tree(s).setTarget(player(s));
			tree(s).swing();
		});
		server.runOnServer(s -> player(s).teleportTo(level(s), tree(s).getX(), base.getY(), tree(s).getZ() + 3.2, java.util.Set.of(), 180, -6, true));
		ticks(36);
		health(20);
		aim();
		press(options -> options.keyUp, 12);
		until(() -> server.computeOnServer(s -> tree(s).distanceTo(player(s)) < 3.1), 50);
		aim();
		hit();
		ticks(12);
		aim();
		hit();
		ticks(2);
		server.runOnServer(s -> tree(s).shake());
		ticks(24);
		health(20);
		press(options -> options.keyDown, 22);
		ticks(12);
		health(20);
		aim();
		press(options -> options.keyUp, 14);
		aim();
		hit();
		server.runOnServer(s -> tree(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 1000));
		ticks(90);
		film = null;
		log("filme vmaca " + frame);
		follow = false;
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
		context.runOnClient(client -> client.options.fov().set(70));
		FilmCamera.at = null;
		camera(CameraType.FIRST_PERSON);
		server.runCommand("effect clear @p");
		clean();
	}

	// ---------- nos Picos de verdade

	private void peaks() {
		mode("creative");
		server.runCommand("execute as @p at @s run sab quadro");
		context.waitTicks(60);
		world = "sab:quadro";
		List<BlockPos> oaks = PeakSpawner.oaks();
		check("o mapa tem bosques de carvalho", oaks.size() >= 60, oaks.size() + " carvalhos");
		BlockPos first = oaks.get(0);
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %d %d %d", first.getX(), first.getY() + 20, first.getZ()));
		context.waitTicks(160);
		check("o carvalho está no lugar", server.computeOnServer(s -> level(s).getBlockState(first).is(net.minecraft.world.level.block.Blocks.OAK_LOG)
				&& level(s).getBlockState(first.above(6)).is(net.minecraft.world.level.block.Blocks.OAK_LEAVES)), first + "");
		server.runOnServer(s -> {
			level(s).getEntities(ModEntities.LAST_APPLE, g -> true).forEach(Entity::discard);
			level(s).setBlockAndUpdate(first.above(1), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
			MapPatch.forget(level(s));
		});
		boolean back = false;

		for (int i = 0; i < 40 && !back; i++) {
			context.waitTicks(20);
			back = server.computeOnServer(s -> level(s).getBlockState(first.above(1)).is(net.minecraft.world.level.block.Blocks.OAK_LOG));
		}

		check("mundo antigo ganha os bosques", back, "voltou " + back);
		// vistas de alguns bosques
		context.runOnClient(client -> client.options.renderDistance().set(12));
		int seen = 0;

		for (int i = 0; i < oaks.size() && seen < 4; i += 22) {
			BlockPos oak = oaks.get(i);
			server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %d %d %d -140 22", oak.getX() - 10, oak.getY() + 10, oak.getZ() + 12));
			mode("spectator");
			context.waitTicks(130);
			photo("h0" + seen++ + "-bosque");
			mode("creative");
		}

		// longe uns 45 blocos de um bosque, ela nasce sozinha
		BlockPos home = oaks.get(0);
		server.runOnServer(s -> level(s).getEntities(ModEntities.LAST_APPLE, g -> true).forEach(Entity::discard));
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %d %d %d", home.getX() + 26, home.getY() + 24, home.getZ() + 24));
		server.runCommand("execute as @p run fly");
		boolean born = until(() -> server.computeOnServer(s -> tree(s) != null), 900);
		check("nasce sozinha perto de um bosque", born, "nasceu " + born);

		if (born) {
			context.waitTicks(400);
			int many = server.computeOnServer(s -> level(s).getEntities(ModEntities.LAST_APPLE, g -> true).size());
			check("uma só por vez", many == 1, many + "");
			check("nasce dormindo e fora das arenas", anim() == LastAppleEntity.SLEEP && server.computeOnServer(s -> !BossAreas.contains(level(s), tree(s).blockPosition())), "gesto " + anim());
			String place = server.computeOnServer(s -> tree(s).blockPosition() + " a " + Math.sqrt(oaks.stream().mapToDouble(o -> o.distSqr(tree(s).blockPosition())).min().getAsDouble()) + " de um carvalho");
			log("nasceu em " + place);
			server.runOnServer(s -> {
				var one = tree(s);
				Vec3 eye = one.position().add(one.ahead(8, 4).subtract(one.position()));

				for (int turn = 0; turn < 24; turn++) {
					// de um lugar de onde dá para ver o tronco e a copa
					double a = Math.toRadians(one.getYRot() + 90 + (turn % 2 == 0 ? 7.5 : -7.5) * turn);
					double x = one.getX() + Math.cos(a) * 8.5, z = one.getZ() + Math.sin(a) * 8.5;
					int y = level(s).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
					Vec3 at = new Vec3(x, Math.max(y, one.getY()) + 0.6, z);
					boolean clear = true;

					for (double high : new double[] { 0.7, 2.5, 4.5 }) {
						clear &= level(s).clip(new net.minecraft.world.level.ClipContext(at.add(0, 1.6, 0), one.position().add(0, high, 0),
								net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player(s)))
								.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
					}

					if (clear) {
						eye = at;
						break;
					}
				}

				float look = (float) Math.toDegrees(Math.atan2(one.getZ() - eye.z, one.getX() - eye.x)) - 90;
				player(s).getAbilities().flying = true;
				player(s).onUpdateAbilities();
				player(s).teleportTo(level(s), eye.x, eye.y, eye.z, java.util.Set.of(), look, -6, true);
			});
			context.waitTicks(60);
			photo("i01-escondida");
			server.runOnServer(s -> tree(s).wake());
			context.waitTicks(26);
			photo("i02-acordou");
			context.waitTicks(20);
			kill();
			context.waitTicks(66);
			photo("i03-virou-arvore");
			check("sumiu o mob", tree0(), "sumiu");
			context.waitTicks(700);
			check("a próxima demora", tree0(), "nenhuma em 35 segundos");
		}
	}
}
