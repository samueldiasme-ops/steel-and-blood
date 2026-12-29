package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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

	private void look(String name, double x, double y, double z, double tx, double ty, double tz) {
		double dx = tx - x;
		double dy = ty - y - 1.62;
		double dz = tz - z;
		tp(x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
		context.waitTicks(170);
		context.takeScreenshot(name);
		log("foto " + name);
	}

	private void photos() {
		look("q02-vila", 340, 96, 700, 395, 72, 645);
		look("q03-caminho", 432, 74, 640, 400, 71, 640);
		look("q04-montanha", 400, 100, 540, 400, 130, 392);
		look("q05-casa-dourada", 418, 180, 424, 400, 172, 392);
		look("q06-moedas", 400, 169.4, 396, 398, 169, 388);
		look("q07-arcoiris", 610, 96, 480, 545, 120, 396);
		look("q08-noite-cama", 160, 102, 172, 112, 82, 116);
		look("q09-noite-monstro", 112, 70, 139, 112, 73, 100);
		look("q10-ursinho", 92, 76, 206, 74, 78, 172);
		look("q11-ampulheta", 160, 92, 690, 112, 92, 664);
		look("q12-estatua", 186, 84, 744, 172, 80, 712);
		look("q13-lago", 716, 92, 190, 668, 84, 132);
		look("q14-fundo-do-lago", 646, 42, 122, 626, 34, 104);
		look("q15-gigante", 400, 122, 146, 400, 134, 100);
		look("q16-outono", 236, 92, 470, 196, 96, 432);
		look("q17-tintas", 742, 88, 392, 706, 84, 360);
		look("q18-moldura", 60, 92, 420, 0, 90, 380);
		look("q19-tela", 30, 82, 470, 8, 70, 440);
		look("q20-caverna", 584, 78, 474, 580, 73, 500);
		look("q21-de-cima", 400, 250, 720, 400, 90, 400);
		look("q22-ponte", 470, 72, 628, 452, 65, 612);
	}
}
