package com.steelandblood.test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.CameraType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.BathEntity;
import com.steelandblood.entity.DuckEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.world.DuckBath;

/** A Banheira do Patinho: um jogador de mentira resolve tudo com o teclado e o mouse, erra cada desafio uma vez e chega na ilha. */
public class BanheiraClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	/** Vídeo sendo gravado: um quadro por tick. */
	private String film;
	private int frame;
	private final java.util.Set<String> held = new java.util.HashSet<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.renderDistance().set(9);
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
			intro();
			guards();
			views();
			water();
			trap();
			drain();
			finish();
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
		return context.computeOnClient(client -> client.player.position());
	}

	private Vec3 at(double u, double s, double y) {
		return new Vec3(655.5 + s, 59 + y, 240 - u);
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private String state() {
		return server.computeOnServer(s -> DuckBath.describe(level(s)));
	}

	private String measures() {
		return server.computeOnServer(s -> Arrays.toString(DuckBath.measures(level(s))));
	}

	private String mode() {
		return server.computeOnServer(s -> DuckBath.mode(level(s)));
	}

	private double[] duck() {
		return server.computeOnServer(s -> DuckBath.duckAt(level(s)));
	}

	private boolean isRiding() {
		return context.computeOnClient(client -> client.player.getVehicle() instanceof DuckEntity);
	}

	private boolean isFilmed() {
		return context.computeOnClient(client -> com.steelandblood.client.BossCutscene.active());
	}

	// ---------- jogador de mentira

	private void hold(String key, boolean on) {
		if (held.contains(key) == on) {
			return;
		}

		if (on) held.add(key); else held.remove(key);
		var input = context.getInput();
		java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> which = options -> switch (key) {
			case "w" -> options.keyUp;
			case "a" -> options.keyLeft;
			case "d" -> options.keyRight;
			case "space" -> options.keyJump;
			case "shift" -> options.keyShift;
			default -> options.keySprint;
		};

		if (on) input.holdKey(which); else input.releaseKey(which);
	}

	private void letGo() {
		for (String key : List.copyOf(held)) {
			hold(key, false);
		}
	}

	/** Olha para um lugar, sem sair do lugar. */
	private void face(Vec3 target) {
		context.runOnClient(client -> {
			Vec3 way = target.subtract(client.player.getEyePosition());
			client.player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
			client.player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
		});
	}

	private Vec3 piece(int kind, int index) {
		return server.computeOnServer(s -> level(s).getEntities(ModEntities.BATH, p -> p.kind() == kind && p.index() == index).get(0).position());
	}

	private void use() {
		context.getInput().pressKey(options -> options.keyUse);
	}

	/** Vai até a válvula pela beirada e clica nela de verdade. */
	private void valve(int kind, int index) {
		Vec3 it = piece(kind, index);
		tp(it.add(0, 0.05, 1.9), 0, 0);
		ticks(4);
		face(it.add(0, 1.5, 0));
		ticks(2);
		use();
		ticks(3);
	}

	private void calm(int most) {
		for (int i = 0; i < most && !server.computeOnServer(s -> DuckBath.isCalm(level(s))); i++) {
			tick();
		}

		ticks(16);
	}

	private void board() {
		for (int i = 0; i < 6 && !isRiding(); i++) {
			double[] d = duck();
			tp(at(d[0], 10, 13.05), 0, 0);
			ticks(3);

			if (i >= 0) {
				// baixo demais para alcançar da beirada: pula na água ao lado dele
				double[] e = duck();
				Vec3 duck = context.computeOnClient(client -> {
					for (var entity : client.level.entitiesForRendering()) {
						if (entity instanceof DuckEntity) {
							return entity.position();
						}
					}

					return Vec3.ZERO;
				});
				tp(duck.add(4.2, 0.2, 0), 90, 0);
				ticks(2);
				face(duck.add(0, 2.5, 0));
				ticks(1);
				use();
				ticks(5);
			}
		}

		context.runOnClient(client -> {
			client.player.setYRot(180);
			client.player.setXRot(12);
		});
	}

	private void leave() {
		hold("shift", true);
		ticks(4);
		hold("shift", false);
		ticks(6);
	}

	/** Pilota até passar de um lugar, desviando do sabonete. */
	private boolean pilot(double to, int most) {
		for (int i = 0; i < most; i++) {
			double[] d = duck();

			if (d[0] >= to || !mode().equals("FLOAT")) {
				letGo();
				return true;
			}

			boolean soap = d[0] > 20 && d[0] < 48;
			double want = soap ? -2.2 : 0;
			hold("w", true);
			hold("a", d[1] > want + 0.4);
			hold("d", d[1] < want - 0.4);
			tick();
		}

		letGo();
		return false;
	}

	// ---------- partes

	private void calls() {
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(new Vec3(640.5, 66.2, 262), 180, 0);
		context.waitTicks(140);

		for (int i = 0; i < 150 && (i < 6 || context.computeOnClient(client -> com.steelandblood.client.MeiCall.active())); i++) {
			context.waitTicks(20);
		}

		server.runCommand("effect clear @p");
		server.runCommand("clear @p");
	}

	private void guards() {
		tp(new Vec3(658, 65.1, 106), -90, 0);
		context.waitTicks(30);
		check("a ilha do James está fechada para quem não vem de pato", where().z > 200, "em " + where());
		tp(new Vec3(700.5, 65.1, 209), 180, 0);
		context.waitTicks(30);
		check("sem a lanterna, a correnteza leva para longe do Polvo", where().z > 220, "em " + where());
		int james = server.computeOnServer(s -> level(s).getEntities(ModEntities.KEEPER, k -> true).size());
		tp(new Vec3(640.5, 66.2, 262), 180, 0);
		context.waitTicks(10);
		log("James na ilha: " + james);
	}

	private void intro() {
		tp(new Vec3(640.5, 66.2, 262), 180, 0);
		context.waitTicks(60);
		check("longe da banheira não há apresentação", !isFilmed(), "cena");
		server.runOnServer(s -> player(s).setHealth(20));
		film("vintro");
		ticks(4);
		tp(new Vec3(646.5, 66.1, 249), 180, 0);
		ticks(20);
		check("perto da banheira começa a apresentação", isFilmed(), "nada em " + where() + " pronta=" + server.computeOnServer(s -> DuckBath.isReady(level(s))));
		log("vida ao começar " + health());
		server.runOnServer(s -> player(s).setHealth(20));
		server.runCommand("damage @p 6 minecraft:generic");
		ticks(DuckBath.SCENE[DuckBath.INTRO] - 40);
		float unhurt = health();
		ticks(32);
		film = null;
		check("a apresentação acaba", !isFilmed(), "ainda");
		check("ninguém se machuca assistindo", unhurt == 20, "vida " + unhurt);
		int pieces = server.computeOnServer(s -> level(s).getEntities(ModEntities.BATH, p -> true).size());
		check("as 13 peças e o patinho estão lá", pieces == 13 && server.computeOnServer(s -> level(s).getEntities(ModEntities.GIANT_DUCK, d -> true).size()) == 1, "peças " + pieces);
		check("a água começa em 2, 1 e 2", measures().equals("[2, 1, 2]"), measures());
	}

	private void views() {
		server.runCommand("gamemode spectator @p");
		look(new Vec3(622, 100, 262), new Vec3(655, 64, 205));
		context.waitTicks(160);
		photo("a0-banheira");
		look(new Vec3(690, 104, 176), new Vec3(645, 62, 150));
		context.waitTicks(80);
		photo("a1-toboga-e-farol");
		look(new Vec3(651.2, 69.5, 218.2), new Vec3(655.5, 68.8, 227.5));
		context.waitTicks(30);
		photo("a2-pato-de-perto");
		look(new Vec3(646.5, 72.5, 224), new Vec3(655.5, 68, 231));
		context.waitTicks(20);
		photo("a3-pato-de-lado");
		look(new Vec3(652, 76, 212), new Vec3(658, 65, 200));
		context.waitTicks(20);
		photo("a4-sabonete-e-chuveiro");
		look(new Vec3(645, 84, 198), new Vec3(657, 68, 178));
		context.waitTicks(20);
		photo("a5-tanque-do-ralo");
		look(new Vec3(612, 74, 240), new Vec3(634, 70, 196));
		context.waitTicks(40);
		photo("a6-coisas-de-banheiro");
		look(new Vec3(640, 76, 90), new Vec3(662, 70, 118));
		context.waitTicks(60);
		photo("a7-ilha-do-james");
		look(new Vec3(645, 69, 256), new Vec3(654, 70, 238));
		context.waitTicks(40);
		photo("a8-entrada");
		look(new Vec3(706, 92, 230), new Vec3(703, 62, 196));
		context.waitTicks(60);
		photo("a9-polvo-sem-pier");
		check("a banheira não deixa ninguém quebrar blocos", server.computeOnServer(s -> com.steelandblood.world.BossAreas.contains(level(s), net.minecraft.core.BlockPos.containing(at(30, 11, 12)))), "livre");
	}

	/** Só a água: vermelha, amarela sem gelo, gelo, três vezes a amarela, azul. */
	private void water() {
		server.runCommand("gamemode survival @p");
		camera(CameraType.THIRD_PERSON_BACK);
		tp(at(10, 10.5, 13.05), 90, 20);
		ticks(10);
		film("vagua");
		valve(BathEntity.VALVE, DuckBath.RED);
		ticks(20);
		photoTaken("b1-valvula-vermelha");
		ticks(50);
		check("a vermelha: 4, 0 e 1", measures().equals("[4, 0, 1]"), measures());
		film = null;
		camera(CameraType.FIRST_PERSON);
		check("a água de verdade subiu", server.computeOnServer(s -> level(s).getBlockState(net.minecraft.core.BlockPos.containing(at(3.5, 3, 10.2))).is(net.minecraft.world.level.block.Blocks.WATER)
				&& !level(s).getBlockState(net.minecraft.core.BlockPos.containing(at(3.5, 3, 11.2))).is(net.minecraft.world.level.block.Blocks.WATER)
				&& !level(s).getBlockState(net.minecraft.core.BlockPos.containing(at(26.5, 3, 3.2))).is(net.minecraft.world.level.block.Blocks.WATER)), state());
		valve(BathEntity.VALVE, DuckBath.RED);
		ticks(20);
		check("e de novo ela trava", measures().equals("[4, 0, 1]"), measures());
		onSoap();
		use();
		ticks(20);
		check("sem gelo, o sabonete gira e nada muda", measures().equals("[4, 0, 1]"), measures());

		for (int i = 0; i < 90; i++) {
			tick();
		}

		check("dá para ficar de pé no sabonete sem ser expulso", Math.abs(where().y - piece(BathEntity.SOAP, 0).y - 1.6) < 0.3, "em " + where());
		film("vgelo");
		camera(CameraType.THIRD_PERSON_BACK);
		valve(BathEntity.TAP, 0);
		ticks(6);
		look(at(38.5, -10, 13.05), at(38.5, 4.5, 6));
		ticks(20);
		// pula da beirada para o gelo e corre até o sabonete
		run(at(38.5, 1.2, 3), 60, false);
		run(at(38.5, 3.2, 3), 24, true);
		ticks(2);
		boolean on = where().y > piece(BathEntity.SOAP, 0).y + 1.4;
		check("do gelo dá para pular no sabonete", on, "em " + where() + " " + state());

		if (!on) {
			onSoap();
		}

		for (int i = 0; i < 3; i++) {
			face(piece(BathEntity.VALVE, DuckBath.YELLOW).add(0, 1.5, 0));
			ticks(1);
			use();
			ticks(16);
		}

		photoTaken("b2-gelo");
		check("no gelo a água espera", measures().equals("[4, 0, 1]"), measures() + " " + state());
		calm(400);
		film = null;
		camera(CameraType.FIRST_PERSON);
		check("três giros da amarela: 1, 3 e 1", measures().equals("[1, 3, 1]"), measures());
		valve(BathEntity.VALVE, DuckBath.BLUE);
		calm(200);
		check("a azul: 1, 1 e 3", measures().equals("[1, 1, 3]"), measures());
	}

	private void onSoap() {
		Vec3 soap = piece(BathEntity.SOAP, 0);
		tp(soap.add(-1.7, 1.65, 0), -90, 20);
		ticks(6);
		face(piece(BathEntity.VALVE, DuckBath.YELLOW).add(0, 1.5, 0));
		ticks(2);
	}

	private void run(Vec3 to, int most, boolean leap) {
		for (int i = 0; i < most; i++) {
			face(to.add(0, 1.6, 0));
			Vec3 me = where();
			double left = Math.hypot(to.x - me.x, to.z - me.z);

			if (left < 0.5) {
				break;
			}

			hold("w", true);
			hold("sprint", true);
			hold("space", leap && context.computeOnClient(client -> client.player.onGround()));
			tick();
		}

		letGo();
	}

	/** O pato passa a primeira comporta, e o Polvo começa a trapacear. */
	private void trap() {
		film("vpato");
		camera(CameraType.THIRD_PERSON_BACK);
		board();
		check("sobe no pato", isRiding(), state());
		boolean through = pilot(29, 500);
		photoTaken("c1-no-tanque-dois");
		check("passa para o segundo tanque", through && duck()[0] >= 29, state());
		film = null;
		leave();
		check("desce na beirada", !isRiding() && where().y > 71.5, "em " + where());
		film("vtentaculo");
		valve(BathEntity.VALVE, DuckBath.RED);
		ticks(90);
		photoTaken("c2-tentaculo");
		calm(400);
		film = null;
		check("ninguém bateu: o Polvo desfaz o giro", measures().equals("[1, 1, 3]"), measures());
		film("vtapa");
		valve(BathEntity.VALVE, DuckBath.RED);
		beat(DuckBath.RED);
		film = null;
		calm(200);
		check("com 4 golpes ele solta, e o giro vale", measures().equals("[3, 0, 2]"), measures() + " " + state());
		camera(CameraType.FIRST_PERSON);
		valve(BathEntity.TAP, 0);
		ticks(20);
		onSoap();

		for (int i = 0; i < 2; i++) {
			face(piece(BathEntity.VALVE, DuckBath.YELLOW).add(0, 1.5, 0));
			ticks(1);
			use();
			ticks(17);
		}

		check("o pato fica preso no gelo", isStuck(), state());
		calm(400);
		check("mais dois da amarela: 1, 2 e 2", measures().equals("[1, 2, 2]"), measures());
	}

	private boolean isStuck() {
		double[] d = duck();
		ticks(5);
		return Math.abs(duck()[0] - d[0]) < 0.001;
	}

	private void beat(int valve) {
		Vec3 it = piece(BathEntity.VALVE, valve);
		server.runCommand("give @p minecraft:iron_sword");

		for (int i = 0; i < 160 && !state().contains("garra=" + valve); i++) {
			tick();
		}

		tp(it.add(0, 0.05, 3), 180, -10);
		ticks(12);

		for (int i = 0; i < 12 && state().contains("garra=" + valve); i++) {
			face(it.add(0, 2.4, 0));
			ticks(1);
			context.getInput().pressKey(options -> options.keyAttack);
			ticks(11);
		}

		photoTaken("tapa");
	}

	/** O ralo: na primeira vez engole o pato, na segunda alguém mergulha com a tampa. */
	private void drain() {
		camera(CameraType.THIRD_PERSON_BACK);
		board();
		film("vralo");
		check("chega no terceiro tanque", pilot(54, 700), state());
		ticks(60);
		check("o ralo abre", state().contains("ralo=OPEN") && mode().equals("SWIRL"), state());
		photoTaken("d1-ralo");
		film = null;
		ticks(DuckBath.DRAIN_TIME);
		check("sem tampa, engole o pato", !isRiding(), state());
		ticks(60);
		check("e ele volta para o começo do tanque", Math.abs(duck()[0] - 51.8) < 0.5 && mode().equals("FLOAT"), state());
		board();
		pilot(54, 300);
		film("vmergulho");
		ticks(30);
		leave();
		Vec3 plug = piece(BathEntity.PLUG, 0);
		tp(at(58.7, 10, 13.05), -90, 0);
		ticks(3);
		face(plug.add(0, 0.6, 0));
		ticks(2);
		use();
		ticks(8);
		photoTaken("d2-com-a-tampa");
		tp(at(56.5, 6, 8), 90, 60);
		ticks(6);

		for (int i = 0; i < 160 && state().contains("ralo=OPEN"); i++) {
			Vec3 me = where();
			Vec3 mouth = at(56.5, 0, 0.6);
			face(mouth);
			hold("w", Math.hypot(me.x - mouth.x, me.z - mouth.z) > 0.8);
			hold("shift", true);
			tick();
		}

		letGo();
		photoTaken("d3-tampado");
		check("mergulhando com a tampa, o ralo fecha", state().contains("ralo=PLUGGED"), state() + " em " + where());
		ticks(80);
		film = null;
		check("o pato fica livre e reto", mode().equals("FLOAT"), state());
	}

	private void finish() {
		board();
		pilot(60.3, 200);
		hold("w", true);
		ticks(20);
		letGo();
		check("com pouca água o botão fica alto demais", mode().equals("FLOAT"), state());
		leave();
		film("vfinal");
		valve(BathEntity.VALVE, DuckBath.BLUE);
		beat(DuckBath.BLUE);
		calm(200);
		check("a última azul: 1, 0 e 4", measures().equals("[1, 0, 4]"), measures());
		board();
		hold("w", true);

		for (int i = 0; i < 120 && mode().equals("FLOAT"); i++) {
			tick();
		}

		letGo();
		check("o pato bica o botão", mode().equals("PECK"), state());
		ticks(32);
		photoTaken("e1-bica");
		check("com a cena da comporta", isFilmed(), "sem cena");
		server.runCommand("damage @p 6 minecraft:generic");
		ticks(DuckBath.SCENE[DuckBath.RELEASE] - 30);
		check("e começa a descida", mode().equals("SLIDE"), state());

		// primeiro sem desviar: bate
		for (int i = 0; i < 200 && !mode().equals("CRASH"); i++) {
			tick();
		}

		photoTaken("e2-bateu");
		check("sem desviar, bate", mode().equals("CRASH"), state());
		film = null;
		server.runOnServer(s -> player(s).setHealth(20));

		for (int i = 0; i < 60 && !mode().equals("SLIDE"); i++) {
			tick();
		}

		check("e volta para o topo", duck()[2] < 2, state());
		film("vdescida");
		int crashes = 0;
		String last = "";
		double side = 0;

		for (int i = 0; i < 1500 && !mode().equals("LAND"); i++) {
			String mode = mode();
			crashes += mode.equals("CRASH") && !last.equals("CRASH") ? 1 : 0;

			if (crashes > 0 && mode.equals("SLIDE") && last.equals("CRASH")) {
				cut("vdescida");
				frame = 0;
			}

			last = mode;
			double[] d = duck();
			double want = dodge(d[2], d[1]);
			double soon = d[1] + (d[1] - side) * 2.8;
			side = d[1];
			hold("a", soon > want + 0.2);
			hold("d", soon < want - 0.2);
			tick();

			if (i % 8 == 0) {
				log(String.format(Locale.ROOT, "desce d=%.1f s=%.2f quer=%.2f %s", d[2], d[1], want, mode));
			}
		}

		letGo();
		check("desviando, chega no fim", mode().equals("LAND"), state() + " batidas " + crashes);
		ticks(3);
		check("com a cena da chegada", isFilmed(), "sem cena");
		ticks(70);
		photoTaken("e3-chegou");
		ticks(DuckBath.SCENE[DuckBath.LAND] - 60);
		film = null;
		log("batidas " + crashes);
		check("a banheira fica aberta neste mundo", server.computeOnServer(s -> DuckBath.isOpen(level(s))), state());
		check("e o jogador está na praia do James", !isRiding() && where().distanceTo(new Vec3(651, 65, 108.5)) < 4, "em " + where());
		camera(CameraType.FIRST_PERSON);
		photo("e4-na-ilha");
	}

	private void cut(String name) {
		context.waitTicks(4);
		context.runOnClient(client -> {
			java.io.File[] files = new java.io.File(client.gameDirectory, "screenshots").listFiles((folder, file) -> file.contains("_" + name + "-"));

			for (java.io.File file : files == null ? new java.io.File[0] : files) {
				file.delete();
			}
		});
	}

	/** Para que lado ir agora. */
	private double dodge(double way, double side) {
		for (DuckBath.Track.Obstacle thing : DuckBath.Track.get().obstacles) {
			if (thing.at() + thing.half() + 1.3 < way) {
				continue;
			}

			if (thing.right() > 7) {
				return thing.left() - 2.7;
			}

			if (thing.left() < -7) {
				return thing.right() + 2.7;
			}

			return side < 0 ? -4.1 : 4.1;
		}

		return 0;
	}

	private void after() {
		server.runOnServer(s -> player(s).setHealth(20));
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(new Vec3(640, 66, 262), 180, 0);
		context.waitTicks(420);
		tp(at(10, 10, 13.05), 90, 20);
		context.waitTicks(40);
		check("o pato volta para quem quiser descer outra vez", duck()[0] < 20 && mode().equals("FLOAT"), state());
		check("a banheira fica cheia", measures().equals("[4, 4, 4]"), measures());
		photo("f1-cheia");
		tp(new Vec3(652, 65.1, 108), -90, 0);
		context.waitTicks(20);
		check("agora dá para ficar na ilha", where().z < 130, "em " + where());
		server.runCommand("execute in sab:quadro run sab banheira");
		context.waitTicks(30);
		check("o comando recomeça", measures().equals("[2, 1, 2]") && !server.computeOnServer(s -> DuckBath.isOpen(level(s))), measures());
	}

	private void photoTaken(String name) {
		log("quadro " + name + " " + film + " " + frame);
	}
}
