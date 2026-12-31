package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

import net.minecraft.client.CameraType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.ToyEntity;
import com.steelandblood.world.BedArena;
import com.steelandblood.world.MapPatch;
import com.steelandblood.world.ToyTower;

/** O Móbile do Berço: um jogador de mentira sobe a torre inteira só com o teclado, cai, volta, toca a canção e desce. */
public class TorreClientTest implements FabricClientGameTest {
	private static final BlockPos RUG = new BlockPos(112, 69, 174);
	private static final Vec3 O = new Vec3(176, 69, 178);

	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	/** Vídeo sendo gravado: um quadro por tick. */
	private String film;
	private int frame;
	private boolean up;
	private boolean run;
	private boolean jump;
	private boolean back;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.renderDistance().set(6);
			client.options.fov().set(70);
			client.options.gamma().set(1.0);
			client.getSoundManager().addListener((sound, events, range, silent) -> {
				if (film != null) {
					double far = sound.isRelative() || client.player == null ? 0 : client.gameRenderer.mainCamera().position().distanceTo(new Vec3(sound.getX(), sound.getY(), sound.getZ()));
					log(String.format(Locale.ROOT, "SOM %s %d %s %.3f %.2f %.1f %.1f", film, frame, sound.getIdentifier(), sound.getPitch(), sound.getVolume(), far, range));
				}
			});
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(40);
			server.runCommand("gamemode creative @p");
			server.runCommand("execute as @p run sab quadro");
			context.waitTicks(60);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:natural_health_regeneration false");
			server.runCommand("gamerule minecraft:spawn_mobs false");
			calls();
			practice();
			intro();
			toppling();
			views();
			fence();
			climb();
			falling();
			song();
			after();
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

	private static ServerLevel level(MinecraftServer s) {
		return player(s).level();
	}

	private void tp(Vec3 at, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %.2f %.2f %.1f %.1f", at.x, at.y, at.z, yaw, pitch));
	}

	private void look(Vec3 feet, Vec3 target) {
		Vec3 way = target.subtract(feet.add(0, 1.62, 0));
		tp(feet, Math.toDegrees(Math.atan2(-way.x, way.z)), -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
	}

	private void photo(String name) {
		context.takeScreenshot(name);
		log("foto " + name);
	}

	/** Um tick, com um quadro do vídeo se estiver gravando. */
	private void tick() {
		context.waitTicks(1);

		// a foto do sistema de testes gasta dois ticks: aqui vai o próprio quadro que o jogo acabou de desenhar
		if (film != null) {
			String name = String.format("%05d_%s-%04d.png", 10000 + frame, film, frame++);
			context.runOnClient(client -> net.minecraft.client.Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
				try (image) {
					image.writeToFile(client.gameDirectory.toPath().resolve("screenshots").resolve(name));
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			}));
		}
	}

	private void ticks(int n) {
		for (int i = 0; i < n; i++) {
			tick();
		}
	}

	private void film(String name) {
		context.runOnClient(client -> new java.io.File(client.gameDirectory, "screenshots").mkdirs());
		film = name;
		frame = 0;
	}

	private void camera(CameraType type) {
		context.runOnClient(client -> client.options.setCameraType(type));
	}

