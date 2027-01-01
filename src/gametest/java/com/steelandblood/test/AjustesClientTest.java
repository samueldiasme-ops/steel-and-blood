package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.world.MapPatch;

/** Ajustes pedidos depois de jogar: queda dos mobs e atualização dos mundos antigos. */
public class AjustesClientTest implements FabricClientGameTest {
	private static final List<EntityType<? extends Mob>> TYPES = List.of(ModEntities.SKELETON_GUARD, ModEntities.PAPA_SONHOS,
			ModEntities.UMBRELLA, ModEntities.SAILOR, ModEntities.BIGORNINHA, ModEntities.LENS_LIZARD,
			ModEntities.BURIED_BEAR);
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> client.options.renderDistance().set(10));
		context.waitTicks(40);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(60);
			server.runCommand("gamemode creative @p");
			server.runCommand("time set 6000");
			falls();
			oldWorld();
			cave();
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

	private int alive() {
		return server.computeOnServer(s -> {
			int n = 0;

			// corpos no chão também contam
			for (var entity : player(s).level().getAllEntities()) {
				n += TYPES.contains(entity.getType()) ? 1 : 0;
			}

			return n;
		});
	}

	private void falls() {
		BlockPos at = server.computeOnServer(s -> player(s).blockPosition());
		server.runCommand("fill ~-14 ~ ~-14 ~14 ~8 ~14 minecraft:air");
		server.runCommand(String.format(Locale.ROOT, "tp @p %d.5 %d %d.5 180 4", at.getX(), at.getY(), at.getZ() + 6));
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();

			for (int i = 0; i < TYPES.size(); i++) {
				Mob mob = TYPES.get(i).create(level, EntitySpawnReason.COMMAND);
				double x = at.getX() - 11 + i * 3.7;
				// de lado para a câmera: a queda aparece inteira
				mob.snapTo(x, at.getY() + (mob.getType() == ModEntities.UMBRELLA ? 1.6 : 0), at.getZ() - 3, 90, 0);
				mob.setYBodyRot(90);
				mob.setYHeadRot(90);
				mob.setPersistenceRequired();
				mob.setNoAi(true);
				level.addFreshEntity(mob);
			}
		});
		context.waitTicks(30);
		check("sete mobs de pé", alive() == 7, alive() + " mobs");
		context.takeScreenshot("q0-de-pe");
		server.runOnServer(s -> {
			for (EntityType<? extends Mob> type : TYPES) {
				for (LivingEntity mob : player(s).level().getEntities(type, m -> true)) {
					((Mob) mob).setNoAi(false);
					mob.hurtServer(player(s).level(), mob.damageSources().genericKill(), 1000);
				}
			}
		});
		int[] marks = { 4, 9, 12, 16, 24 };
		int now = 0;

		for (int mark : marks) {
			context.waitTicks(mark - now);
			now = mark;

			if (mark == 12) {
				check("eles tombam em vez de sumir", alive() == 7, alive() + " corpos no chão");
			}

			context.takeScreenshot("q" + mark + "-queda");
		}

		// o Esqueleto Guarda e o Papa-Sonhos têm mortes próprias, mais longas
		context.waitTicks(82);
		check("e somem depois da queda", alive() == 0, alive() + " corpos");
	}

	/** Fotos por dentro da caverna do Ferreiro, na luz do jogo e com visão noturna. */
	private void cave() {
		server.runCommand("effect give @p minecraft:night_vision infinite 0 true");
		context.runOnClient(client -> client.options.fov().set(90));
		double[][] spots = { { 580, 73, 531, 0, 5 }, { 608, 67, 560, -60, 0 }, { 640, 62, 580, -70, 5 }, { 684, 58, 590, 150, 10 },
				{ 694, 54, 628, 40, 0 }, { 694, 55, 668, 160, 5 }, { 676, 56, 640, -40, 10 }, { 712, 54, 668, 130, 0 },
				{ 736, 50, 664, 180, -10 }, { 728, 51, 650, -110, 0 }, { 736, 62, 568, 180, 25 }, { 594, 60, 616, 180, 20 },
				{ 700, 64, 556, 120, 15 }, { 706, 50, 700, 170, 0 }, { 768, 46, 694, 170, 0 }, { 752, 47, 680, -40, 0 } };

		for (int i = 0; i < spots.length; i++) {
			double[] p = spots[i];
			server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.1f %.1f %.1f %.1f %.1f", p[0], p[1], p[2], p[3], p[4]));
			context.waitTicks(i == 0 ? 200 : 70);
			context.takeScreenshot(String.format(Locale.ROOT, "v%02d-caverna", i));
		}
	}

	/** Finge um mundo antigo: ralo pequeno, James na praia. Chegar perto tem que arrumar tudo. */
	private void oldWorld() {
		server.runCommand("execute as @p run sab quadro");
		context.waitTicks(40);
		server.runCommand("sab torre abrir");
		server.runCommand("gamemode spectator @p");
		server.runCommand("execute in sab:quadro run tp @p 695 90 235 180 40");
		context.waitTicks(260);
		int fresh = server.computeOnServer(s -> MapPatch.pending(player(s).level()));
		check("chunk novo já nasce certo", fresh == 0, fresh + " pendentes");
		server.runOnServer(s -> {
			ServerLevel level = player(s).level();
			level.getEntities(ModEntities.OCTOPUS, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
			level.getEntities(ModEntities.KEEPER, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
			var old = ModEntities.KEEPER.create(level, EntitySpawnReason.COMMAND);
			old.setAnchor(new BlockPos(684, 65, 231));
			old.snapTo(684.5, 65, 231.5, 0, 0);
			level.addFreshEntity(old);

			// o ralo antigo, com pedra onde hoje é buraco
			for (BlockPos pos : BlockPos.betweenClosed(702, 52, 180, 710, 62, 188)) {
				level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
			}

			// uma pedra e o desenho da praia onde o James ficava na 0.11.0
			for (BlockPos pos : BlockPos.betweenClosed(697, 65, 262, 698, 68, 263)) {
				level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
			}

			level.setBlock(new BlockPos(694, 66, 281), com.steelandblood.block.ModBlocks.BOSS_DRAWING.defaultBlockState(), 2);
			MapPatch.forget(level);
		});
		context.waitTicks(500);
		int left = server.computeOnServer(s -> MapPatch.pending(player(s).level()));
		check("mundo antigo se atualiza", left == 0, left + " pendentes");
		check("o ralo abre", server.computeOnServer(s -> player(s).level().getBlockState(new BlockPos(710, 62, 184)).isAir()
), "blocos");
		String keepers = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.KEEPER, m -> true).stream()
				.map(k -> k.anchor().toShortString()).toList().toString());
		check("um James só, no lugar novo", keepers.equals("[666, 65, 106]"), keepers);
		int octos = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.OCTOPUS, m -> true).size());
		check("um Polvo só", octos == 1, octos + " polvos");
		check("a praia antiga do James fica livre", server.computeOnServer(s -> player(s).level().getBlockState(new BlockPos(697, 66, 262)).isAir()
				&& player(s).level().getBlockState(new BlockPos(694, 66, 281)).isAir()), "pedras");
		server.runCommand("execute in sab:quadro run tp @p 655 90 205 180 40");
		context.waitTicks(160);
		check("a banheira do patinho aparece no mundo antigo", server.computeOnServer(s -> com.steelandblood.world.DuckBath.isReady(player(s).level())
				&& player(s).level().getEntities(ModEntities.GIANT_DUCK, d -> true).size() == 1), "sem pato");
		context.takeScreenshot("q9-mundo-atualizado");
	}
}
