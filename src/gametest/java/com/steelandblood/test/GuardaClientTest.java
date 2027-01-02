package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.SkeletonGuardEntity;

/** Esqueleto Guarda: alerta, espada, escudada, brecha e morte osso por osso. */
public class GuardaClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private BlockPos base;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.fov().set(70);
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(60);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:show_advancement_messages false");
			server.runCommand("gamerule minecraft:natural_health_regeneration false");
			server.runCommand("time set 6000");
			base = server.computeOnServer(s -> player(s).blockPosition());
			server.runCommand("fill ~-14 ~-1 ~-14 ~14 ~-1 ~14 minecraft:deepslate_tiles");
			alert();
			fight();
			shields();
			death();
		}

		System.out.println("SABTEST FIM falhas=" + failures.size());

		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("; ", failures));
		}
	}

	private void check(String name, boolean ok, String detail) {
		System.out.println("SABTEST " + (ok ? "OK    " : "FALHA ") + name + " (" + detail + ")");

		if (!ok) {
			failures.add(name + " " + detail);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static SkeletonGuardEntity guard(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.SKELETON_GUARD, g -> true).stream().findFirst().orElse(null);
	}

	private void tp(double x, double z, float yaw, float pitch) {
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(),
				base.getZ() + z, yaw, pitch));
	}

	private void spawn(double z) {
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(75);
		server.runCommand("kill @e[type=item]");
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			SkeletonGuardEntity guard = ModEntities.SKELETON_GUARD.create(level, EntitySpawnReason.COMMAND);
			guard.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + z, 0, 0);
			level.addFreshEntity(guard);
		});
	}

	private int anim() {
		return server.computeOnServer(s -> guard(s) == null ? -1 : guard(s).anim());
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private void heal() {
		server.runOnServer(s -> {
			player(s).setHealth(20);
			player(s).damageCooldownTime = 0;
			player(s).getFoodData().setFoodLevel(20);
		});
	}

	private void alert() {
		server.runCommand("gamemode survival @p");
		tp(0.5, 6, 180, -8);
		spawn(-5);
		int seen = -1;

		for (int i = 0; i < 60 && seen < 0; i++) {
			context.waitTick();
			seen = anim() == SkeletonGuardEntity.ALERT ? i : -1;
		}

		check("ele avisa quando vê alguém", seen >= 0, "em " + seen + " ticks");
		context.waitTicks(11);
		context.takeScreenshot("g1-alerta");
		Vec3 where = server.computeOnServer(s -> guard(s).position());
		context.waitTicks(10);
		check("parado enquanto avisa", server.computeOnServer(s -> guard(s).position().distanceTo(where)) < 0.3, "");
		context.waitTicks(40);
		check("e depois vem de escudo erguido", anim() == SkeletonGuardEntity.GUARD, "gesto " + anim());
		context.takeScreenshot("g2-escudo");
	}

	/** Espera um golpe terminar de acertar e devolve quanto tirou. */
	private float next(int move, String photo) {
		for (int i = 0; i < 900; i++) {
			context.waitTick();
			int now = anim();

			if (now != move) {
				// fica por perto e com a vida cheia até vir o golpe certo
				if (i % 20 == 0) {
					heal();
					near(3);
				}

				continue;
			}

			heal();
			near(3);
			int until = move == SkeletonGuardEntity.BASH ? SkeletonGuardEntity.BASH_HIT : SkeletonGuardEntity.HIT_TICK;
			context.waitTicks(until - 6);
			context.takeScreenshot(photo + "-prepara");

			for (int k = 0; k < 14; k++) {
				context.waitTick();
				float left = health();

				if (left < 20) {
					context.waitTicks(1);
					context.takeScreenshot(photo + "-acerta");
					return 20 - left;
				}
			}

			return 0;
		}

		return -1;
	}

	/** Coloca o jogador na frente dele. */
	private void near(double distance) {
		server.runOnServer(s -> {
			SkeletonGuardEntity guard = guard(s);
			Vec3 front = guard.position().add(Vec3.directionFromRotation(0, guard.getYRot()).scale(distance));
			player(s).teleportTo(player(s).level(), front.x, base.getY(), front.z, java.util.Set.of(), guard.getYRot() + 180, -14, true);
		});
	}

	private void fight() {
		float sword = next(SkeletonGuardEntity.ATTACK, "g3-espada");
		check("a espada tira 5 corações", Math.abs(sword - SkeletonGuardEntity.DAMAGE) < 0.1, sword + "");
		float bash = next(SkeletonGuardEntity.BASH, "g4-escudada");
		check("a escudada tira 3 corações", Math.abs(bash - SkeletonGuardEntity.BASH_DAMAGE) < 0.1, bash + "");
		double from = server.computeOnServer(s -> (double) player(s).distanceTo(guard(s)));
		context.waitTicks(16);
		double to = server.computeOnServer(s -> (double) player(s).distanceTo(guard(s)));
		check("e empurra longe", to > 5.5, from + " -> " + to + " blocos");
		context.takeScreenshot("g5-empurrao");
	}

	/** Bate de frente e diz se machucou. */
	private boolean hit(boolean axe) {
		return server.computeOnServer(s -> {
			SkeletonGuardEntity guard = guard(s);
			ServerPlayer player = player(s);
			Vec3 front = guard.position().add(Vec3.directionFromRotation(0, guard.yBodyRot).scale(3));
			player.teleportTo(player.level(), front.x, base.getY(), front.z, java.util.Set.of(), guard.getYRot() + 180, 0, true);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(axe ? Items.IRON_AXE : Items.IRON_SWORD));
			guard.damageCooldownTime = 0;
			float before = guard.getHealth();
			guard.hurtServer(player.level(), player.damageSources().playerAttack(player), 4);
			return guard.getHealth() < before;
		});
	}

	private void shields() {
		// logo depois da escudada vem a brecha
		for (int i = 0; i < 60 && anim() == SkeletonGuardEntity.BASH; i++) {
			context.waitTick();
		}

		context.waitTicks(4);
		check("depois da escudada a guarda fica aberta", hit(false), "gesto " + anim());
		context.takeScreenshot("g6-brecha");
		heal();

		for (int i = 0; i < 200 && anim() != SkeletonGuardEntity.GUARD; i++) {
			context.waitTick();
			heal();
		}

		check("de escudo erguido ele defende", anim() == SkeletonGuardEntity.GUARD && !hit(false), "gesto " + anim());
		check("o machado abre a guarda", hit(true), "");
		heal();
	}

	private void death() {
		server.runCommand("gamemode creative @p");
		spawn(0);
		tp(0.5, 6.5, 180, 8);
		context.waitTicks(20);
		server.runOnServer(s -> guard(s).hurtServer(player(s).level(), player(s).damageSources().genericKill(), 1000));
		int[] marks = { 3, 10, 16, 20, 26, 30, 34, 38, 42, 48, 56, 60 };
		int now = 0;

		for (int mark : marks) {
			context.waitTicks(mark - now);
			now = mark;

			if (mark == 48) {
				check("os ossos ficam no chão antes de sumir", guard48(), "");
			}

			context.takeScreenshot("h" + mark);
		}

		context.waitTicks(15);
		check("no fim vira pó", server.computeOnServer(s -> guard(s) == null), "");
		check("e deixa ossos para o jogador", server.computeOnServer(s -> player(s).level().getEntitiesOfClass(ItemEntity.class,
				player(s).getBoundingBox().inflate(16), item -> item.getItem().is(Items.BONE)).size()) > 0, "");
	}

	private boolean guard48() {
		return server.computeOnServer(s -> guard(s) != null);
	}
}