	private Vec3 where() {
		return context.computeOnClient(client -> client.player.position()).subtract(O);
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private int lamp() {
		return server.computeOnServer(s -> ToyTower.lamp(player(s)));
	}

	// ---------- jogador de mentira

	private void keys(boolean forward, boolean sprint, boolean leap) {
		var input = context.getInput();

		if (forward != up) {
			up = forward;
			if (up) input.holdKey(options -> options.keyUp); else input.releaseKey(options -> options.keyUp);
		}

		if (sprint != run) {
			run = sprint;
			if (run) input.holdKey(options -> options.keySprint); else input.releaseKey(options -> options.keySprint);
		}

		if (leap != jump) {
			jump = leap;
			if (jump) input.holdKey(options -> options.keyJump); else input.releaseKey(options -> options.keyJump);
		}
	}

	private void brake(boolean on) {
		if (on != back) {
			back = on;
			if (back) context.getInput().holdKey(options -> options.keyDown); else context.getInput().releaseKey(options -> options.keyDown);
		}
	}

	/** Vira para o alvo e diz quanto falta de distância e de ângulo. */
	private double[] aim(Vec3 target) {
		return context.computeOnClient(client -> {
			LocalPlayer player = client.player;
			Vec3 way = target.add(O).subtract(player.position());
			float want = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
			float turn = net.minecraft.util.Mth.wrapDegrees(want - player.getYRot());
			float step = Math.clamp(turn, -34F, 34F);
			player.setYRot(player.getYRot() + step);
			player.setXRot(player.getXRot() + (14 - player.getXRot()) * 0.2F);
			double yaw = Math.toRadians(player.getYRot());
			Vec3 front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
			Vec3 motion = player.getDeltaMovement();
			double speed = motion.horizontalDistance();
			// pula no último instante: quando o próximo passo já não teria chão
			Vec3 ahead = front.scale(Math.max(0.12, speed));
			boolean edge = client.level.noCollision(player, player.getBoundingBox().move(ahead.x, -0.7, ahead.z));
			int fall = 0;
			double y = player.getY();
			double vy = motion.y;

			while (fall < 60 && (vy > 0 || y > target.y + O.y)) {
				y += vy;
				vy = (vy - 0.08) * 0.98;
				fall++;
			}

			return new double[] { way.horizontalDistance(), Math.abs(turn - step), player.onGround() ? 1 : 0, edge || player.horizontalCollision ? 1 : 0,
					speed, way.y, fall, motion.dot(front) * (1 - Math.pow(0.91, fall)) / 0.09 };
		});
	}

	/** Anda e pula até o alvo; o alvo diz onde vai estar daqui a tantos ticks. Devolve se ficou de pé na altura dele. */
	private boolean go(String name, DoubleFunction<Vec3> target, double near) {
		Vec3 from = where();
		double ahead = 6;

		for (int i = 0; i < 90; i++) {
			Vec3 to = target.apply(ahead);
			double[] a = aim(to);
			boolean ground = a[2] > 0;

			if (ground && target.apply(0).subtract(where()).horizontalDistance() < near && Math.abs(a[5]) < 0.3) {
				keys(false, false, false);
				brake(false);
				tick();
				return true;
			}

			ahead = ground ? a[0] > 5 ? 24 : a[0] > 2.4 ? 11 : 2 : a[6];
			if (name.equals("balanço 2") || name.equals("almofada")) log(String.format(Locale.ROOT, "TR %s %d me %s alvo %s chao %s beira %.0f vel %.2f gira %.0f T %.0f prev %.2f dist %.2f", name, i, where(), target.apply(0), ground, a[3], a[4], a[1], a[6], a[7], a[0]));
			boolean aimed = a[1] < 12;
			// no ar, freia quando o embalo já passa do meio do alvo
			boolean forward = aimed && (ground ? a[0] > 0.2 + a[4] : a[7] < a[0] + 0.15);
			brake(aimed && !ground && a[7] > a[0] + 0.5);
			keys(forward, forward && (a[0] > 1.6 || !ground), forward && ground && a[3] > 0);
			tick();

			if (where().y < to.y - 4) {
				break;
			}
		}

		keys(false, false, false);
		brake(false);
		log(String.format(Locale.ROOT, "tentou %s de %s ate %s parou em %s", name, from, target.apply(0), where()));
		return false;
	}

	/** Recua até a beira de trás, para pegar embalo. */
	private boolean back(double x, double y, double z) {
		return go("recuo", t -> new Vec3(x, y, z), 0.22);
	}

	private boolean go(String name, double x, double y, double z) {
		return go(name, t -> new Vec3(x, y, z), 0.45);
	}

	/** Onde o meio de uma peça vai estar daqui a alguns ticks. */
	private Vec3 toy(int kind, int index, double later) {
		return context.computeOnClient(client -> {
			for (var entity : client.level.entitiesForRendering()) {
				if (entity instanceof ToyEntity toy && toy.kind() == kind && toy.index() == index) {
					return toy.top(client.level.getGameTime() + later).subtract(O);
				}
			}

			return Vec3.ZERO;
		});
	}

	private boolean first() {
		return go("dominó 1", -12.3, 1, 12.5) && go("dominó 2", -8, 2, 12.5) && go("dominó 3", -4, 3, 12.5) && go("dominó 4", 0, 4, 12.5)
				&& go("dominó 5", 4, 5, 12.3) && go("borracha", 8.5, 5, 12.4) && go("lápis", 8.5, 5, 9) && go("metade do lápis", 8.5, 5, 1.3)
				&& go("fim do lápis", 8.5, 5, -2.2) && go("borracha vermelha", 8.4, 6, -6.5) && go("metade vermelha", -2.8, 6, -7.5)
				&& go("fim do lápis vermelho", -6.2, 6, -7.5) && go("livro 1", -10.5, 7, -8.4) && go("livro 2", -10.5, 8, -2.4) && back(-10.5, 8, -3) && go("livro 3", -10.5, 9, 5);
	}

	private boolean second() {
		go("beira do livro", -10.2, 9, 3.6);
		int seat = -1;

		for (int i = 0; i < 200 && seat < 0; i++) {
			for (int c = 0; c < 4; c++) {
				Vec3 soon = toy(ToyEntity.CUSHION, c, 13);

				if (soon.x < -4.9 && soon.z < 3.6 && soon.z > 1.9) {
					seat = c;
				}
			}

			aim(new Vec3(-6, 10, 1.6));
			tick();
		}

		int on = seat;

		if (seat < 0 || !go("almofada", t -> toy(ToyEntity.CUSHION, on, t), 0.6)) {
			return false;
		}

		photoTaken("c1-no-carrossel");

		for (int i = 0; i < 300; i++) {
			Vec3 at = toy(ToyEntity.CUSHION, on, 0);
			Vec3 me = where();

			if (Math.abs(me.x - at.x) > 1.8 || Math.abs(me.z - at.z) > 1.8 || me.y < 9.5) {
				log("caiu da almofada em " + me + " ela em " + at);
				return false;
			}

			if (at.x > 6 && at.z > -1.4 && at.z < 1.4) {
				break;
			}

			aim(new Vec3(13.5, 11, 2.5));
			tick();
		}

		return go("cubo T", 13.4, 11, 3.2) && go("argola 1", 12.8, 12, -3.5) && go("argola 2", 9, 13, -8.6) && back(10, 13, -8.8) && go("argola 3", 2.8, 14, -11.4)
				&& go("argola 4", -2.2, 15, -11.5) && back(-0.95, 15, -11.5) && go("cubo L", -8.6, 16, -11.4);
	}

	private boolean third() {
		go("beira do cubo", -9.5, 16, -8.6);

		for (int i = 0; i < 130 && Math.abs(toy(ToyEntity.SWING, 0, 10).x + 9.5) > 0.7; i++) {
			aim(new Vec3(-9.5, 16, -3.5));
			tick();
		}

		if (!go("balanço 1", t -> toy(ToyEntity.SWING, 0, t), 0.7)) {
			return false;
		}

		photoTaken("c2-no-balanco");

		go("recuo no balanço", t -> toy(ToyEntity.SWING, 0, t).add(0, 0, -0.7), 0.35);

		for (int i = 0; i < 130 && Math.abs(toy(ToyEntity.SWING, 0, 25).x - toy(ToyEntity.SWING, 1, 34).x) > 0.8; i++) {
			aim(toy(ToyEntity.SWING, 1, 34));
			tick();
		}

		if (!go("balanço 2", t -> toy(ToyEntity.SWING, 1, t), 0.7)) {
			return false;
		}

		go("recuo no balanço", t -> toy(ToyEntity.SWING, 1, t).add(0, 0, -0.7), 0.35);

		for (int i = 0; i < 130 && Math.abs(toy(ToyEntity.SWING, 1, 10).x + 6.6) > 0.8; i++) {
			aim(new Vec3(-6.2, 17, 9.4));
			tick();
		}

		if (!go("caixa-surpresa", t -> new Vec3(-6.2, 17, 9.6), 0.8)) {
			return false;
		}

		for (int i = 0; i < 20 && where().y < 18; i++) {
			aim(new Vec3(0.5, 26, 11.3));
			tick();
		}

		double high = 0;

		for (int i = 0; i < 14; i++) {
			aim(new Vec3(0.5, 26, 11.3));
			high = Math.max(high, where().y);
			keys(where().y > 17.2, where().y > 17.2, false);
			tick();

			if (i == 8) {
				photoTaken("c3-lancado");
			}
		}

		log("a mola jogou ate " + high);
		return go("nuvem", 0.5, 26, 11.3);
	}

	private boolean fourth() {
		String[] names = { "estrela", "lua", "planeta", "estrela 2", "lua 2" };
		go("beira da nuvem", 2.6, 26, 10.4);

		for (int i = 0; i < 220 && toy(ToyEntity.MOBILE, 0, 14).z < 5.2; i++) {
			aim(toy(ToyEntity.MOBILE, 0, 14));
			tick();
		}

		for (int k = 0; k < 5; k++) {
			int now = k;

			if (!go(names[k], t -> toy(ToyEntity.MOBILE, now, t), 1.5)) {
				return false;
			}

			if (k == 2) {
				photoTaken("c4-no-movel");
			}
		}

		return go("topo", -3.9, 32, 0.9) && go("frente da caixinha", -2, 32, 2.7) && go("quina", 3.2, 32, 2.8) && go("frente da manivela", 4.3, 32, 1.6);
	}

	private void photoTaken(String name) {
		if (film == null) {
			photo(name);
		}
	}

	/** Tenta um trecho até três vezes: quem joga também erra. */
	private boolean stretch(String name, int lamp, Supplier<Boolean> way) {
		for (int i = 1; i <= 4; i++) {
			tp(ToyTower.rest(lamp), 0, 10);
			context.waitTicks(10);
			server.runOnServer(s -> player(s).setHealth(20));

			if (way.get()) {
				log("trecho " + name + " na tentativa " + i);
				return true;
			}

			keys(false, false, false);
			context.waitTicks(70);
		}

		return false;
	}

	// ---------- partes

	private void calls() {
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(O.add(-34, 0, 0.5), 90, 0);
		context.waitTicks(140);

		for (int i = 0; i < 150 && (i < 6 || context.computeOnClient(client -> com.steelandblood.client.MeiCall.active())); i++) {
			context.waitTicks(20);
		}

		server.runCommand("effect clear @p");
		server.runCommand("clear @p");
	}

	private void practice() {
		server.runOnServer(s -> ToyTower.set(level(s), false));
		tp(O.add(-14.6, 0, 9), -60, 0);
		context.waitTicks(260);

		for (int i = 0; i < 16; i++) {
			int part = i % 2 + 2;
			tp(ToyTower.rest(part - 1), 0, 10);
			context.waitTicks(10 + i * 7);
			boolean ok = part == 2 ? second() : third();
			log("treino " + part + " " + ok);
			keys(false, false, false);
			context.waitTicks(ok ? 5 : 60);
		}

		throw new AssertionError("fim do treino");
	}

	private boolean isFilmed() {
		return context.computeOnClient(client -> com.steelandblood.client.BossCutscene.active());
	}

	private void intro() {
		tp(O.add(-24, 0, 6), -110, 0);
		context.waitTicks(10);
		check("longe da torre não há apresentação", !isFilmed(), "cena");
		film("vintro");
		ticks(4);
		tp(O.add(-14.6, 0, 9), -60, 0);
		ticks(20);
		check("perto da torre começa a apresentação", isFilmed(), "nada");
		server.runCommand("damage @p 6 minecraft:generic");
		ticks(ToyTower.SCENE[ToyTower.INTRO] - 6);
		film = null;
		check("a apresentação acaba", !isFilmed(), "ainda");
		check("ninguém se machuca assistindo", health() == 20, "vida " + health());
		tp(O.add(-34, 0, 0.5), 90, 0);
		context.waitTicks(20);
		tp(O.add(-14.6, 0, 9), -60, 0);
		context.waitTicks(20);
		check("e só passa uma vez", !isFilmed(), "de novo");
	}

	private boolean isDomino(int index) {
		return server.computeOnServer(s -> !level(s).getBlockState(BlockPos.containing(O.add(-13 + index * 4, 0, 12))).isAir());
	}

	/** Pisar no primeiro dominó derruba todos, um atrás do outro; depois eles se levantam. */
	private void toppling() {
		tp(O.add(-12, 1, 12.5), -90, 20);
		context.waitTicks(40);
		check("o primeiro dominó cai", !isDomino(0) && isDomino(4), "de pé");
		camera(CameraType.THIRD_PERSON_BACK);
		photo("a8-dominos-caindo");
		context.waitTicks(48);
		check("o último também", !isDomino(4), "de pé");
		context.waitTicks(100);
		check("todos se levantam", isDomino(0) && isDomino(1) && isDomino(2) && isDomino(3) && isDomino(4), "faltam");
		camera(CameraType.FIRST_PERSON);
	}

	private void views() {
		server.runCommand("gamemode spectator @p");
		look(O.add(26, 22, 30), O.add(0, 17, 0));
		context.waitTicks(120);
		photo("a0-torre-de-frente");
		look(O.add(-28, 24, -20), O.add(0, 17, 0));
		context.waitTicks(40);
		photo("a1-torre-por-tras");
		look(O.add(13, 13, 17), O.add(1, 9, 3));
		context.waitTicks(20);
		photo("a2-carrossel");
		look(O.add(-19, 21, -9), O.add(-8, 18, 1));
		context.waitTicks(20);
		photo("a3-balancos");
		look(O.add(-2, 20, 19), O.add(-6, 17.5, 10));
		context.waitTicks(20);
		photo("a4-caixa");
		look(O.add(-0.6, 20.4, 3.4), O.add(-6, 19.4, 10));
		context.waitTicks(10);
		film("vmola");
		ticks(10);
		server.runOnServer(s -> level(s).getEntities(ModEntities.TOY, toy -> toy.kind() == ToyEntity.CLOWN).get(0).launch());
		ticks(16);
		photo("a4b-palhaco");
		ticks(66);
		film = null;
		look(O.add(12, 35, 14), O.add(0, 31, 0));
		context.waitTicks(20);
		photo("a5-movel");
		look(O.add(6.6, 33.4, 5.4), O.add(1, 34.6, -1.5));
		context.waitTicks(20);
		photo("a6-caixinha");
		look(O.add(-18, 1.2, 15.6), O.add(-8, 4, 8));
		context.waitTicks(20);
		photo("a7-comeco");
		int toys = server.computeOnServer(s -> level(s).getEntities(ModEntities.TOY, toy -> true).size());
		check("as 18 peças estão na torre", toys == 18, "achadas " + toys);
	}

	private void fence() {
		look(new Vec3(150, 80, 190), new Vec3(128, 70, 174));
		context.waitTicks(60);
		photo("b0-cerca-fechada");
		check("a cerca do berço está de pé", server.computeOnServer(s -> BedArena.isCribUp(level(s), RUG)), "baixa");
		server.runCommand("gamemode survival @p");
		tp(new Vec3(120, 69, 176), 0, 0);
		context.waitTicks(50);
		check("quem aparece lá dentro sai", where().x > -39, "em " + where());
	}

	private void climb() {
		camera(CameraType.THIRD_PERSON_BACK);
		check("trecho 1: até o primeiro abajur", stretch("1", 0, this::first), "não chegou");
		context.waitTicks(4);
		check("o primeiro abajur acendeu", lamp() == 1 && isLit(-13, 10, 6), "abajur " + lamp());
		photo("c0-abajur");
		check("trecho 2: até o segundo abajur", stretch("2", 1, this::second), "não chegou");
		context.waitTicks(4);
		check("o segundo abajur acendeu", lamp() == 2 && isLit(-12, 17, -13), "abajur " + lamp());
		check("trecho 3: até a nuvem", stretch("3", 2, this::third), "não chegou");
		context.waitTicks(4);
		check("o terceiro abajur acendeu", lamp() == 3 && isLit(3, 27, 12), "abajur " + lamp());
		check("trecho 4: até o topo", stretch("4", 3, this::fourth), "não chegou");
		photo("c5-topo");

		// a subida inteira, de uma vez, em vídeo
		boolean whole = false;

		for (int i = 0; i < 4 && !whole; i++) {
			server.runOnServer(s -> {
				ToyTower.set(level(s), false);
				player(s).setHealth(20);
			});
			tp(ToyTower.rest(0), -90, 10);
			context.waitTicks(40);
			film("v" + i);
			ticks(10);
			whole = first() && second() && third() && fourth();
			ticks(16);
			film = null;
			keys(false, false, false);
			log("subida " + i + " " + whole + " quadros " + frame);
			context.waitTicks(80);
		}

		check("a torre inteira de uma vez, só com o teclado", whole, "não chegou");
	}

	private boolean isLit(int x, int y, int z) {
		return server.computeOnServer(s -> level(s).getBlockState(BlockPos.containing(O.add(x, y, z))).getValue(BlockStateProperties.LIT));
	}

	private void falling() {
		server.runOnServer(s -> ToyTower.set(level(s), false));
		tp(ToyTower.rest(2), 0, 10);
		context.waitTicks(20);
		server.runOnServer(s -> player(s).setHealth(20));
		film("vqueda");
		ticks(12);

		// anda para fora do cubo
		for (int i = 0; i < 40 && where().y > 12; i++) {
			aim(new Vec3(-20, 16, -11));
			keys(true, false, false);
			tick();
		}

		keys(false, false, false);
		ticks(75);
		film = null;
		check("caiu: volta ao último abajur", where().distanceTo(ToyTower.rest(2).subtract(O)) < 1, "em " + where());
		check("cair tira 1 coração", health() == 18, "vida " + health());
		server.runOnServer(s -> player(s).setHealth(1));
		tp(O.add(-17, 20, -12), 0, 0);
		context.waitTicks(80);
		check("a queda nunca mata", health() == 1, "vida " + health());
		server.runOnServer(s -> player(s).setHealth(20));
	}

	private void song() {
		tp(O.add(4.6, 32, 1.4), 180, 20);
		camera(CameraType.FIRST_PERSON);
		context.waitTicks(20);
		context.runOnClient(client -> {
			Vec3 way = O.add(4, 34, -1.5).subtract(client.player.getEyePosition());
			client.player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
			client.player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
		});
		photo("d0-manivela");
		context.getInput().holdKey(options -> options.keyUse);
		context.waitTicks(20);
		check("a manivela começa a cena dela", isFilmed() && server.computeOnServer(s -> ToyTower.isAwake(level(s))), "nada");
		context.waitTicks(ToyTower.SCENE[ToyTower.WAKE] + 20);
		check("a cena acaba e a canção continua para quem segura", !isFilmed(), "ainda");
		photo("d1-girando");
		context.getInput().releaseKey(options -> options.keyUse);
		context.waitTicks(20);
		int now = server.computeOnServer(s -> ToyTower.turned(level(s)));
		context.waitTicks(30);
		check("soltou, parou", now > 90 && now < 140 && now == server.computeOnServer(s -> ToyTower.turned(level(s))), "girou " + now);
		server.runOnServer(s -> ToyTower.set(level(s), false));
		context.waitTicks(45);
		film("vcancao");
		ticks(6);
		context.getInput().holdKey(options -> options.keyUse);
		ticks(200);
		check("ainda não abriu", !server.computeOnServer(s -> ToyTower.isOpen(level(s))), "aberta");

		for (int i = 0; i < 260 && server.computeOnServer(s -> ToyTower.turned(level(s))) < ToyTower.SONG; i++) {
			tick();
		}

		context.getInput().releaseKey(options -> options.keyUse);
		ticks(16);
		check("a canção tocou até o fim", server.computeOnServer(s -> ToyTower.turned(level(s))) >= ToyTower.SONG, "girou");
		camera(CameraType.FIRST_PERSON);
		server.runCommand("gamemode spectator @p");
		look(O.add(-14, 38, 26), O.add(-22, 15, 0));
		ticks(60);
		look(new Vec3(138, 94, 196), new Vec3(117, 69, 174));
		ticks(50);
		film = null;
		context.waitTicks(10);
		photo("d2-berco-aberto");
		check("a cerca desceu", !server.computeOnServer(s -> BedArena.isCribUp(level(s), RUG)) && server.computeOnServer(s -> level(s).getBlockState(RUG.offset(23, 0, 0)).isAir()), "de pé");
		check("a torre ficou aberta", server.computeOnServer(s -> ToyTower.isOpen(level(s))), "fechada");
		look(O.add(-30, 26, 24), O.add(-18, 14, 0));
		context.waitTicks(20);
		photo("d3-escorregador");
		server.runCommand("gamemode survival @p");
		tp(O.add(-4.6, 32, 0.5), 90, 25);
		camera(CameraType.THIRD_PERSON_BACK);
		context.waitTicks(20);
		film("vlencol");
		ticks(8);

		for (int i = 0; i < 140 && where().x > -40; i++) {
			aim(new Vec3(-60, 0, 0.5));
			keys(true, false, false);
			tick();
		}

		keys(false, false, false);
		ticks(20);
		film = null;
		check("o escorregador leva até o tapete", where().x < -39 && Math.abs(where().y) < 1.2, "em " + where());
		check("escorregar não machuca", health() == 20, "vida " + health());
		photo("d4-no-tapete");
		camera(CameraType.FIRST_PERSON);
	}

	private void after() {
		server.runCommand("gamemode spectator @p");
		tp(new Vec3(390, 90, 690), 0, 0);
		context.waitTicks(200);
		look(O.add(-30, 26, 24), O.add(-18, 14, 0));
		context.waitTicks(160);
		int toys = server.computeOnServer(s -> level(s).getEntities(ModEntities.TOY, toy -> true).size());
		check("de volta, continua aberta e com as 18 peças", toys == 18 && server.computeOnServer(s -> ToyTower.isOpen(level(s)) && !BedArena.isCribUp(level(s), RUG)
				&& level(s).getBlockState(BlockPos.containing(O.add(-16, 21, 0))).is(Blocks.SMOOTH_QUARTZ_STAIRS)), "peças " + toys);

		// mundo de antes desta versão
		server.runOnServer(s -> {
			ToyTower.set(level(s), false);
			BlockPos.betweenClosed(BlockPos.containing(O.add(-1, 0, -1)), BlockPos.containing(O.add(1, 30, 1))).forEach(pos -> level(s).setBlock(pos, Blocks.DIRT.defaultBlockState(), 2));
			MapPatch.forget(level(s));
		});
		boolean back = false;

		for (int i = 0; i < 60 && !back; i++) {
			context.waitTicks(20);
			back = server.computeOnServer(s -> level(s).getBlockState(BlockPos.containing(O)).is(Blocks.DIRT) == false && BedArena.isCribUp(level(s), RUG));
		}

		context.waitTicks(40);
		photo("e0-mundo-antigo");
		check("mundo antigo ganha a torre e a cerca fechada", back, "não voltou");
		server.runCommand("sab manha");
		context.waitTicks(60);
		check("quem já venceu a Cama Andante não precisa subir", server.computeOnServer(s -> ToyTower.isOpen(level(s)) && !BedArena.isCribUp(level(s), RUG)), "fechada");
	}
}
