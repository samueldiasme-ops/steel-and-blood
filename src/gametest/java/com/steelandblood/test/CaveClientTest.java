package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.SkeletonGuardEntity;
import com.steelandblood.world.CaveMountain;

/** Gera a caverna com a montanha, confere guardas, garimpeiro e golpe, e tira fotos. */
public class CaveClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private Vec3 arrive;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		log("inicio");

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(40);
			long begun = System.currentTimeMillis();
			server.runCommand("execute as @p at @s run sab caverna");
			context.waitTicks(20);
			arrive = server.computeOnServer(s -> player(s).position());
			log("caverna colocada em " + (System.currentTimeMillis() - begun) / 1000 + "s, chegada " + arrive);
			int waited = 0;
			while (server.computeOnServer(s -> CaveMountain.busy()) && waited < 9000) {
				context.waitTicks(100);
				waited += 100;
			}
			log("montanha pronta em " + (System.currentTimeMillis() - begun) / 1000 + "s, ticks " + waited);
			check("montanha terminou", !server.computeOnServer(s -> CaveMountain.busy()), "ticks " + waited);
			server.runCommand("time set noon");
			server.runCommand("weather clear");
			checks();
			photos();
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

	/** Coordenada do desenho da caverna (gen.py) para o mundo. */
	private Vec3 at(double x, double y, double z) {
		return arrive.add(x + 188, y - 44, z + 239);
	}

	private List<SkeletonGuardEntity> guards() {
		return server.computeOnServer(this::guards);
	}

	private List<SkeletonGuardEntity> guards(MinecraftServer s) {
		return player(s).level().getEntitiesOfClass(SkeletonGuardEntity.class, new AABB(arrive, arrive).inflate(400));
	}

	private void checks() {
		// os guardas só carregam perto do jogador
		server.runCommand("gamemode spectator @p");
		tp(at(-2, 17, -84), 0, 0);
		context.waitTicks(60);
		List<SkeletonGuardEntity> gate = guards();
		check("guardas no portão", gate.size() >= 2, "achados " + gate.size());

		if (!gate.isEmpty()) {
			Vec3 spot = gate.get(0).position();
			server.runCommand("gamemode survival @p");
			tp(spot.add(0, 0, 3), 180, 0);
			// mede a primeira pancada tick a tick, antes de a vida se regenerar
			float before = server.computeOnServer(s -> player(s).getHealth());
			float taken = 0;
			for (int i = 0; i < 200 && taken < 1; i++) {
				context.waitTicks(1);
				float now = server.computeOnServer(s -> player(s).getHealth());
				if (now < before) {
					taken = before - now;
				}
				before = now;
			}
			check("golpe do esqueleto tira 5 corações", Math.abs(taken - 10) < 0.5F, "dano " + taken);
			boolean blocked = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				SkeletonGuardEntity g = gate.get(0);
				return g.isGuarding() && !g.hurtServer(p.level(), p.level().damageSources().playerAttack(p), 4);
			});
			log("escudo defendeu de frente: " + blocked);
			server.runCommand("gamemode spectator @p");
			server.runCommand("effect give @p minecraft:instant_health 1 5");
		}

		int traders = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			int n = 0;
			for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
				if (e instanceof Villager v && v.getCustomName() != null) {
					n++;
					log("garimpeiro em " + v.position() + " trocas " + v.getOffers().size());
				}
			}
			return n;
		});
		log("garimpeiros carregados " + traders);
	}

	private void tp(Vec3 p, float yaw, float pitch) {
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", p.x, p.y, p.z, yaw, pitch));
	}

	private void look(Vec3 eye, Vec3 target, String name, int wait) {
		Vec3 d = target.subtract(eye);
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)));
		tp(eye.add(0, -1.62, 0), yaw, pitch);
		context.waitTicks(wait);
		context.takeScreenshot(name);
		log("foto " + name);
	}

	private void photos() {
		server.runCommand("gamemode spectator @p");
		context.runOnClient(client -> {
			client.options.renderDistance().set(20);
		});
		look(at(-120, 330, -149), at(-120, 40, -150), "de_cima", 500);
		look(at(-196, 62, -318), at(-188, 50, -250), "entrada_fora", 200);
		look(at(-150, 190, -215), at(-118, 100, -150), "vulcao", 150);
		server.runCommand("effect give @p minecraft:night_vision infinite 0 true");
		look(at(-188, 48, -240), at(-186, 45, -222), "entrada_dentro", 120);
		look(at(-146, 37, -196), at(-116, 31, -184), "tres_bocas", 120);
		look(at(-99, 38, -161), at(-80, 23, -176), "ponte", 120);
		look(at(-86, 37, -133), at(-66, 17, -110), "catedral", 120);
		look(at(-150, 24, -99), at(-162, 16, -96), "lago", 120);
		look(at(8, 24, -153), at(15, 17, -161), "brasas", 120);
		look(at(-1, 19, -96), at(0, 15, -70), "portao", 120);
		Vec3 guard = guards().stream().findFirst().map(g -> g.position()).orElse(null);
		if (guard != null) {
			float yaw = server.computeOnServer(s -> {
				SkeletonGuardEntity g = guards(s).get(0);
				return g.getYRot();
			});
			Vec3 front = Vec3.directionFromRotation(0, yaw - 25);
			look(guard.add(front.x * 6, 3.4, front.z * 6), guard.add(0, 2.8, 0), "esqueleto", 60);
		}
		Vec3 trader = server.computeOnServer(s -> {
			for (net.minecraft.world.entity.Entity e : player(s).level().getAllEntities()) {
				if (e instanceof Villager v && v.getCustomName() != null) {
					return v.position();
				}
			}
			return null;
		});
		if (trader != null) {
			look(trader.add(3, 2.6, 3), trader.add(0, 1.2, 0), "garimpeiro", 60);
		}
	}
}
