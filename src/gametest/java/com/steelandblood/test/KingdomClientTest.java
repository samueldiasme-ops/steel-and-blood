package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.SpatialAttributeInterpolator;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.client.BossCutscene;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.world.PaintedKingdom;

/** Entra no Reino do Quadro, confere vila, chefe e volta, e fotografa as regiões. */
public class KingdomClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.renderDistance().set(16);
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(40);
			Vec3 before = server.computeOnServer(s -> player(s).position());
			long begun = System.currentTimeMillis();
			server.runCommand("execute as @p run sab quadro");
			context.waitTicks(60);
			server.runCommand("sab torre abrir");
			log("entrou em " + (System.currentTimeMillis() - begun) + " ms");
			check("está no reino", server.computeOnServer(s -> player(s).level().dimension() == PaintedKingdom.LEVEL), "dimensão");
			server.runCommand("time set noon");
			context.waitTicks(200);
			context.takeScreenshot("q01-chegada");
			int allies = server.computeOnServer(s -> {
				int n = 0;
				for (var e : player(s).level().getAllEntities()) {
					n += e instanceof Villager ? 1 : 0;
				}
				return n;
			});
			check("aliados na vila", allies == 3, "achados " + allies);
			String biome = server.computeOnServer(s -> player(s).level().getBiome(player(s).blockPosition()).getRegisteredName());
			check("bioma do reino", biome.equals("sab:reino"), biome);
			server.runCommand("gamemode spectator @p");
			photos();

			tp(580.5, 70, 530.5, 180, 0);
			context.waitTicks(80);
			server.runCommand("gamemode survival @p");
			context.waitTicks(60);
			check("Metre Mei fala na caverna do reino", context.computeOnClient(c -> com.steelandblood.client.MeiCall.active()), "chamada");
			context.takeScreenshot("q29-mei");
			server.runCommand("gamemode spectator @p");

			// o Ferreiro espera na arena
			tp(768, 30, 760, 0, 0);
			context.waitTicks(80);
			int bosses = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.FERREIRO, b -> true).size());
			check("Ferreiro na arena", bosses == 1, "achados " + bosses);
			tp(768.5, 27, 746.5, 0, 0);
			server.runCommand("gamemode survival @p");
			context.waitTicks(60);
			check("cena do chefe começa no reino", context.computeOnClient(c -> BossCutscene.active()), "câmera");
			context.takeScreenshot("q30-arena");
			boolean gate = server.computeOnServer(s -> player(s).level().getBlockState(new BlockPos(768, 28, 742)).is(Blocks.IRON_BARS));
			check("grade fecha", gate, "grade " + gate);
			server.runOnServer(s -> player(s).level().getEntities(ModEntities.FERREIRO, b -> true).get(0).discard());
			touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss.FERREIRO, 0, -2.6, 0, "z0-ferreiro");
			check("o Ferreiro está de volta", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.FERREIRO, b -> true).size()) == 1, "chefe");
			server.runCommand("gamemode creative @p");
			tp(390.5, 71, 696.5, 0, 0);
			context.waitTicks(40);
			Vec3 after = server.computeOnServer(s -> player(s).position());
			boolean home = server.computeOnServer(s -> player(s).level().dimension() != PaintedKingdom.LEVEL);
			check("a moldura leva de volta", home && after.distanceTo(before) < 3, "em " + after + " antes " + before);
		}

		log("FIM falhas=" + failures.size());

		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("; ", failures));
		}
	}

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

	private void tp(double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
	}

	/** Vai até o desenho, tira foto e toca nele de verdade, com o botão direito. */
	private void touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss boss, double dx, double dz, double yaw, String name) {
		BlockPos at = com.steelandblood.world.BossDrawings.place(boss);
		server.runCommand("gamemode survival @p");
		server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY));
		tp(at.getX() + 0.5 + dx, at.getY(), at.getZ() + 0.5 + dz, yaw, 14);
		context.waitTicks(60);
		var state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		boolean full = state.is(com.steelandblood.block.ModBlocks.BOSS_DRAWING)
				&& state.getValue(com.steelandblood.block.BossDrawingBlock.FULL);
		check("o desenho do chefe está na porta, cheio (" + name + ")", full, state.toString());
		context.takeScreenshot(name + "-1-cheio");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(12);
		state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		check("tocar no desenho solta o chefe (" + name + ")", state.is(com.steelandblood.block.ModBlocks.BOSS_DRAWING)
				&& !state.getValue(com.steelandblood.block.BossDrawingBlock.FULL), state.toString());
		context.takeScreenshot(name + "-2-vazio");
	}

	private void look(String name, double x, double y, double z, double tx, double ty, double tz) {
		double dx = tx - x;
		double dy = ty - y - 1.62;
		double dz = tz - z;
		tp(x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
		context.waitTicks(170);
		context.takeScreenshot(name);
		log("foto " + name);
	}

	/** Meio-dia no reino, e mesmo assim noite de lua cheia no bioma. */
	private void photos() {
		server.runCommand("time add 3d");
		server.runCommand("time set noon");
		look("n1-fora-de-dia", 300, 96, 300, 150, 90, 160);
		check("fora do bioma é dia", brightness() > 0.9F, "luz do céu " + brightness());
		look("n2-na-borda", 246, 96, 214, 130, 110, 140);
		look("n3-lua-cheia", 196, 104, 150, 100, 134, 138);
		check("no bioma é noite", brightness() < 0.4F, "luz do céu " + brightness());
		String moon = context.computeOnClient(c -> c.level.environmentAttributes()
				.getValue(EnvironmentAttributes.MOON_PHASE, c.player.position(), new SpatialAttributeInterpolator()).getSerializedName());
		check("lua cheia no bioma", moon.equals("full_moon"), moon);
		look("n4-quarto", 214, 98, 122, 112, 104, 116);
		check("esqueleto não queima ali", !server.computeOnServer(s -> ((ServerLevel) player(s).level()).environmentAttributes()
				.getValue(EnvironmentAttributes.MONSTERS_BURN, player(s).position(), new SpatialAttributeInterpolator())), "sol");
		look("n5-saiu-e-voltou-o-dia", 300, 96, 300, 400, 110, 380);
		check("ao sair volta o dia", brightness() > 0.9F, "luz do céu " + brightness());
	}

	private float brightness() {
		return context.computeOnClient(c -> c.level.environmentAttributes()
				.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, c.player.position(), new SpatialAttributeInterpolator()));
	}
}
