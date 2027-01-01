package com.steelandblood.test;

import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.tags.BlockTags;
import com.steelandblood.world.BossAreas;
import com.steelandblood.entity.BuriedBearEntity;
import com.steelandblood.entity.LensLizardEntity;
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

/** Lagarto da Lupa e Urso Enterrado: ataques, sombra, noite, abraço, tamanho, morte, drops e nascimento. */
public class DesertoClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private BlockPos base;
	/** A câmera acompanha o urso e o jogador. */
	private boolean follow;
	private String world = "minecraft:overworld";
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
			server.runCommand("fill ~-14 ~-1 ~-14 ~14 ~-1 ~14 minecraft:sandstone");
			lizardLook();
			lizardBeam();
			lizardShade();
			lizardSwing();
			lizardNight();
			lizardDeath();
			bearLook();
			bearHug();
			bearShrinks();
			bearDigs();
			bearDeath();
			drops();
			desert();
			films();
			sights();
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
			Vec3[] two = server.computeOnServer(s -> new Vec3[] { bear(s) == null ? null : bear(s).position(), player(s).position() });

			if (two[0] != null) {
				Vec3 middle = two[0].lerp(two[1], 0.5);
				Vec3 from = middle.add(-4.4, 2.3, 2.6);
				from = FilmCamera.at == null ? from : FilmCamera.at.lerp(from, 0.12);
				FilmCamera.look(from, from.add(4.4, -1.5, -2.6));
			}
		}

		if (film != null) {
			if (frame % 10 == 0) {
				// só os atores em cena
				server.runOnServer(s -> {
					level(s).getEntities(ModEntities.LENS_LIZARD, g -> !g.isPersistenceRequired()).forEach(Entity::discard);
					level(s).getEntities(ModEntities.BURIED_BEAR, g -> !g.isPersistenceRequired()).forEach(Entity::discard);
				});
			}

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

	private void hit() {
		context.getInput().pressKey(options -> options.keyAttack);
	}

	private static LensLizardEntity lizard(MinecraftServer s) {
		return level(s).getEntities(ModEntities.LENS_LIZARD, g -> true).stream()
				.min(java.util.Comparator.comparingDouble(g -> g.distanceTo(player(s)))).orElse(null);
	}

	private static BuriedBearEntity bear(MinecraftServer s) {
		return level(s).getEntities(ModEntities.BURIED_BEAR, g -> true).stream()
				.min(java.util.Comparator.comparingDouble(g -> g.distanceTo(player(s)))).orElse(null);
	}

	private int lizardAnim() {
		return server.computeOnServer(s -> lizard(s) == null ? -1 : lizard(s).animId());
	}

	private int bearAnim() {
		return server.computeOnServer(s -> bear(s) == null ? -1 : bear(s).animId());
	}

	/** Coloca um mob no lugar; o anterior some antes. */
	private void put(EntityType<? extends Mob> type, double x, double z, float yaw, boolean still) {
		server.runOnServer(s -> {
			level(s).getEntities(ModEntities.LENS_LIZARD, g -> true).forEach(Entity::discard);
			level(s).getEntities(ModEntities.BURIED_BEAR, g -> true).forEach(Entity::discard);
			Mob mob = type.create(level(s), EntitySpawnReason.COMMAND);
			mob.snapTo(base.getX() + x, base.getY(), base.getZ() + z, yaw, 0);
			mob.setYBodyRot(yaw);
			mob.setYHeadRot(yaw);
			mob.setPersistenceRequired();
			mob.setNoAi(still);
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

	// ---------- lagarto

	private void lizardLook() {
		mode("creative");
		tp(3, 4.5, 145, 10);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, true);
		context.waitTicks(25);
		photo("a01-lagarto");
		tp(-4, -1.5, -65, 10);
		context.waitTicks(10);
		photo("a02-lagarto-lado");
		tp(0.5, 9, 180, 6);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		mode("survival");
		check("abre a gola quando vê alguém", until(() -> lizardAnim() == LensLizardEntity.NOTICE, 80), "gesto " + lizardAnim());
		context.waitTicks(11);
		photo("a03-aviso");
	}

	private void lizardBeam() {
		tp(0.5, 9.5, 180, 8);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		health(20);
		check("de longe ergue a lente", until(() -> lizardAnim() == LensLizardEntity.RAISE, 200), "gesto " + lizardAnim());
		context.waitTicks(17);
		photo("a04-raio-acende");
		check("parado, o raio alcança", until(() -> health() < 20, 80), "vida " + health());
		photo("a05-raio-na-cara");
		float start = health();
		context.waitTicks(20);
		near("queima 2 corações por segundo", start - health(), 4, 1.1);
		check("e pega fogo", server.computeOnServer(s -> player(s).isOnFire()), "fogo");
		health(20);
		// correndo de lado, ele não alcança
		tp(8.5, 9.5, 180, 0);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		server.runOnServer(s -> {
			player(s).clearFire();
			lizard(s).setTarget(player(s));
			lizard(s).raise();
		});
		context.waitTicks(15);
		tp(8.5, 9.5, 90, 0);
		health(20);
		context.getInput().holdKey(options -> options.keySprint);
		context.getInput().holdKey(options -> options.keyUp);
		context.waitTicks(55);
		context.getInput().releaseKey(options -> options.keyUp);
		context.getInput().releaseKey(options -> options.keySprint);
		check("correndo, ninguém se queima", health() == 20, "vida " + health());
		// uma parede segura a luz
		tp(0.5, 8.5, 180, 0);
		server.runCommand(fill(-2, 0, 6, 3, 3, 6, "glass"));
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		health(20);
		server.runOnServer(s -> {
			player(s).clearFire();
			lizard(s).setTarget(player(s));
			lizard(s).raise();
		});
		context.waitTicks(70);
		photo("a06-parede");
		check("parede segura o raio", health() == 20, "vida " + health());
		server.runCommand(fill(-2, 0, 6, 3, 3, 6, "air"));
	}

	private String fill(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		return String.format(Locale.ROOT, "execute in " + world + " run fill %d %d %d %d %d %d minecraft:%s", base.getX() + x0, base.getY() + y0, base.getZ() + z0,
				base.getX() + x1, base.getY() + y1, base.getZ() + z1, block);
	}

	private void lizardShade() {
		tp(0.5, 9.5, 180, -4);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		health(20);
		server.runOnServer(s -> {
			player(s).clearFire();
			lizard(s).setTarget(player(s));
			lizard(s).raise();
		});
		context.waitTicks(30);
		server.runCommand(fill(-1, 4, 8, 2, 4, 11, "sandstone"));
		check("na sombra o raio apaga", until(() -> lizardAnim() == LensLizardEntity.SHADE, 20), "gesto " + lizardAnim());
		check("e a luz some da tela", until(() -> server.computeOnServer(s -> !lizard(s).isLit()), 5), "apagado");
		context.waitTicks(10);
		photo("a07-sombra");
		context.waitTicks(60);
		int beams = 0;

		for (int i = 0; i < 100; i++) {
			context.waitTick();
			beams += lizardAnim() == LensLizardEntity.BURN ? 1 : 0;

			if (i % 5 == 0) {
				// o cabo da lupa empurra para fora do teto: volta para baixo dele
				tp(0.5, 9.5, 180, -4);
				health(20);
			}
		}

		check("quem fica na sombra não é queimado de novo", beams == 0, beams + " tiques de raio");
		server.runCommand(fill(-1, 4, 8, 2, 4, 11, "air"));
	}

	private void lizardSwing() {
		tp(0.5, 2.9, 180, 14);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		health(20);
		server.runOnServer(s -> {
			lizard(s).setTarget(player(s));
			lizard(s).swing();
		});
		context.waitTicks(8);
		photo("a08-cabo");
		context.waitTicks(4);
		check("o cabo tira 3 corações", health() == 14, "vida " + health());
		context.waitTicks(12);
		double far = server.computeOnServer(s -> (double) player(s).distanceTo(lizard(s)));
		check("e joga longe", far > 3.6, far + " blocos");
	}

	private void lizardNight() {
		server.runCommand("time set 18000");
		tp(3.5, 4.5, 145, 12);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		health(20);
		check("de noite ele dorme", until(() -> lizardAnim() == LensLizardEntity.SLEEP, 60), "gesto " + lizardAnim());
		context.waitTicks(30);
		photo("a09-dormindo");
		check("e não ataca ninguém", lizardAnim() == LensLizardEntity.SLEEP && health() == 20, "vida " + health());
		server.runOnServer(s -> lizard(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 4));
		int beams = 0;
		int swings = 0;

		for (int i = 0; i < 160; i++) {
			context.waitTick();
			beams += lizardAnim() == LensLizardEntity.BURN || lizardAnim() == LensLizardEntity.RAISE ? 1 : 0;
			swings += lizardAnim() == LensLizardEntity.SWING ? 1 : 0;

			if (i % 20 == 0) {
				health(20);
			}
		}

		check("acordado de noite, só usa o cabo", beams == 0 && swings > 0, beams + " raio, " + swings + " cabo");
		server.runCommand("time set 6000");
	}

	private void lizardDeath() {
		mode("creative");
		tp(4.2, 3.2, 128, 14);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		context.waitTicks(20);
		server.runOnServer(s -> {
			lizard(s).snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
			lizard(s).hurtServer(level(s), player(s).damageSources().genericKill(), 1000);
		});
		frames("m", 4, 12, 18, 24, 30, 38, 44, 50, 58, 64, 70, 76);
		context.waitTicks(10);
		check("no fim o lagarto some", lizardAnim() == -1, "gesto " + lizardAnim());
	}

	// ---------- urso

	private void bearLook() {
		mode("creative");
		tp(2.6, 4, 148, 16);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(28);
		photo("b01-enterrado");
		tp(0.5, 8.5, 180, 8);
		mode("survival");
		context.waitTicks(40);
		check("de longe ele nem se mexe", bearAnim() == BuriedBearEntity.BURIED, "gesto " + bearAnim());
		check("só o montinho ocupa lugar", server.computeOnServer(s -> bear(s).getBbHeight()) < 0.8, "altura");
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(4);
		tp(0.5, 3.6, 180, 16);
		context.waitTicks(30);
		check("agachado dá para passar", bearAnim() == BuriedBearEntity.BURIED, "gesto " + bearAnim());
		context.getInput().releaseKey(options -> options.keyShift);
		health(20);
		check("de pé ele escuta e salta", until(() -> bearAnim() == BuriedBearEntity.BURST, 12), "gesto " + bearAnim());
		frames("b02-salta", 7, 10, 13, 17);
		check("o salto não machuca", health() == 20, "vida " + health());
		mode("creative");
		tp(2.6, 4, 148, 4);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(4);
		server.runOnServer(s -> bear(s).play(BuriedBearEntity.IDLE));
		context.waitTicks(20);
		photo("b03-de-pe");
	}

	private void bearHug() {
		mode("survival");
		tp(0.5, 3.4, 180, 0);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(3);
		health(20);
		server.runOnServer(s -> {
			bear(s).play(BuriedBearEntity.IDLE);
			bear(s).setTarget(player(s));
			bear(s).hug();
		});
		context.waitTicks(8);
		photo("b04-bracos-abertos");
		context.waitTicks(6);
		check("o abraço pega e tira 3 corações", server.computeOnServer(s -> bear(s).isHugging(player(s))) && health() == 14, "vida " + health());
		context.waitTicks(8);
		photo("b05-abraco-por-dentro");
		FilmCamera.look(new Vec3(base.getX() + 3.6, base.getY() + 1.9, base.getZ() + 4), new Vec3(base.getX() + 0.5, base.getY() + 1.1, base.getZ() + 1.4));
		camera(CameraType.THIRD_PERSON_BACK);
		context.waitTicks(6);
		photo("b06-abraco-por-fora");
		FilmCamera.at = null;
		camera(CameraType.FIRST_PERSON);
		health(20);
		context.waitTicks(40);
		near("aperta 1 coração por segundo", 20 - health(), 4, 0.1);
		context.getInput().holdKeyFor(options -> options.keyShift, 6);
		context.waitTicks(3);
		check("agachar não solta", server.computeOnServer(s -> bear(s).isHugging(player(s))), "preso");
		server.runOnServer(s -> bear(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 5));
		context.waitTicks(3);
		check("bater nele solta", !server.computeOnServer(s -> player(s).isPassenger()) && bearAnim() == BuriedBearEntity.RELEASE, "gesto " + bearAnim());
		photo("b07-soltou");
		// patada
		tp(0.5, 2.4, 180, 4);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(3);
		health(20);
		server.runOnServer(s -> {
			bear(s).play(BuriedBearEntity.IDLE);
			bear(s).setTarget(player(s));
			bear(s).swipe();
		});
		context.waitTicks(7);
		photo("b08-patada");
		context.waitTicks(4);
		check("a patada tira 2 corações", health() == 16, "vida " + health());
		// quem sai da frente escapa do abraço
		tp(0.5, 3.6, 180, 0);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(3);
		health(20);
		server.runOnServer(s -> {
			bear(s).play(BuriedBearEntity.IDLE);
			bear(s).setTarget(player(s));
			bear(s).hug();
		});
		context.waitTicks(8);
		tp(5.5, 3.6, 120, 0);
		context.waitTicks(6);
		check("quem sai da frente escapa do abraço", health() == 20 && !server.computeOnServer(s -> player(s).isPassenger()), "vida " + health());
		// sozinho, sem bater: cinco segundos e ele larga
		tp(0.5, 3.4, 180, 0);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(3);
		server.runOnServer(s -> {
			bear(s).play(BuriedBearEntity.IDLE);
			bear(s).setTarget(player(s));
			bear(s).hug();
		});

		for (int i = 0; i < 12; i++) {
			context.waitTicks(10);
			health(20);
		}

		context.waitTicks(8);
		check("depois de 5 segundos ele larga", !server.computeOnServer(s -> player(s).isPassenger()), "gesto " + bearAnim());
	}

	private void bearShrinks() {
		mode("creative");
		tp(0.5, 6, 180, 6);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(3);
		server.runOnServer(s -> bear(s).play(BuriedBearEntity.IDLE));
		context.waitTicks(15);
		photo("b09-cheio");
		double slow = server.computeOnServer(s -> bear(s).getAttributeValue(Attributes.MOVEMENT_SPEED));
		server.runOnServer(s -> bear(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 70));
		context.waitTicks(3);
		photo("b10-areia-vazando");
		context.waitTicks(25);
		photo("b11-pequeno");
		float scale = server.computeOnServer(s -> bear(s).getScale());
		double fast = server.computeOnServer(s -> bear(s).getAttributeValue(Attributes.MOVEMENT_SPEED));
		near("com 30 de vida fica menor", scale, 0.79, 0.02);
		check("e mais rápido", fast > slow * 1.3, slow + " para " + fast);
	}

	private void bearDigs() {
		server.runCommand(fill(-3, -1, -3, 4, -1, 4, "sand"));
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(3);
		server.runOnServer(s -> bear(s).play(BuriedBearEntity.IDLE));
		check("sem ninguém por perto ele cava", until(() -> bearAnim() == BuriedBearEntity.DIG, 130), "gesto " + bearAnim());
		context.waitTicks(13);
		photo("b12-cavando");
		check("e se enterra", until(() -> bearAnim() == BuriedBearEntity.BURIED, 30), "gesto " + bearAnim());
		context.waitTicks(10);
		server.runOnServer(s -> bear(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 5));
		context.waitTicks(2);
		check("bater no montinho acorda o urso", bearAnim() == BuriedBearEntity.BURST, "gesto " + bearAnim());
	}

	private void bearDeath() {
		tp(2.9, 3.6, 142, 14);
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		context.waitTicks(3);
		server.runOnServer(s -> bear(s).play(BuriedBearEntity.IDLE));
		context.waitTicks(20);
		server.runOnServer(s -> {
			bear(s).snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
			bear(s).hurtServer(level(s), player(s).damageSources().genericKill(), 1000);
		});
		frames("n", 4, 9, 16, 24, 32, 38, 44, 50, 57, 66, 74, 80);
		context.waitTicks(12);
		check("no fim o urso some", bearAnim() == -1, "gesto " + bearAnim());
	}

	// ---------- drops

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
		range("40 lagartos soltam Lente Rachada", dropped(ModEntities.LENS_LIZARD, ModItems.CRACKED_LENS, 40, mob -> {
		}), 11, 30);
		range("40 ursos soltam Olho de Botão", dropped(ModEntities.BURIED_BEAR, ModItems.BUTTON_EYE, 40, mob -> {
		}), 42, 70);
	}

	// ---------- nas Areias Vazias de verdade

	private void desert() {
		mode("creative");
		server.runCommand("execute as @p at @s run sab quadro");
		context.waitTicks(60);
		server.runCommand("execute in sab:quadro run tp @p 200.5 90 640.5");
		context.waitTicks(140);
		world = "sab:quadro";
		base = server.computeOnServer(s -> {
			for (int r = 0; r < 150; r += 2) {
				for (int k = 0; k < 24; k++) {
					int x = 200 + (int) (Math.cos(k * Math.PI / 12) * r);
					int z = 640 + (int) (Math.sin(k * Math.PI / 12) * r);
					int y = level(s).getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
					boolean flat = !BossAreas.contains(level(s), new BlockPos(x, y, z));

					for (int dx = -7; dx <= 7 && flat; dx++) {
						for (int dz = -7; dz <= 7 && flat; dz++) {
							flat = Math.abs(level(s).getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz) - y) <= (Math.max(Math.abs(dx), Math.abs(dz)) < 4 ? 0 : 1)
									&& level(s).getBlockState(new BlockPos(x + dx, y - 2, z + dz)).is(BlockTags.SAND);
						}
					}

					if (flat) {
						return new BlockPos(x, y, z);
					}
				}
			}

			return null;
		});
		check("tem areia plana no deserto", base != null, base + "");

		if (base == null) {
			base = new BlockPos(200, 72, 640);
		}

		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %d.5 %d %d.5 180 4", base.getX(), base.getY(), base.getZ()));
		int lizards = 0;
		int bears = 0;
		boolean wrong = false;

		for (int i = 0; i < 60; i++) {
			context.waitTicks(20);
			lizards = server.computeOnServer(s -> level(s).getEntities(ModEntities.LENS_LIZARD, g -> true).size());
			bears = server.computeOnServer(s -> level(s).getEntities(ModEntities.BURIED_BEAR, g -> true).size());
			wrong |= server.computeOnServer(s -> level(s).getEntities(ModEntities.BURIED_BEAR, g -> BossAreas.contains(level(s), g.blockPosition())).size()) > 0;

			if (lizards >= 5 && bears >= 5) {
				break;
			}
		}

		check("os dois nascem sozinhos nas Areias Vazias", lizards >= 4 && bears >= 4, lizards + " lagartos e " + bears + " ursos");
		check("nenhum nasce em área de boss", !wrong, "áreas");
		check("o urso nasce enterrado", bearAnim() == BuriedBearEntity.BURIED, "gesto " + bearAnim());
		server.runOnServer(s -> {
			var one = lizard(s);
			player(s).teleportTo(level(s), one.getX() + 4, one.getY() + 1, one.getZ() + 4, java.util.Set.of(), 135, 12, true);
		});
		context.waitTicks(30);
		photo("c01-lagarto-no-deserto");
		server.runOnServer(s -> {
			var one = bear(s);
			player(s).teleportTo(level(s), one.getX() + 2.5, one.getY() + 1, one.getZ() + 2.5, java.util.Set.of(), 135, 25, true);
		});
		context.waitTicks(30);
		photo("c02-urso-no-deserto");
		server.runCommand("execute in sab:quadro run time set 18000");
		tp(0.5, 8.5, 180, 4);
		put(ModEntities.LENS_LIZARD, 0.5, 0.5, 0, false);
		context.waitTicks(50);
		check("com o Castelo de pé é sempre dia: ele não dorme", lizardAnim() != LensLizardEntity.SLEEP, "gesto " + lizardAnim());
		server.runCommand("execute in sab:quadro run time set 6000");
	}

	/** Estrada, brinquedos, baús e a entrada dos Dois Gigantes, num mundo novo e num antigo. */
	private void sights() {
		context.runOnClient(client -> client.options.renderDistance().set(14));
		FilmCamera.at = null;
		camera(CameraType.FIRST_PERSON);
		mode("spectator");
		double[][] views = { { 250, 79, 651, 72, 4 }, { 222, 84, 660, 84, 10 }, { 149, 74.5, 675, -14, 2 }, { 160, 74, 722, -14, 2 }, { 232, 90, 606, 60, 24 },
				{ 146, 88, 626, 200, 10 }, { 112, 80, 560, 66, 0 }, { 66, 92, 606, 48, 22 }, { 194, 92, 694, 312, 18 }, { 190, 86, 664, 50, 14 }, { 128, 130, 590, 205, 40 },
				{ 575, 82, 446, -6, 0 }, { 552, 74, 478, -52, -14 }, { 580, 72, 486, 0, -4 }, { 580.5, 71, 508.5, 0, 0 }, { 620, 112, 540, 130, 24 } };

		for (int i = 0; i < views.length; i++) {
			double[] v = views[i];
			server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %.2f %.2f %.1f %.1f", v[0], v[1], v[2], v[3], v[4]));
			context.waitTicks(i == 0 || i == 11 ? 160 : 90);
			photo(String.format(Locale.ROOT, "v%02d-lugar", i));
		}

		context.runOnClient(client -> client.options.renderDistance().set(8));
		mode("survival");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		server.runCommand("execute in sab:quadro run tp @p 580.5 70 486.5 0 0");
		context.waitTicks(40);
		press(options -> options.keyUp, 200);
		double deep = server.computeOnServer(s -> player(s).getZ());
		check("dá para entrar na caverna andando", deep > 522, "parou em z " + deep);
		var spots = com.steelandblood.world.Treasure.spots();
		check("o deserto tem pelo menos 10 baús", spots.size() >= 10, spots.size() + " baús");
		int good = 0;
		String counts = "";

		for (BlockPos spot : spots) {
			server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %d.5 %d %d.5 0 60", spot.getX(), spot.getY() + 1, spot.getZ()));
			context.waitTicks(40);
			int apples = server.computeOnServer(s -> level(s).getBlockEntity(spot) instanceof net.minecraft.world.Container box
					? box.countItem(net.minecraft.world.item.Items.GOLDEN_APPLE) : -1);
			good += apples >= 3 && apples <= 7 ? 1 : 0;
			counts += " " + apples;
		}

		check("cada baú tem de 3 a 7 maçãs douradas", good == spots.size(), counts);
		BlockPos first = spots.get(0);
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %d.5 %d %d.3 0 50", first.getX(), first.getY(), first.getZ() - 1));
		context.waitTicks(40);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(14);
		photo("w0-bau-aberto");
		server.runOnServer(s -> player(s).closeContainer());
		context.waitTicks(6);

		// mundo antigo: a tenda some e volta; o baú com coisas do jogador fica como está
		BlockPos second = spots.get(1);
		server.runOnServer(s -> {
			var box = (net.minecraft.world.Container) level(s).getBlockEntity(first);
			box.clearContent();
			box.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
			level(s).setBlockAndUpdate(second, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
			com.steelandblood.world.MapPatch.forget(level(s));
		});
		boolean back = false;

		for (int i = 0; i < 40 && !back; i++) {
			context.waitTicks(20);
			back = server.computeOnServer(s -> com.steelandblood.world.MapPatch.isGiantReady(level(s), first) && com.steelandblood.world.MapPatch.isGiantReady(level(s), second));
		}

		check("mundo antigo ganha o deserto novo", back && server.computeOnServer(s -> level(s).getBlockEntity(second) instanceof net.minecraft.world.Container box
				&& box.countItem(net.minecraft.world.item.Items.GOLDEN_APPLE) >= 3), "voltou " + back);
		check("o baú com coisas do jogador não muda", server.computeOnServer(s -> level(s).getBlockEntity(first) instanceof net.minecraft.world.Container box
				&& box.countItem(net.minecraft.world.item.Items.STICK) == 1 && box.countItem(net.minecraft.world.item.Items.GOLDEN_APPLE) == 0), "mexeu");
		mode("creative");
	}

	/** A câmera fica ao lado da luta. */
	private void eye(double x, double y, double z, double tx, double ty, double tz) {
		Vec3 zero = new Vec3(base.getX(), base.getY(), base.getZ());
		camera(CameraType.THIRD_PERSON_BACK);
		FilmCamera.look(zero.add(x, y, z), zero.add(tx, ty, tz));
		context.waitTicks(25);
	}

	private void back() {
		FilmCamera.at = null;
		camera(CameraType.FIRST_PERSON);
	}

	private void press(java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> key, int length) {
		context.getInput().holdKey(key);
		ticks(length);
		context.getInput().releaseKey(key);
	}

	private void films() {
		mode("survival");
		server.runCommand("effect give @p minecraft:resistance infinite 1 true");
		server.runOnServer(s -> com.steelandblood.item.Accessory.set(player(s), new ItemStack(ModItems.HATS.get(6))));
		hold(ModItems.UMBRITA_SWORD);
		wear(ModItems.KNIGHT);
		// palco plano de areia, só para a câmera enxergar tudo
		server.runCommand(fill(-7, 0, -5, 12, 7, 11, "air"));
		server.runCommand(fill(-7, -1, -5, 12, -1, 11, "sand"));
		// lagarto: aviso, raio, sombra, cabo e morte
		server.runCommand(fill(7, 0, 4, 11, 6, 9, "air"));
		server.runCommand(fill(7, 0, 4, 7, 3, 4, "sandstone"));
		server.runCommand(fill(11, 0, 4, 11, 3, 4, "sandstone"));
		server.runCommand(fill(7, 4, 4, 11, 4, 9, "cut_sandstone"));
		tp(1.5, 9, 180, 0);
		put(ModEntities.LENS_LIZARD, 0.5, -1.5, 0, false);
		health(20);
		eye(-5.5, 3.4, 8.2, 2.2, 0.9, 3.4);
		film("vlagarto");
		until(() -> lizardAnim() == LensLizardEntity.BURN, 160);
		ticks(22);
		server.runOnServer(s -> player(s).teleportTo(level(s), player(s).getX(), player(s).getY(), player(s).getZ(), java.util.Set.of(), -100, 0, true));
		press(options -> options.keyUp, 34);
		until(() -> lizardAnim() == LensLizardEntity.SHADE, 60);
		ticks(38);
		health(20);
		tp(0.5, 1.4, 180, 10);
		server.runOnServer(s -> {
			lizard(s).snapTo(base.getX() + 0.5, base.getY(), base.getZ() - 1.5, 0, 0);
			lizard(s).setTarget(player(s));
			lizard(s).swing();
		});
		ticks(34);
		tp(0.5, 1.6, 180, 10);
		ticks(4);
		hit();
		ticks(14);
		server.runOnServer(s -> lizard(s).setHealth(3));
		hit();
		ticks(6);
		server.runOnServer(s -> {
			if (lizard(s) != null && lizard(s).isAlive()) {
				lizard(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 100);
			}
		});
		ticks(84);
		film = null;
		log("filme vlagarto " + frame);
		// urso: orelha, salto, abraço, soltar, encolher e morte
		tp(0.5, 7.4, 180, 6);
		server.runCommand(fill(7, 0, 4, 11, 6, 9, "air"));
		put(ModEntities.BURIED_BEAR, 0.5, 0.5, 0, false);
		health(20);
		eye(-4.2, 2.4, 5.2, 0.9, 1.2, 1.8);
		follow = true;
		ticks(30);
		film("vurso");
		ticks(30);
		press(options -> options.keyUp, 16);
		until(() -> bearAnim() == BuriedBearEntity.BURST, 40);
		until(() -> bearAnim() == BuriedBearEntity.IDLE, 40);
		server.runOnServer(s -> {
			bear(s).setTarget(player(s));
			bear(s).hug();
		});
		until(() -> server.computeOnServer(s -> player(s).isPassenger()), 30);
		ticks(44);
		server.runOnServer(s -> bear(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 20));
		health(20);
		ticks(20);

		for (int i = 0; i < 3; i++) {
			server.runOnServer(s -> {
				float yaw = (float) Math.toDegrees(Math.atan2(bear(s).getZ() - player(s).getZ(), bear(s).getX() - player(s).getX())) - 90;
				player(s).teleportTo(level(s), player(s).getX(), player(s).getY(), player(s).getZ(), java.util.Set.of(), yaw, 8, true);
			});
			hit();
			server.runOnServer(s -> bear(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 20));
			ticks(20);
			health(20);
		}

		server.runOnServer(s -> bear(s).hurtServer(level(s), player(s).damageSources().playerAttack(player(s)), 200));
		ticks(92);
		film = null;
		follow = false;
		log("filme vurso " + frame);
		back();
	}
}
