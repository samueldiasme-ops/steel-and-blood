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
import com.steelandblood.entity.SailorEntity;

/** Marujo da Garrafa: continência, beliscão, rolha, garrafa rolando, tontura e morte. */
public class MarujoClientTest implements FabricClientGameTest {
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
			pinch();
			cork();
			roll();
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

	private static SailorEntity sailor(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.SAILOR, g -> true).stream()
				.min(java.util.Comparator.comparingDouble(g -> g.distanceTo(player(s)))).orElse(null);
	}

	private void tp(double x, double z, float yaw, float pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in " + world + " run tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(),
				base.getZ() + z, yaw, pitch));
	}

	private void spawn(double z) {
		server.runCommand("kill @e[type=sab:marujo_da_garrafa]");
		context.waitTicks(105);
		server.runCommand("kill @e[type=item]");
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			SailorEntity mob = ModEntities.SAILOR.create(level, EntitySpawnReason.COMMAND);
			mob.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + z, 0, 0);
			level.addFreshEntity(mob);
		});
	}

	private int anim() {
		return server.computeOnServer(s -> sailor(s) == null ? -1 : sailor(s).animId());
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

	/** Vira a cabeça do jogador para ele, ou para o lado oposto. */
	private void turn(boolean toward) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Vec3 to = sailor(s).position().subtract(player.position());
			float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90 + (toward ? 0 : 180);
			player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), yaw, toward ? -6 : 0, true);
		});
	}

	private double distance() {
		return server.computeOnServer(s -> sailor(s) == null ? -1.0 : (double) sailor(s).distanceTo(player(s)));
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
		tp(0.5, 4, 180, 12);
		spawn(0);
		context.waitTicks(20);
		context.takeScreenshot("a01-parado");
		tp(0.5, 7, 180, 6);
		server.runCommand("gamemode survival @p");
		check("bate continência quando vê alguém", waitFor(SailorEntity.NOTICE, 80), "gesto " + anim());
		context.waitTicks(10);
		context.takeScreenshot("a02-continencia");
		check("depois vem de lado", waitFor(SailorEntity.WALK, 60), "gesto " + anim());
		context.waitTicks(4);
		context.takeScreenshot("a03-anda");
	}

	/** Espera um gesto dele, sem deixar o jogador morrer nem ficar longe. */
	private boolean until(int wanted, double z) {
		for (int i = 0; i < 700; i++) {
			if (anim() == wanted) {
				return true;
			}

			context.waitTick();

			if (i % 20 == 0) {
				heal();
			}

			if (i % 60 == 30) {
				tp(0.5, z, 180, 8);
			}
		}

		return false;
	}

	private void pinch() {
		tp(0.5, 3, 180, 8);
		spawn(0);
		check("belisca de perto", until(SailorEntity.PINCH, 2), "gesto " + anim());
		heal();
		context.waitTicks(5);
		context.takeScreenshot("a04-arma");
		context.waitTicks(6);
		check("beliscão tira 1 coração", health() == 18, "vida " + health());
	}

	private void cork() {
		tp(0.5, 6, 180, 6);
		spawn(0);
		heal();
		server.runOnServer(s -> {
			sailor(s).setTarget(player(s));
			sailor(s).shoot();
		});
		context.waitTicks(6);
		context.takeScreenshot("a05-sacode");
		context.waitTicks(3);
		context.takeScreenshot("a06-rolha");
		context.waitTicks(11);
		check("rolha tira 1 coração", health() == 18, "vida " + health());
		context.takeScreenshot("a07-rolha-nova");
		context.waitTicks(2);
		context.takeScreenshot("a08-tampa");
	}

	private void roll() {
		tp(0.5, 6, 180, 8);
		spawn(0);
		heal();
		server.runOnServer(s -> {
			sailor(s).setTarget(player(s));
			sailor(s).hide();
		});
		context.waitTicks(12);
		context.takeScreenshot("a09-fechado");
		check("fechado, não leva dano", server.computeOnServer(s -> {
			float before = sailor(s).getHealth();
			sailor(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 8);
			return sailor(s).isShut() && sailor(s).getHealth() == before;
		}), "");
		server.runOnServer(s -> {
			sailor(s).setTarget(player(s));
			sailor(s).roll();
		});
		context.waitTicks(8);
		context.takeScreenshot("b01-tomba");
		context.waitTicks(4);
		context.takeScreenshot("b02-rola");
		context.waitTicks(14);
		check("rolar tira 2 corações", health() == 16, "vida " + health());
		check("e deixa ele tonto", waitFor(SailorEntity.DIZZY, 30), "gesto " + anim());
		context.waitTicks(12);
		turn(true);
		context.waitTicks(3);
		context.takeScreenshot("b03-tonto");
		check("tonto, leva dano", server.computeOnServer(s -> {
			float before = sailor(s).getHealth();
			sailor(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 8);
			return sailor(s).getHealth() < before && !sailor(s).isShut();
		}), "");
		// quem sai da frente escapa
		tp(0.5, 6, 180, 8);
		spawn(0);
		heal();
		server.runOnServer(s -> {
			sailor(s).setTarget(player(s));
			sailor(s).roll();
		});
		context.waitTicks(10);
		tp(4.5, 6, 140, 8);
		check("quem sai da frente escapa", waitFor(SailorEntity.DIZZY, 40) && health() == 20, "vida " + health());
		double went = server.computeOnServer(s -> sailor(s).getZ() - base.getZ());
		check("rola uns 8 blocos", went > 6.5 && went < 9.5, went + " blocos");
	}

	private void death() {
		server.runCommand("gamemode creative @p");
		tp(0.5, 5, 180, 4);
		spawn(0);
		context.waitTicks(25);
		server.runOnServer(s -> {
			sailor(s).getNavigation().stop();
			// de frente para a câmera, no lugar certo
			sailor(s).snapTo(base.getX() + 0.5, base.getY(), base.getZ(), 0, 0);
			sailor(s).hurtServer(player(s).level(), player(s).damageSources().genericKill(), 1000);
		});
		int[] marks = { 4, 9, 13, 20, 25, 28, 32, 37, 43, 49, 54, 58, 63, 70, 77, 82 };
		int now = 0;

		for (int mark : marks) {
			context.waitTicks(mark - now);
			now = mark;
			context.takeScreenshot("m" + (mark < 10 ? "0" : "") + mark);
		}

		context.waitTicks(14);
		check("no fim ele some", server.computeOnServer(s -> sailor(s) == null), "");
	}

	/** No lago de verdade: tem que usar os três ataques e não se perder. */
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
		spawn(-4);
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();

			for (int i = -1; i <= 1; i += 2) {
				SailorEntity mob = ModEntities.SAILOR.create(level, EntitySpawnReason.COMMAND);
				mob.snapTo(base.getX() + 0.5 + i * 2.8, base.getY(), base.getZ() - 3, 0, 0);
				level.addFreshEntity(mob);
			}
		});
		context.waitTicks(15);
		context.takeScreenshot("l1-tres-na-praia");
		server.runCommand("kill @e[type=sab:marujo_da_garrafa]");
		spawn(-6);
		server.runCommand("gamemode survival @p");
		int corks = 0;
		int rolls = 0;
		int pinches = 0;
		int last = 0;
		double far = 0;

		for (int i = 0; i < 900; i++) {
			context.waitTick();
			int now = anim();

			if (now != last) {
				corks += now == SailorEntity.SHOOT ? 1 : 0;
				rolls += now == SailorEntity.ROLL ? 1 : 0;
				pinches += now == SailorEntity.PINCH ? 1 : 0;

				if (now == SailorEntity.ROLL && rolls == 1) {
					turn(true);
					context.waitTicks(9);
					context.takeScreenshot("l2-rolando-na-praia");
				}
			}

			last = now;
			far = Math.max(far, distance());

			if (i % 100 == 0) {
				System.out.println("SABTEST lago " + i + ": gesto " + now + " a " + distance() + " blocos, altura "
						+ server.computeOnServer(s -> sailor(s) == null ? -9 : sailor(s).getY() - player(s).getY()));
			}

			if (i % 160 == 159) {
				// afasta um pouco: de longe ele atira e rola
				server.runOnServer(s -> sailor(s).snapTo(base.getX() + 0.5, base.getY(), base.getZ() - 5.5, 0, 0));
			}

			if (i % 20 == 0) {
				heal();
			}
		}

		check("no lago ele usa os três ataques", corks >= 1 && rolls >= 1 && pinches >= 2,
				corks + " rolhas, " + rolls + " vezes rolando e " + pinches + " beliscões em 45 s");
		check("e fica por perto", far < 20, "no máximo a " + far + " blocos");
	}
}
