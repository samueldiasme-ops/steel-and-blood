package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.client.MeiCall;
import com.steelandblood.entity.BigorninhaEntity;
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
			context.waitTicks(60);
			check("Metre Mei fala ao entrar na caverna", context.computeOnClient(c -> MeiCall.active()), "chamada");
			context.takeScreenshot("mei_entrada");
			context.waitTicks(100);
			context.takeScreenshot("mei_entrada_2");
			int line = context.computeOnClient(c -> MeiCall.line());
			check("a legenda acompanha a voz", line == 1, "fala " + line);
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
		treasures();
		anvil();
	}

	/** Baús com mantimentos, placas escritas e Bigorninhas soltas na caverna. */
	private void treasures() {
		tp(at(-176, 46, -228), 0, 0);
		context.waitTicks(60);
		String found = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			int chests = 0;
			int signs = 0;
			net.minecraft.core.BlockPos middle = net.minecraft.core.BlockPos.containing(at(-176, 40, -228));
			for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(middle.offset(-30, -12, -30), middle.offset(30, 14, 30))) {
				if (level.getBlockEntity(p) instanceof net.minecraft.world.Container c && !c.isEmpty()) {
					chests++;
				}
				if (level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
					String text = sign.saveWithoutMetadata(level.registryAccess()).toString();
					log("placa: " + text);
					signs += text.contains("Ferreiro") || text.contains("martelo") ? 1 : 0;
				}
			}
			int golems = level.getEntitiesOfClass(BigorninhaEntity.class, new AABB(arrive, arrive).inflate(400)).size();
			return chests + " " + signs + " " + golems;
		});
		String[] n = found.split(" ");
		check("baús com itens na entrada", Integer.parseInt(n[0]) > 0, "baús " + n[0]);
		check("placas com texto", Integer.parseInt(n[1]) > 0, "placas " + n[1]);
		check("bigorninhas na caverna", Integer.parseInt(n[2]) > 0, "achadas " + n[2]);
	}

	private BigorninhaEntity nearest(MinecraftServer s, Vec3 where) {
		return player(s).level().getEntitiesOfClass(BigorninhaEntity.class, new AABB(where, where).inflate(12)).get(0);
	}

	private void iron(MinecraftServer s, Vec3 where, int count) {
		ServerPlayer p = player(s);
		BigorninhaEntity golem = nearest(s, where);
		ItemEntity item = new ItemEntity(p.level(), golem.getX() + 1.2, golem.getY() + 0.3, golem.getZ(),
				new ItemStack(Items.IRON_INGOT, count), 0, 0, 0);
		item.setThrower(p);
		item.setPickUpDelay(200);
		p.level().addFreshEntity(item);
	}

	private void anvil() {
		Vec3 field = new Vec3(700.5, -60, 700.5);
		server.runCommand("time set noon");
		server.runCommand("gamerule spawn_mobs false");
		tp(field, 0, 10);
		context.waitTicks(80);
		server.runCommand("kill @e[type=!minecraft:player,distance=..60]");
		server.runCommand("execute as @p at @s run sab bigorninha");
		context.waitTicks(10);
		server.runCommand("gamemode survival @p");
		float before = server.computeOnServer(s -> player(s).getHealth());
		float taken = 0;
		for (int i = 0; i < 260 && taken < 1; i++) {
			context.waitTicks(1);
			float now = server.computeOnServer(s -> player(s).getHealth());
			if (now < before) {
				taken = before - now;
			}
			before = now;
		}
		check("bigorninha selvagem tira 2 corações e meio", Math.abs(taken - 5) < 0.5F, "dano " + taken);
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");

		server.runOnServer(s -> iron(s, field, 10));
		context.waitTicks(40);
		int partial = server.computeOnServer(s -> nearest(s, field).fed());
		check("conta o ferro parcial", partial == 10 && !server.computeOnServer(s -> nearest(s, field).isTame()), "ferro " + partial);
		context.takeScreenshot("bigorninha_selvagem");
		server.runOnServer(s -> iron(s, field, 8));
		context.waitTicks(50);
		boolean tamed = server.computeOnServer(s -> nearest(s, field).isOwnedBy(player(s)));
		check("15 barras domesticam", tamed, "dona " + tamed);
		float life = server.computeOnServer(s -> nearest(s, field).getHealth());
		check("aliada com 8 corações", life == 16, "vida " + life);
		int left = server.computeOnServer(s -> player(s).level()
				.getEntitiesOfClass(ItemEntity.class, new AABB(field, field).inflate(16)).stream()
				.mapToInt(e -> e.getItem().is(Items.IRON_INGOT) ? e.getItem().getCount() : 0).sum()
				+ player(s).getInventory().countItem(Items.IRON_INGOT));
		check("sobram as barras a mais", left == 3, "sobraram " + left);

		// luta junto: um porco de 10 de vida perde 5 na primeira pancada
		server.runCommand("summon minecraft:pig 703.5 -60 704.5 {NoAI:1b,Tags:[\"alvo\"]}");
		context.waitTicks(10);
		server.runOnServer(s -> player(s).setLastHurtMob(pig(s, field)));
		float hit = 0;
		for (int i = 0; i < 200 && hit < 1; i++) {
			context.waitTicks(1);
			hit = 10 - server.computeOnServer(s -> pig(s, field).getHealth());
			if (i == 1 || i == 30) {
				context.takeScreenshot("bigorninha_ataque_" + i);
			}
		}
		check("aliada ataca o alvo do dono", Math.abs(hit - 5) < 0.5F, "dano " + hit);
		server.runCommand("kill @e[tag=alvo]");
		context.waitTicks(60);
		server.runOnServer(s -> {
			BigorninhaEntity g = nearest(s, field);
			ServerPlayer p = player(s);
			g.snapTo(p.getX() + 0.8, p.getY(), p.getZ() + 3, 180, 0);
			g.setHealth(11);
		});
		tp(field, -12, 22);
		context.waitTicks(30);
		context.takeScreenshot("bigorninha_aliada_hud");
		server.runOnServer(s -> nearest(s, field).mobInteract(player(s), net.minecraft.world.InteractionHand.MAIN_HAND));
		context.waitTicks(20);
		boolean sitting = server.computeOnServer(s -> nearest(s, field).anim() == BigorninhaEntity.SIT);
		check("senta com o botão direito", sitting, "sentada " + sitting);
		context.takeScreenshot("bigorninha_sentada");
		server.runCommand("effect clear @p");
		server.runCommand("gamemode spectator @p");
	}

	private net.minecraft.world.entity.animal.pig.Pig pig(MinecraftServer s, Vec3 where) {
		return player(s).level().getEntitiesOfClass(net.minecraft.world.entity.animal.pig.Pig.class,
				new AABB(where, where).inflate(16)).get(0);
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

	/** Foto ao ar livre, em coordenadas da montanha (relativas à chegada). */
	private void outside(String name, int ex, int ez, int tx, int tz, int above, int up) {
		int eh = Math.max(CaveMountain.height(ex, ez), CaveMountain.height(tx, tz));
		int th = CaveMountain.height(tx, tz);
		look(arrive.add(ex, eh + above, ez), arrive.add(tx, th + up, tz), name, 150);
	}

	private void photos() {
		server.runCommand("gamemode spectator @p");
		context.runOnClient(client -> {
			client.options.renderDistance().set(20);
		});
		look(at(-120, 330, -149), at(-120, 40, -150), "de_cima", 500);
		look(at(-196, 62, -318), at(-188, 50, -250), "entrada_fora", 200);
		look(at(-150, 190, -215), at(-118, 100, -150), "vulcao", 150);
		int face = CaveMountain.face();
		outside("cabana", -4, -face - 24, 15, -face - 9, 9, 3);
		outside("trilha", -34, -face - 30, 5, -face, 30, 6);
		outside("lagoa", -40, 66, -54, 99, 18, 0);
		look(arrive.add(-3, 8, -face - 20), arrive.add(0, 4, -face), "boca_verde", 150);
		look(arrive.add(1, 4, -face - 11), arrive.add(0, 4, -face), "boca_perto", 80);
		outside("torre", -24, 14, -2, 33, 16, 6);
		server.runCommand("effect give @p minecraft:night_vision infinite 0 true");
		look(at(-188, 48, -240), at(-186, 45, -222), "entrada_dentro", 120);
		look(at(-146, 37, -196), at(-116, 31, -184), "tres_bocas", 120);
		look(at(-99, 38, -161), at(-80, 23, -176), "ponte", 120);
		look(at(-86, 37, -133), at(-66, 17, -110), "catedral", 120);
		look(at(-150, 24, -99), at(-162, 16, -96), "lago", 120);
		look(at(8, 24, -153), at(15, 17, -161), "brasas", 120);
		look(at(-1, 19, -96), at(0, 15, -70), "portao", 120);
		look(at(-32, 36, -231), at(-32, 27, -210), "ninho", 120);
		look(at(-84, 39, -218), at(-72, 32, -200), "mina", 120);
		look(at(-62, 27, -72), at(-62, 18, -54), "forja_esquecida", 120);
		look(at(-44, 27, -126), at(-30, 20, -110), "gaiolas", 120);
		look(at(-75, 32, -107), at(-81, 26, -120), "mao", 160);
		look(at(-81, 33, -106), at(-81, 27, -120), "mao_frente", 120);
		look(at(-94, 33, -116), at(-81, 27, -121), "mao_lado", 120);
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
