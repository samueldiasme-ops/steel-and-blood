package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.PapaSonhosEntity;

/** Papa-Sonhos: a caça, a mordida, as garras, a tocha e a morte. */
public class PapaClientTest implements FabricClientGameTest {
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
			server.runCommand("time set 14500");
			base = server.computeOnServer(s -> player(s).blockPosition());
			server.runCommand("fill ~-14 ~-1 ~-14 ~14 ~-1 ~14 minecraft:deepslate_tiles");
			server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("gamerule minecraft:advance_time false");
			hunt();
			devour();
			rescue();
			claws();
			torch();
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

	private static PapaSonhosEntity papa(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.PAPA_SONHOS, g -> true).stream().findFirst().orElse(null);
	}

	private void tp(double x, double z, float yaw, float pitch) {
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(),
				base.getZ() + z, yaw, pitch));
	}

	private void spawn(double z) {
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(105);
		server.runCommand("kill @e[type=item]");
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			PapaSonhosEntity papa = ModEntities.PAPA_SONHOS.create(level, EntitySpawnReason.COMMAND);
			papa.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + z, 0, 0);
			level.addFreshEntity(papa);
		});
	}

	private int anim() {
		return server.computeOnServer(s -> papa(s) == null ? -1 : papa(s).anim());
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private void heal() {
		server.runOnServer(s -> {
			player(s).setHealth(20);
			player(s).setInvulnerableTime(0);
			player(s).getFoodData().setFoodLevel(20);
		});
	}

	/** Vira a cabeça do jogador para ele, ou para o lado oposto. */
	private void turn(boolean toward) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Vec3 to = papa(s).position().subtract(player.position());
			float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90 + (toward ? 0 : 180);
			player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), yaw, toward ? -6 : 0, true);
		});
	}

	private double distance() {
		return server.computeOnServer(s -> (double) papa(s).distanceTo(player(s)));
	}

	private boolean waitFor(int wanted, int ticks) {
		for (int i = 0; i < ticks; i++) {
			if (anim() == wanted) {
				return true;
			}

			context.waitTick();
		}

		return anim() == wanted;
	}

	private void hunt() {
		server.runCommand("gamemode survival @p");
		tp(0.5, 7, 180, -6);
		spawn(-6);
		context.waitTicks(20);
		context.takeScreenshot("p1-isca");
		check("apaga a lua", waitFor(PapaSonhosEntity.DARK, 200), "gesto " + anim());
		context.waitTicks(16);
		context.takeScreenshot("p2-olhos");
		check("e volta rastejando", waitFor(PapaSonhosEntity.STALK, 60) || anim() == PapaSonhosEntity.STARE, "gesto " + anim());
		double far = distance();
		check("reaparece longe", far > 5, far + " blocos");
		turn(true);
		context.waitTicks(4);
		check("congela quando é visto", anim() == PapaSonhosEntity.STARE, "gesto " + anim());
		double seen = distance();
		context.takeScreenshot("p3-congelado");
		context.waitTicks(20);
		check("e não sai do lugar", Math.abs(distance() - seen) < 0.4, seen + " -> " + distance());
		turn(false);
		context.waitTicks(8);
		double near = distance();
		check("anda quando ninguém olha", near < seen - 0.6, seen + " -> " + near);
	}

	/** Deixa ele chegar pelas costas até vir o golpe pedido. */
	private boolean attack(int move) {
		for (int i = 0; i < 2400; i++) {
			int now = anim();

			if (now == move) {
				return true;
			}

			if (i % 10 == 0) {
				heal();
			}

			// se ele escolheu o outro golpe, começa de novo
			if (now == (move == PapaSonhosEntity.DEVOUR ? PapaSonhosEntity.SLASH : PapaSonhosEntity.DEVOUR)) {
				spawn(-4);
				tp(0.5, 5, 0, 0);
			}

			context.waitTick();
		}

		return false;
	}

	private void devour() {
		check("ele ataca pelas costas e agarra", attack(PapaSonhosEntity.DEVOUR), "gesto " + anim());
		heal();
		turn(true);
		context.waitTicks(11);
		context.takeScreenshot("p4-abre");
		context.waitTicks(11);
		check("o jogador fica preso", server.computeOnServer(s -> player(s).isPassenger()), "");
		context.takeScreenshot("p5-preso");
		float before = health();
		context.waitTicks(12);
		float bite = before - health();
		check("a mordida tira 7 corações", Math.abs(bite - PapaSonhosEntity.BITE_DAMAGE) < 0.1, bite + "");
		context.takeScreenshot("p6-mordida");
		context.waitTicks(12);
		check("e solta", !server.computeOnServer(s -> player(s).isPassenger()), "");
	}

	private void rescue() {
		heal();
		check("agarra de novo", attack(PapaSonhosEntity.DEVOUR), "");
		heal();
		context.waitTicks(18);
		boolean held = server.computeOnServer(s -> player(s).isPassenger());
		server.runOnServer(s -> papa(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 11));
		context.waitTicks(2);
		boolean free = !server.computeOnServer(s -> player(s).isPassenger());
		context.waitTicks(18);
		check("bater forte nele solta antes da mordida", held && free && health() == 20, held + " " + free + " vida " + health());
	}

	private void claws() {
		heal();
		check("também usa as garras", attack(PapaSonhosEntity.SLASH), "gesto " + anim());
		heal();
		turn(true);
		context.waitTicks(15);
		context.takeScreenshot("p7-garras");
		context.waitTicks(20);
		float taken = 20 - health();
		check("cada garra tira 3 corações e meio", Math.abs(taken - 14) < 0.1 || Math.abs(taken - 7) < 0.1, taken + "");
		check("mais forte que o Esqueleto Guarda", papaHealth() > 80 && PapaSonhosEntity.BITE_DAMAGE > 10, "vida " + papaHealth());
	}

	private float papaHealth() {
		return server.computeOnServer(s -> papa(s).getMaxHealth());
	}

	private void torch() {
		heal();
		spawn(0);
		tp(0.5, 4, 180, 0);
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH)));
		check("a tocha ainda assusta", waitFor(PapaSonhosEntity.COVER, 60), "gesto " + anim());
		context.waitTicks(10);
		context.takeScreenshot("p8-tocha");
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
	}

	private void death() {
		server.runCommand("gamemode creative @p");
		server.runCommand("effect clear @p");
		spawn(-1);
		tp(0.5, 6, 180, -8);
		context.waitTicks(20);
		server.runOnServer(s -> papa(s).hurtServer(player(s).level(), player(s).damageSources().genericKill(), 1000));
		int[] marks = { 4, 12, 24, 38, 42, 46, 52, 58, 64, 68, 72, 78, 81, 87, 93 };
		int now = 0;

		for (int mark : marks) {
			context.waitTicks(mark - now);
			now = mark;
			context.takeScreenshot("m" + (mark < 10 ? "0" : "") + mark);
		}

		context.waitTicks(12);
		check("no fim ele some", server.computeOnServer(s -> papa(s) == null), "");
	}
}
