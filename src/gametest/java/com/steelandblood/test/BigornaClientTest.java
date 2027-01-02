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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.BigorninhaEntity;

/** Bigorninha: aviso, pancada, baforada, engasgo, ferro, festa, soneca e morte. */
public class BigornaClientTest implements FabricClientGameTest {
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
			slam();
			breath();
			ally();
			death(false);
			death(true);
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

	private static BigorninhaEntity anvil(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.BIGORNINHA, g -> true).stream()
				.min(java.util.Comparator.comparingDouble(g -> g.distanceTo(player(s)))).orElse(null);
	}

	private void tp(double x, double z, float yaw, float pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in " + world + " run tp @p %.2f %d %.2f %.1f %.1f", base.getX() + x, base.getY(),
				base.getZ() + z, yaw, pitch));
	}

	private void spawn(double z) {
		server.runCommand("kill @e[type=sab:bigorninha]");
		context.waitTicks(105);
		server.runCommand("kill @e[type=item]");
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			BigorninhaEntity mob = ModEntities.BIGORNINHA.create(level, EntitySpawnReason.COMMAND);
			mob.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + z, 0, 0);
			level.addFreshEntity(mob);
		});
	}

	private int anim() {
		return server.computeOnServer(s -> anvil(s) == null ? -1 : anvil(s).anim());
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
			Vec3 to = anvil(s).position().subtract(player.position());
			float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90 + (toward ? 0 : 180);
			player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), yaw, toward ? -6 : 0, true);
		});
	}

	private double distance() {
		return server.computeOnServer(s -> anvil(s) == null ? -1.0 : (double) anvil(s).distanceTo(player(s)));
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
		tp(0.5, 3.6, 180, 10);
		spawn(0);
		context.waitTicks(20);
		context.takeScreenshot("a01-parada");
		tp(0.5, 6, 180, 6);
		server.runCommand("gamemode survival @p");
		check("bate os martelos quando vê alguém", waitFor(BigorninhaEntity.NOTICE, 80), "gesto " + anim());
		context.waitTicks(7);
		context.takeScreenshot("a02-aviso");
		check("depois vem andando", waitFor(BigorninhaEntity.WALK, 60), "gesto " + anim());
		context.waitTicks(4);
		context.takeScreenshot("a03-anda");
	}

	private void act(int move) {
		heal();
		server.runOnServer(s -> {
			anvil(s).setTarget(player(s));
			anvil(s).act(move);
		});
	}

	private void slam() {
		tp(0.5, 2.6, 180, 10);
		spawn(0);
		act(BigorninhaEntity.SLAM);
		context.waitTicks(10);
		context.takeScreenshot("a04-pulo");
		context.waitTicks(4);
		context.takeScreenshot("a05-pancada");
		context.waitTicks(4);
		check("pancada tira 2 corações e meio", health() == 15, "vida " + health());
	}

	private void breath() {
		tp(0.5, 3.6, 180, 10);
		spawn(0);
		act(BigorninhaEntity.BREATH);
		context.waitTicks(9);
		context.takeScreenshot("a06-puxa-o-ar");
		context.waitTicks(6);
		context.takeScreenshot("a07-baforada");
		context.waitTicks(6);
		context.takeScreenshot("a08-baforada");
		check("baforada tira 2 corações, uma vez só", health() == 16, "vida " + health());
		check("e ela engasga", waitFor(BigorninhaEntity.COUGH, 20), "gesto " + anim());
		context.waitTicks(4);
		context.takeScreenshot("a09-tosse");
		Vec3 at = server.computeOnServer(s -> anvil(s).position());
		context.waitTicks(16);
		check("parada enquanto tosse", server.computeOnServer(s -> anvil(s).position().distanceTo(at)) < 0.1, "");
		// de lado, o fogo não pega
		tp(0.5, 3.6, 180, 10);
		spawn(0);
		act(BigorninhaEntity.BREATH);
		context.waitTicks(11);
		tp(4, 1.5, 100, 10);
		check("quem sai do leque escapa", waitFor(BigorninhaEntity.COUGH, 40) && health() == 20, "vida " + health());
	}

	private void iron(int count) {
		server.runOnServer(s -> {
			ItemEntity item = new ItemEntity(player(s).level(), anvil(s).getX(), anvil(s).getY() + 0.3, anvil(s).getZ() + 1.2,
					new ItemStack(Items.IRON_INGOT, count), 0, 0, 0);
			item.setThrower(player(s));
			item.setPickUpDelay(200);
			player(s).level().addFreshEntity(item);
		});
	}

	private void ally() {
		tp(0.5, 3.4, 180, 12);
		spawn(0);
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		iron(5);
		check("come o ferro", waitFor(BigorninhaEntity.EAT, 60), "gesto " + anim());
		context.waitTicks(4);
		turn(true);
		context.waitTicks(1);
		context.takeScreenshot("b01-come");
		iron(10);
		check("com 15 barras, faz festa", waitFor(BigorninhaEntity.JOY, 80), "gesto " + anim());
		turn(true);
		context.waitTicks(7);
		context.takeScreenshot("b02-festa");
		context.waitTicks(18);
		context.takeScreenshot("b03-festa");
		check("e é aliada", server.computeOnServer(s -> anvil(s).isOwnedBy(player(s))), "");
		context.waitTicks(20);
		server.runCommand("effect clear @p");
		// o fogo da aliada não pega no dono
		heal();
		server.runOnServer(s -> {
			Vec3 to = player(s).position().subtract(anvil(s).position()).normalize();
			anvil(s).snapTo(player(s).position().subtract(to.scale(2)));
			float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90;
			anvil(s).setYRot(yaw);
			anvil(s).setYBodyRot(yaw);
			anvil(s).setYHeadRot(yaw);
			anvil(s).act(BigorninhaEntity.BREATH);
		});
		context.waitTicks(30);
		check("fogo da aliada não machuca o dono", health() == 20, "vida " + health());
		context.waitTicks(40);
		server.runOnServer(s -> anvil(s).mobInteract(player(s), net.minecraft.world.InteractionHand.MAIN_HAND));
		check("senta", waitFor(BigorninhaEntity.SIT, 40), "gesto " + anim());
		turn(true);
		context.waitTicks(40);
		context.takeScreenshot("b04-cochila");
		// luta junto: usa pancada e fogo no zumbi
		server.runOnServer(s -> anvil(s).mobInteract(player(s), net.minecraft.world.InteractionHand.MAIN_HAND));
		server.runCommand("time set 14500");
		server.runCommand(String.format(Locale.ROOT, "summon minecraft:zombie %d %d %d {NoAI:1b,Health:100f,Tags:[\"alvo\"],attributes:[{id:\"minecraft:max_health\",base:100}]}",
				base.getX() + 3, base.getY(), base.getZ() - 3));
		context.waitTicks(5);
		server.runOnServer(s -> player(s).setLastHurtMob(player(s).level().getEntities(net.minecraft.world.entity.EntityTypes.ZOMBIE, z -> true).get(0)));
		int slams = 0;
		int fires = 0;
		int last = -1;

		for (int i = 0; i < 400; i++) {
			context.waitTick();
			int now = anim();

			if (now != last) {
				slams += now == BigorninhaEntity.SLAM ? 1 : 0;
				fires += now == BigorninhaEntity.BREATH ? 1 : 0;
			}

			last = now;
		}

		float left = server.computeOnServer(s -> {
			var zombies = player(s).level().getEntities(net.minecraft.world.entity.EntityTypes.ZOMBIE, z -> true);
			return zombies.isEmpty() ? 0 : ((net.minecraft.world.entity.LivingEntity) zombies.get(0)).getHealth();
		});
		check("a aliada usa os dois golpes", slams >= 2 && fires >= 1 && left < 85, slams + " pancadas, " + fires + " baforadas, alvo com " + left);
		server.runCommand("kill @e[tag=alvo]");
		server.runCommand("time set 6000");
	}

	private void death(boolean ally) {
		server.runCommand("gamemode creative @p");
		tp(0.5, 4, 180, 14);
		spawn(0);

		if (ally) {
			server.runOnServer(s -> anvil(s).tame(player(s)));
		}

		context.waitTicks(20);
		server.runOnServer(s -> {
			anvil(s).snapTo(base.getX() + 0.5, base.getY(), base.getZ(), 0, 0);
			anvil(s).setYBodyRot(0);
			anvil(s).setYHeadRot(0);
			anvil(s).hurtServer(player(s).level(), player(s).damageSources().genericKill(), 1000);
		});
		int[] marks = ally ? new int[] { 30, 36, 40, 44, 50, 58 } : new int[] { 4, 9, 13, 17, 21, 26, 31, 34, 37, 41, 48, 58, 68, 74 };
		int now = 0;

		for (int mark : marks) {
			context.waitTicks(mark - now);
			now = mark;
			context.takeScreenshot((ally ? "n" : "m") + (mark < 10 ? "0" : "") + mark);
		}

		context.waitTicks(30);
		check(ally ? "aliada some no fim" : "no fim ela some", server.computeOnServer(s -> anvil(s) == null), "");
	}
}
