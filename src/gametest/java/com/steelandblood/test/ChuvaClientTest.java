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
import com.steelandblood.entity.UmbrellaEntity;

/** Guarda-Chuva-Viva: impulsos, giro, raio, estocada, ponta cravada e morte. */
public class ChuvaClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private BlockPos base;
	private String world = "minecraft:overworld";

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
			server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("gamerule minecraft:advance_time false");
			look();
			bolt();
			stab();
			miss();
			death();
			lake();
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

	private static UmbrellaEntity umbrella(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.UMBRELLA, g -> true).stream()
				.min(java.util.Comparator.comparingDouble(g -> g.distanceTo(player(s)))).orElse(null);
	}

	private void tp(double x, double z, float yaw, float pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in " + world + " run tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(),
				base.getZ() + z, yaw, pitch));
	}

	private void spawn(double z) {
		server.runCommand("kill @e[type=sab:guarda_chuva_viva]");
		context.waitTicks(105);
		server.runCommand("kill @e[type=item]");
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			UmbrellaEntity mob = ModEntities.UMBRELLA.create(level, EntitySpawnReason.COMMAND);
			mob.snapTo(base.getX() + 0.5, base.getY() + 1.4, base.getZ() + z, 0, 0);
			level.addFreshEntity(mob);
		});
	}

	private int anim() {
		return server.computeOnServer(s -> umbrella(s) == null ? -1 : umbrella(s).animId());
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
			Vec3 to = umbrella(s).position().subtract(player.position());
			float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90 + (toward ? 0 : 180);
			player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), yaw, toward ? -6 : 0, true);
		});
	}

	private double distance() {
		return server.computeOnServer(s -> umbrella(s) == null ? -1.0 : (double) umbrella(s).distanceTo(player(s)));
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

	private void look() {
		server.runCommand("gamemode creative @p");
		tp(0.5, 5, 180, -8);
		spawn(-1);
		context.waitTicks(20);
		context.takeScreenshot("u01-parada");
		server.runCommand("gamemode survival @p");
		check("gira quando vê alguém", waitFor(UmbrellaEntity.NOTICE, 60), "gesto " + anim());
		context.waitTicks(7);
		context.takeScreenshot("u02-gira");
		context.waitTicks(7);
		context.takeScreenshot("u03-abre");
		heal();
		tp(0.5, 12, 180, -4);
		check("nada até o jogador", waitFor(UmbrellaEntity.SWIM, 200), "gesto " + anim());
		context.waitTicks(3);
		context.takeScreenshot("u04-nada");
	}

	private void bolt() {
		tp(0.5, 5, 180, -8);
		spawn(-1);
		heal();
		server.runOnServer(s -> umbrella(s).begin(player(s)));
		context.waitTicks(10);
		context.takeScreenshot("u05-carrega");
		context.waitTicks(8);
		context.takeScreenshot("u06-quase");
		context.waitTicks(4);
		context.takeScreenshot("u07-raio");
		context.waitTicks(3);
		check("raio tira 2,5 corações", health() == 15, "vida " + health());
		context.waitTicks(6);
	}

	private void stab() {
		tp(0.5, 5, 180, -8);
		spawn(-1.5);
		heal();
		server.runOnServer(s -> umbrella(s).dive());
		context.waitTicks(5);
		context.takeScreenshot("u08-vira");
		context.waitTicks(6);
		context.takeScreenshot("u09-mira");
		context.waitTicks(4);
		context.takeScreenshot("u10-mergulha");
		context.waitTicks(8);
		check("estocada tira 3 corações", health() == 14, "vida " + health());
		check("crava no chão", waitFor(UmbrellaEntity.STUCK, 20), "gesto " + anim());
	}

	private void miss() {
		tp(0.5, 5, 180, -8);
		spawn(-1.5);
		heal();
		server.runOnServer(s -> umbrella(s).dive());
		context.waitTicks(10);
		tp(4.5, 5, 140, 8);
		check("quem sai da frente escapa", waitFor(UmbrellaEntity.STUCK, 30) && health() == 20, "vida " + health());
		Vec3 at = server.computeOnServer(s -> umbrella(s).position());
		turn(true);
		context.waitTicks(6);
		context.takeScreenshot("u11-cravada");
		context.waitTicks(16);
		check("fica presa no lugar", anim() == UmbrellaEntity.STUCK
				&& server.computeOnServer(s -> umbrella(s).position().distanceTo(at)) < 0.1, "gesto " + anim());
		check("dá para bater nela presa", server.computeOnServer(s -> {
			float before = umbrella(s).getHealth();
			umbrella(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 5);
			return umbrella(s).getHealth() < before;
		}), "");
		check("depois abre de estalo", waitFor(UmbrellaEntity.POP, 30), "gesto " + anim());
		context.waitTicks(2);
		context.takeScreenshot("u12-abre");
		context.waitTicks(3);
		context.takeScreenshot("u13-desvira");
		context.waitTicks(30);
		double up = server.computeOnServer(s -> umbrella(s).getY() - base.getY());
		check("e volta a flutuar", up > 0.8 && up < 3.2, "altura " + up);
	}

	private void death() {
		server.runCommand("gamemode creative @p");
		tp(0.5, 5, 180, -10);
		spawn(-1);
		context.waitTicks(25);
		server.runOnServer(s -> {
			umbrella(s).setTarget(null);
			umbrella(s).hurtServer(player(s).level(), player(s).damageSources().genericKill(), 1000);
		});
		int[] marks = { 4, 9, 17, 22, 25, 29, 33, 37, 42, 48, 53, 58, 64, 72, 78, 84 };
		int now = 0;

		for (int mark : marks) {
			context.waitTicks(mark - now);
			now = mark;
			context.takeScreenshot("m" + (mark < 10 ? "0" : "") + mark);

			if (mark == 48) {
				double up = server.computeOnServer(s -> umbrella(s) == null ? -9 : umbrella(s).getY() - base.getY());
				check("cai no chão depois do raio", Math.abs(up) < 0.1, "altura " + up);
			}
		}

		context.waitTicks(12);
		check("no fim ela some", server.computeOnServer(s -> umbrella(s) == null), "");
	}

	/** No lago de verdade: tem que usar os dois ataques e não se perder. */
	private void lake() {
		server.runCommand("gamemode creative @p");
		server.runCommand("execute as @p at @s run sab quadro");
		context.waitTicks(60);
		world = "sab:quadro";
		server.runCommand("execute in sab:quadro run tp @p 724.5 90 222.5");
		context.waitTicks(120);
		base = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();

			for (int r = 0; r < 60; r += 2) {
				for (int k = 0; k < 24; k++) {
					int x = 724 + (int) (Math.cos(k * Math.PI / 12) * r);
					int z = 222 + (int) (Math.sin(k * Math.PI / 12) * r);
					int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
					boolean flat = !com.steelandblood.world.BossAreas.contains(level, new BlockPos(x, y, z));

					for (int dx = -5; dx <= 5 && flat; dx++) {
						for (int dz = -5; dz <= 5 && flat; dz++) {
							flat = Math.abs(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz) - y) <= 1
									&& level.getFluidState(new BlockPos(x + dx, y - 1, z + dz)).isEmpty();
						}
					}

					if (flat) {
						return new BlockPos(x, y, z);
					}
				}
			}

			return new BlockPos(724, 66, 222);
		});
		System.out.println("SABTEST OK    praia " + base);
		tp(0.5, 0.5, 180, -4);
		context.waitTicks(40);
		spawn(-9);
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();

			for (int i = -1; i <= 1; i += 2) {
				UmbrellaEntity mob = ModEntities.UMBRELLA.create(level, EntitySpawnReason.COMMAND);
				mob.snapTo(base.getX() + i * 4, base.getY() + 1.4, base.getZ() - 7, 0, 0);
				level.addFreshEntity(mob);
			}
		});
		context.waitTicks(15);
		context.takeScreenshot("l1-tres-na-praia");
		server.runCommand("kill @e[type=sab:guarda_chuva_viva]");
		spawn(-9);
		server.runCommand("gamemode survival @p");
		int bolts = 0;
		int dives = 0;
		int last = 0;
		double far = 0;

		for (int i = 0; i < 900; i++) {
			context.waitTick();
			int now = anim();

			if (now != last) {
				bolts += now == UmbrellaEntity.ZAP ? 1 : 0;
				dives += now == UmbrellaEntity.DIVE ? 1 : 0;

				if (now == UmbrellaEntity.DIVE && dives == 1) {
					turn(true);
					context.waitTicks(9);
					context.takeScreenshot("l2-mergulho-na-praia");
				}
			}

			last = now;
			far = Math.max(far, distance());

			if (i % 100 == 0) {
				System.out.println("SABTEST lago " + i + ": gesto " + now + " a " + distance() + " blocos, altura "
						+ server.computeOnServer(s -> umbrella(s) == null ? -9 : umbrella(s).getY() - player(s).getY()));
			}

			if (i % 20 == 0) {
				heal();
			}
		}

		check("no lago ela usa os dois ataques", bolts >= 3 && dives >= 2, bolts + " raios e " + dives + " estocadas em 45 s");
		check("e fica por perto", far < 20, "no máximo a " + far + " blocos");
	}
}
