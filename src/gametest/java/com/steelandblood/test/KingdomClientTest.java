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
		look("q05-casa-dourada", 428, 176, 432, 400, 170, 392);
		look("q06-porta-da-casa", 400, 169, 404, 400, 171, 392);
		look("q08-noite-cama", 122, 84, 176, 112, 80, 118);
		look("q10-ursinho", 78, 74, 198, 74, 80, 172);
		look("q13-lago", 700, 84, 186, 668, 84, 132);
		look("q15-gigante", 408, 126, 134, 400, 140, 100);
		look("q17-tulipas", 694, 84, 384, 694, 68, 340);
		look("q23-labirinto", 300, 92, 742, 300, 70, 716);
		look("q24-moinho", 356, 84, 726, 332, 86, 700);
		look("q25-boneco", 40, 78, 400, 12, 74, 410);
	}
}
