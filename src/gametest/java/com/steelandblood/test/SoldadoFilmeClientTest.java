package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.block.BossDrawingBlock;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.client.BossCutscene;
import com.steelandblood.entity.SoldierAnim;
import com.steelandblood.entity.SoldierEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;
import com.steelandblood.item.MusicBoxItem;
import com.steelandblood.world.BossDrawings;
import com.steelandblood.world.MapPatch;
import com.steelandblood.world.SoldierYard;

/** Só grava o vídeo da luta do Soldado; não entra nos testes de sempre. */
public class SoldadoFilmeClientTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(400, 112, 94);
	private static final Vec3 HOME = Vec3.atBottomCenterOf(ANCHOR);

	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private String film;
	private int frame;
	private int song = -1;
	private Vec3 me = new Vec3(0, 0, 9);

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.renderDistance().set(8);
			client.options.fov().set(70);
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
			context.waitTicks(40);
			server.runCommand("gamemode spectator @p");
			server.runCommand("execute as @p run sab quadro");
			context.waitTicks(60);
			server.runCommand("time set 1200");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:natural_health_regeneration false");
			server.runCommand("gamerule minecraft:spawn_mobs false");
			tp(HOME.x, HOME.y + 4, HOME.z + 16, 180, 20);
			context.waitTicks(260);
			server.runCommand("gamemode survival @p");
			server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)));
			outside(true);
			movie();
		}

		log("FIM falhas=" + failures.size());
	}

	/** Um tick de filme: o jogador anda até "to" virado para ela. */
	private void step(Vec3 to, double speed) {
		Vec3 way = to.subtract(me);
		me = way.length() <= speed ? to : me.add(way.normalize().scale(speed));
		Vec3 her = ask(boss -> boss.position()).subtract(HOME);
		tp(HOME.x + me.x, HOME.y, HOME.z + me.z, Math.toDegrees(Math.atan2(-(her.x - me.x), her.z - me.z)), -6);
		tick();
	}

	private void tick() {
		context.waitTicks(1);
		int now = context.computeOnClient(c -> com.steelandblood.client.BossMusic.state());

		if (now != song) {
			song = now;
			log("MUS " + film + " " + frame + " " + now);
		}

		// a foto do sistema de testes gasta dois ticks: aqui vai o próprio quadro que o jogo acabou de desenhar
		String name = String.format("%05d_%s-%04d.png", 10000 + frame, film, frame++);
		context.runOnClient(client -> net.minecraft.client.Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
			try (image) {
				image.writeToFile(client.gameDirectory.toPath().resolve("screenshots").resolve(name));
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}));
	}

	private double high;

	private void ready(Vec3 soldier, Vec3 player, Vec3 eye, Vec3 target) {
		float yaw = (float) Math.toDegrees(Math.atan2(-(soldier.x - player.x), soldier.z - player.z));
		server.runOnServer(s -> {
			boss(s).setPassive(true);
			boss(s).place(HOME.add(soldier), yaw + 180);
		});
		me = player;
		look(eye, target);
		tp(HOME.x + me.x, HOME.y, HOME.z + me.z, yaw, 0);
		context.waitTicks(20);
		restore();
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		context.waitTicks(2);
	}

	/** Um tick com o jogador a "up" blocos do chão. */
	private void hop(Vec3 to, double speed, double up) {
		Vec3 way = to.subtract(me);
		me = way.length() <= speed ? to : me.add(way.normalize().scale(speed));
		Vec3 his = ask(boss -> boss.position()).subtract(HOME);
		tp(HOME.x + me.x, HOME.y + up, HOME.z + me.z, Math.toDegrees(Math.atan2(-(his.x - me.x), his.z - me.z)), -6);
		tick();
	}

	private static double arc(float t, float from) {
		double u = (t - from) / 12;
		return u <= 0 || u >= 1 ? 0 : 1.25 * 4 * u * (1 - u);
	}

	private void swing(float amount) {
		context.getInput().pressKey(options -> options.keyAttack);
		hitBoss(amount);
	}

	private float time() {
		return ask(boss -> boss.animTime(0));
	}

	private void beat(int ticks, float amount) {
		for (int i = 0; i < ticks; i++) {
			Vec3 his = ask(boss -> boss.position()).subtract(HOME);
			hop(his.add(me.subtract(his).normalize().scale(1.9)), 0.32, 0);

			if (i > 5 && i % 12 == 0) {
				swing(amount);
			}
		}
	}

	private void movie() {
		context.runOnClient(client -> new java.io.File(client.gameDirectory, "screenshots").mkdirs());
		film = "vsold";
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");

		// o portão
		tp(411.6, 112, 121.2, 155, 8);
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WIND_UP_KEY)));
		FilmCamera.look(new Vec3(419, 116.5, 131), new Vec3(409, 114, 117));
		context.waitTicks(20);

		for (int i = 0; i < 74; i++) {
			if (i == 12) {
				server.runOnServer(s -> SoldierYard.open(player(s).level()));
			}

			FilmCamera.look(new Vec3(419 - i * 0.05, 116.5 - i * 0.02, 131 - i * 0.05), new Vec3(409, 114, 117));
			tick();
		}

		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)));
		FilmCamera.at = null;
		tp(HOME.x + 4, HOME.y, HOME.z + 13, 165, -5);

		for (int i = 0; i < 196; i++) {
			tick();
		}

		// golpe preso
		ready(Vec3.ZERO, new Vec3(0, 0, 9), new Vec3(-16, 5.5, 14), new Vec3(1, 5, 4));
		perform(0);

		for (int i = 0; i < 110 && !(anim() == SoldierAnim.STRIKE && time() > 52); i++) {
			boolean now = anim() == SoldierAnim.STRIKE && time() >= 1;
			hop(now && time() < 14 ? new Vec3(5, 0, 8.5) : now ? new Vec3(3, 0, 4.4) : me, 0.34, 0);

			if (now && (int) time() == 26 || now && (int) time() == 39) {
				swing(14);
			}
		}

		// vaivém
		ready(Vec3.ZERO, new Vec3(0, 0, 9), new Vec3(-15, 6.5, 15), new Vec3(1, 3, 4));
		perform(1);

		for (int i = 0; i < 100; i++) {
			float t = time();

			if (t >= 36 && t < 58) {
				context.getInput().holdKey(options -> options.keyShift);
			} else {
				context.getInput().releaseKey(options -> options.keyShift);
			}

			hop(t > 60 && t < 76 ? new Vec3(5, 0, 8) : me, 0.34, arc(t, 21));
		}

		// carga
		ready(new Vec3(-8, 0, -12), new Vec3(3, 0, 8), new Vec3(17, 9, 4), new Vec3(-2, 3.5, 1));
		perform(2);

		for (int i = 0; i < 112; i++) {
			float t = time();
			hop(t > 50 && t < 66 ? new Vec3(7.5, 0, 3.5) : me, 0.34, arc(t, 78));
		}

		// corda solta e o anel
		ready(new Vec3(0, 0, -6), new Vec3(0, 0, 7), new Vec3(-15, 10, 15), new Vec3(0, 2.5, 0));
		perform(3);

		for (int i = 0; i < 138; i++) {
			float t = time();
			double up = 0;

			for (int k = 0; k < 90; k++) {
				int at = (int) t - 6 + k;

				if (k < 13 && at >= SoldierAnim.SPIN_FROM && at <= SoldierAnim.SPIN_TO && ask(boss -> com.steelandblood.entity.SoldierBlade.crosses(SoldierAnim.SPIN, at, side(boss), 0))) {
					up = Math.max(up, arc(t, at - 6));
				}
			}

			up = Math.max(up, arc(t, 107));
			hop(t > 92 && t < 104 ? me.add(1, 0, 0) : me, 0.34, up);
		}

		// o peito arrebenta
		ready(new Vec3(0, 0, -2), new Vec3(0, 0, 8), new Vec3(-12, 5, 12), new Vec3(0, 4, 0));
		beat(14, 10);
		server.runOnServer(s -> boss(s).setPassive(true));
		hitBoss(5000);
		FilmCamera.at = null;

		for (int i = 0; i < 119; i++) {
			tick();
		}

		// sequências e pausas
		for (int round = 0; round < 3; round++) {
			int pick = round;
			ready(new Vec3(0, 0, -3), new Vec3(0, 0, 4), new Vec3(-8, 3.4, 5), new Vec3(0, 1, 1));
			perform(10 + pick);

			for (int i = 0; i < 60 && (anim().isCombo() || i < 3); i++) {
				Vec3 his = ask(boss -> boss.position()).subtract(HOME);
				Vec3 away = me.subtract(his).multiply(1, 0, 1).normalize();
				hop(me.add(away.scale(1.2)).add(-away.z * 2, 0, away.x * 2), 0.26, 0);
				Vec3 middle = me.add(his).scale(0.5);
				Vec3 seen = FilmCamera.at.subtract(HOME);
				Vec3 want = middle.add(-7.5, 3.3, 4.5);
				look(seen.lerp(want, 0.08), middle.add(0, 1, 0));
			}

			perform(13);
			beat(38, 12);
		}

		// caixinha de música
		ready(new Vec3(0, 0, -1), new Vec3(0, 0, 4), new Vec3(-4.6, 2.6, 4.6), new Vec3(0, 1.2, 1));
		perform(11);

		for (int i = 0; i < 24; i++) {
			hop(me, 0, 0);
		}

		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MUSIC_BOX)));
		hop(me, 0, 0);
		hop(me, 0, 0);
		context.getInput().pressKey(options -> options.keyUse);

		for (int i = 0; i < 14; i++) {
			hop(me, 0, 0);
		}

		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD)));
		Vec3 his = ask(boss -> boss.position()).subtract(HOME);
		look(his.add(-4.2, 2.3, 3.4), his.add(0, 1.2, 0));
		beat(84, 12);

		for (int i = 0; i < 20; i++) {
			hop(me.add(0, 0, 0.3), 0.3, 0);
		}

		// o fim
		server.runOnServer(s -> boss(s).setPassive(true));
		hitBoss(50000);
		FilmCamera.at = null;

		for (int i = 0; i < 182; i++) {
			tick();
		}

		Vec3 him = ask(boss -> boss.position());
		tp(him.x - 0.9, him.y, him.z + 2.3, -159, 6);
		FilmCamera.look(him.add(2.6, 1.9, 4.4), him.add(-0.2, 1.2, 0.4));

		for (int i = 0; i < 26; i++) {
			tick();
		}

		server.runOnServer(s -> boss(s).dismiss(player(s).level()));
		FilmCamera.at = null;

		for (int i = 0; i < 172; i++) {
			tick();
		}

		film = null;
	}

	private float side(SoldierEntity boss) {
		Vec3 way = HOME.add(me).subtract(boss.position());
		return net.minecraft.util.Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(way.x, way.z)) + boss.getYRot());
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

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static SoldierEntity boss(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.SOLDIER, boss -> true).get(0);
	}

	private void tp(double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
	}

	private void photo(String name) {
		context.takeScreenshot(name);
		log("foto " + name);
	}

	/** Anda no tempo gravando o vídeo, se houver um. */
	private void roll(int ticks) {
		for (int i = 0; i < ticks; i++) {
			context.waitTicks(1);

			if (film != null) {
				context.takeScreenshot(String.format(Locale.ROOT, "%s-%04d", film, frame++));
			}
		}
	}

	private void film(String name) {
		film = name;
		frame = 0;
	}

	private void look(Vec3 from, Vec3 to) {
		FilmCamera.look(HOME.add(from), HOME.add(to));
	}

	private void outside(boolean on) {
		context.runOnClient(client -> client.options.setCameraType(on ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
	}

	private void restore() {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.removeAllEffects();
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(10);
			player.setTicksFrozen(0);
			player.setDeltaMovement(Vec3.ZERO);
			player.setInvulnerableTime(0);
		});
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private float bossHealth() {
		return server.computeOnServer(s -> boss(s).getHealth());
	}

	private SoldierAnim anim() {
		return server.computeOnServer(s -> boss(s).anim());
	}

	private <T> T ask(java.util.function.Function<SoldierEntity, T> what) {
		return server.computeOnServer(s -> what.apply(boss(s)));
	}

	private boolean until(Predicate<SoldierEntity> wanted, int most) {
		for (int i = 0; i < most; i++) {
			if (server.computeOnServer(s -> wanted.test(boss(s)))) {
				return true;
			}

			roll(1);
		}

		return false;
	}

	private boolean until(SoldierAnim anim, int most) {
		return until(boss -> boss.anim() == anim, most);
	}

	/** Ela parada num ponto, o jogador em outro, os dois contados a partir do meio do lago. */
	private void stage(Vec3 dancer, Vec3 me) {
		server.runOnServer(s -> {
			boss(s).setPassive(true);
			boss(s).place(HOME.add(dancer), yaw + 180);
		});
		float yaw = (float) Math.toDegrees(Math.atan2(-(dancer.x - me.x), dancer.z - me.z));
		tp(HOME.x + me.x, HOME.y, HOME.z + me.z, yaw, -8);
		context.waitTicks(12);
		restore();
	}

	private void perform(int number) {
		server.runOnServer(s -> boss(s).perform(player(s).level(), number, player(s)));
	}

	private void hitBoss(float amount) {
		server.runOnServer(s -> {
			boss(s).setInvulnerableTime(0);
			boss(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), amount);
		});
	}
}
