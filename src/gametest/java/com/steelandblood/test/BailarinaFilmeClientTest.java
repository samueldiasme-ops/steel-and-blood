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
import com.steelandblood.entity.BallerinaAnim;
import com.steelandblood.entity.BallerinaEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;
import com.steelandblood.item.MusicBoxItem;
import com.steelandblood.world.BossDrawings;
import com.steelandblood.world.MapPatch;
import com.steelandblood.world.MirrorLake;

/** Só grava o vídeo da luta da Bailarina; não entra nos testes de sempre. */
public class BailarinaFilmeClientTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(458, 69, 146);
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

	private void ready(Vec3 dancer, Vec3 player, Vec3 eye, Vec3 target) {
		server.runOnServer(s -> {
			boss(s).setPassive(true);
			boss(s).place(HOME.add(dancer));
		});
		me = player;
		look(eye, target);
		tp(HOME.x + me.x, HOME.y, HOME.z + me.z, 180, 0);
		context.waitTicks(14);
		restore();
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		context.waitTicks(2);
	}

	/** Foge de lado: anda para um lado no aviso e volta quando ela sai. */
	private Vec3 dodge() {
		Vec3 her = ask(boss -> boss.position()).subtract(HOME);
		Vec3 away = me.subtract(her).multiply(1, 0, 1).normalize();
		Vec3 side = new Vec3(-away.z, 0, away.x);
		Vec3 a = me.add(side.scale(4)), b = me.subtract(side.scale(4));
		return a.length() < b.length() ? a : b;
	}

	private void swing(float amount) {
		context.getInput().pressKey(options -> options.keyAttack);
		hitBoss(amount);
	}

	private void beat(int ticks) {
		for (int i = 0; i < ticks; i++) {
			Vec3 her = ask(boss -> boss.position()).subtract(HOME);
			Vec3 near = her.add(me.subtract(her).normalize().scale(2.1));
			step(near, 0.3);

			if (i > 8 && i % 13 == 0) {
				swing(9);
			}
		}
	}

	private void movie() {
		context.runOnClient(client -> new java.io.File(client.gameDirectory, "screenshots").mkdirs());
		film = "vbaila";
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(HOME.x + 1, HOME.y, HOME.z + 14, 180, 0);
		FilmCamera.look(HOME.add(-7, 7, 12), HOME.add(0, -2, 0));

		for (int i = 0; i < 44; i++) {
			FilmCamera.look(HOME.add(-7 + i * 0.1, 7 - i * 0.05, 12 - i * 0.07), HOME.add(0, -2, 0));
			tick();
		}

		FilmCamera.at = null;
		tp(HOME.x + 1, HOME.y, HOME.z + 9, 180, 0);

		for (int i = 0; i < 246; i++) {
			tick();
		}

		// risco no gelo
		ready(new Vec3(-15, 0, -4), new Vec3(2, 0, 3), new Vec3(2, 6.5, 17), new Vec3(0, 1, 0));
		server.runOnServer(s -> boss(s).perform(player(s).level(), 0, player(s)));

		for (int i = 0; i < 112; i++) {
			step(anim() == BallerinaAnim.TURN ? me : dodge(), 0.29);
		}

		// pião
		ready(Vec3.ZERO, new Vec3(0, 0, 6), new Vec3(-4, 8.5, 13.5), new Vec3(0, 1, 0));
		server.runOnServer(s -> boss(s).perform(player(s).level(), 1, player(s)));

		for (int i = 0; i < 92; i++) {
			float gap = ask(boss -> boss.anim() == BallerinaAnim.SPIN ? boss.gapNow(Math.max(20, boss.animTime(0)) - 4) : 0F);
			step(new Vec3(Math.sin(Math.toRadians(gap)) * 6, 0, Math.cos(Math.toRadians(gap)) * 6), 0.4);
		}

		// salto e a brecha
		ready(new Vec3(-11, 0, -3), new Vec3(3, 0, 2), new Vec3(-2, 5.5, 18), new Vec3(-1, 2, 0));
		server.runOnServer(s -> boss(s).perform(player(s).level(), 2, player(s)));

		for (int i = 0; i < 68 && anim() != BallerinaAnim.STUCK; i++) {
			int t = i % 32;
			step(t < 16 ? me : dodge(), 0.3);
		}

		Vec3 stuck = ask(boss -> boss.position()).subtract(HOME);
		look(stuck.add(4.5, 2.6, 7.5), stuck.add(0, 2, 0));
		beat(56);

		// dueto
		server.runOnServer(s -> boss(s).skipTo(player(s).level(), 2));
		ready(new Vec3(4, 0, -2), new Vec3(0, 0, 8), new Vec3(0, 4.5, 15), new Vec3(0, 2.6, 0));
		server.runOnServer(s -> boss(s).perform(player(s).level(), 3, player(s)));

		for (int i = 0; i < 130 && anim() != BallerinaAnim.TURN || i < 40; i++) {
			step(me, 0);
		}

		look(new Vec3(1, 4.6, 17.5), new Vec3(0, 1.7, 5));
		context.getInput().holdKey(options -> options.keyShift);

		for (int i = 0; i < 260 && anim() != BallerinaAnim.WATCH; i++) {
			step(me, 0);
		}

		context.getInput().releaseKey(options -> options.keyShift);
		Vec3 a = ask(boss -> boss.position()), b = ask(boss -> boss.twin().position());
		Vec3 middle = a.lerp(b, 0.5);
		Vec3 across = b.subtract(a).cross(new Vec3(0, 1, 0)).normalize();
		across = middle.add(across).subtract(HOME).length() < middle.subtract(across).subtract(HOME).length() ? across : across.scale(-1);
		FilmCamera.look(middle.add(across.scale(Math.max(8, a.distanceTo(b) * 0.7))).add(0, 5.5, 0), middle.add(0, 0.6, 0));
		beat(54);

		// escuro
		server.runOnServer(s -> boss(s).skipTo(player(s).level(), 2));
		ready(Vec3.ZERO, new Vec3(2, 0, 7), new Vec3(4, 5.5, 16), new Vec3(0, 1.6, 1));
		hitBoss(5000);

		for (int i = 0; i < 50; i++) {
			step(me, 0);
		}

		photo("z1-terceira");
		outside(false);
		context.waitTicks(3);
		photo("z2-primeira");
		outside(true);
		context.waitTicks(3);
		server.runOnServer(s -> boss(s).setPassive(false));

		for (int i = 0; i < 190; i++) {
			step(ask(boss -> boss.isDark() ? boss.light() : HOME.add(me)).subtract(HOME), 0.26);
		}

		for (int i = 0; i < 160 && anim() != BallerinaAnim.STUCK; i++) {
			step(ask(boss -> boss.light()).subtract(HOME), 0.26);
		}

		beat(40);
		server.runOnServer(s -> boss(s).setPassive(true));
		hitBoss(5000);
		FilmCamera.at = null;

		for (int i = 0; i < 356; i++) {
			tick();
		}

		film = null;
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

	private static BallerinaEntity boss(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.BALLERINA, boss -> !boss.isTwin()).get(0);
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

	private BallerinaAnim anim() {
		return server.computeOnServer(s -> boss(s).anim());
	}

	private <T> T ask(java.util.function.Function<BallerinaEntity, T> what) {
		return server.computeOnServer(s -> what.apply(boss(s)));
	}

	private boolean until(Predicate<BallerinaEntity> wanted, int most) {
		for (int i = 0; i < most; i++) {
			if (server.computeOnServer(s -> wanted.test(boss(s)))) {
				return true;
			}

			roll(1);
		}

		return false;
	}

	private boolean until(BallerinaAnim anim, int most) {
		return until(boss -> boss.anim() == anim, most);
	}

	/** Ela parada num ponto, o jogador em outro, os dois contados a partir do meio do lago. */
	private void stage(Vec3 dancer, Vec3 me) {
		server.runOnServer(s -> {
			boss(s).setPassive(true);
			boss(s).place(HOME.add(dancer));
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
