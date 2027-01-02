package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.block.BossDrawingBlock;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.client.BossCutscene;
import com.steelandblood.entity.SoldierAnim;
import com.steelandblood.entity.SoldierEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;
import com.steelandblood.item.MusicBoxItem;
import com.steelandblood.world.BossDrawings;
import com.steelandblood.world.MapPatch;
import com.steelandblood.world.SoldierYard;

/** Pátio do Soldado que Esperou: o portão, o gigante, o soldadinho, a última ordem, os itens e o desenho na porta. */
public class SoldadoClientTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(400, 112, 94);
	private static final Vec3 HOME = Vec3.atBottomCenterOf(ANCHOR);

	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private String film;
	private int frame;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
			client.options.renderDistance().set(8);
			client.options.fov().set(70);
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(40);
			server.runCommand("gamemode spectator @p");
			server.runCommand("execute as @p run sab quadro");
			context.waitTicks(60);
			server.runCommand("time set 6000");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:natural_health_regeneration false");
			yard();
			gate();
			intro();
			giant();
			burst();
			small();
			fight();
			leave();
			ending();
			items();
			recall();
		}

		log("FIM falhas=" + failures.size());

		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("; ", failures));
		}
	}

	// ---------- ajudas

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

	private static SoldierEntity boss(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.SOLDIER, boss -> true).get(0);
	}

	private void tp(double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
	}

	private void photo(String name) {
		context.takeScreenshot(name);
		log("foto " + name);
	}

	/** Anda no tempo gravando o vídeo, se houver um. */
	private void roll(int ticks) {
		for (int i = 0; i < ticks; i++) {
			context.waitTicks(1);

			if (film != null) {
				context.takeScreenshot(String.format(Locale.ROOT, "%s-%04d", film, frame++));
			}
		}
	}

	private void film(String name) {
		film = name;
		frame = 0;
	}

	private void look(Vec3 from, Vec3 to) {
		FilmCamera.look(HOME.add(from), HOME.add(to));
	}

	private void outside(boolean on) {
		context.runOnClient(client -> client.options.setCameraType(on ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
	}

	private void restore() {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.removeAllEffects();
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(10);
			player.setTicksFrozen(0);
			player.setDeltaMovement(Vec3.ZERO);
			player.setInvulnerableTime(0);
		});
		tough(tough);
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private float bossHealth() {
		return server.computeOnServer(s -> boss(s).getHealth());
	}

	private SoldierAnim anim() {
		return server.computeOnServer(s -> boss(s).anim());
	}

	private <T> T ask(java.util.function.Function<SoldierEntity, T> what) {
		return server.computeOnServer(s -> what.apply(boss(s)));
	}

	private boolean until(Predicate<SoldierEntity> wanted, int most) {
		for (int i = 0; i < most; i++) {
			if (server.computeOnServer(s -> wanted.test(boss(s)))) {
				return true;
			}

			roll(1);
		}

		return false;
	}

	private boolean until(SoldierAnim anim, int most) {
		return until(boss -> boss.anim() == anim, most);
	}

	/** Ele parado num ponto olhando para o jogador, os dois contados a partir do meio do pátio. */
	private void stage(Vec3 soldier, Vec3 me) {
		float yaw = (float) Math.toDegrees(Math.atan2(-(soldier.x - me.x), soldier.z - me.z));
		tp(HOME.x + me.x, HOME.y, HOME.z + me.z, yaw, -8);
		server.runOnServer(s -> {
			boss(s).setPassive(true);
			boss(s).place(HOME.add(soldier), yaw + 180);
		});
		context.waitTicks(12);
		restore();
	}

	private void perform(int number) {
		server.runOnServer(s -> boss(s).perform(player(s).level(), number, player(s)));
	}

	private void hitBoss(float amount) {
		server.runOnServer(s -> {
			boss(s).setInvulnerableTime(0);
			boss(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), amount);
		});
	}

	// ---------- partes

	private void command(String line) {
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(player(s).level()).withSuppressedOutput(), line));
	}

	private void yard() {
		tp(HOME.x + 26, 142, HOME.z + 44, 150, 34);
		context.waitTicks(300);
		photo("a01-patio");
		oldWorld();
		tp(HOME.x + 13, 117, HOME.z + 40, 158, 6);
		context.waitTicks(60);
		photo("a02-portao");
		tp(HOME.x + 3, 114, HOME.z + 17, 170, -2);
		context.waitTicks(40);
		photo("a03-ajoelhado");
		check("ele espera ajoelhado", anim() == SoldierAnim.SLEEP, "" + anim());
		command("summon minecraft:zombie 404 112 100");
		context.waitTicks(4);
		check("nenhum mob nasce no pátio", server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Mob.class, new AABB(ANCHOR).inflate(22),
				m -> !(m instanceof SoldierEntity)).size()) == 0, "mobs");
		check("com o portão fechado, a paliçada não tem buraco", server.computeOnServer(SoldadoClientTest::isClosed), "paliçada");
	}

	/** Espalha a partir do meio, na altura de um jogador: ninguém pode passar da cerca. */
	private static boolean isClosed(MinecraftServer s) {
		java.util.Deque<BlockPos> todo = new java.util.ArrayDeque<>(List.of(ANCHOR.offset(0, 0, 8)));
		java.util.Set<BlockPos> seen = new java.util.HashSet<>(todo);

		while (!todo.isEmpty()) {
			BlockPos at = todo.poll();

			if (Math.hypot(at.getX() - ANCHOR.getX(), at.getZ() - ANCHOR.getZ()) > 27) {
				log("escapou em " + at);
				return false;
			}

			for (var side : net.minecraft.core.Direction.values()) {
				BlockPos to = at.relative(side);

				if (to.getY() >= ANCHOR.getY() && to.getY() < ANCHOR.getY() + 30 && player(s).level().getBlockState(to).getCollisionShape(player(s).level(), to).isEmpty()
						&& seen.add(to)) {
					todo.add(to);
				}
			}
		}

		return true;
	}

	/** Um mundo de antes do pátio ganha o pátio quando alguém chega perto. */
	private void oldWorld() {
		server.runOnServer(s -> {
			boss(s).discard();

			for (BlockPos pos : BlockPos.betweenClosed(ANCHOR.offset(-6, -1, -6), ANCHOR.offset(6, -1, 6))) {
				player(s).level().setBlock(pos, Blocks.BLUE_ICE.defaultBlockState(), 2);
			}

			MapPatch.forget(player(s).level());
		});
		int left = 1;

		for (int i = 0; i < 90 && left > 0; i++) {
			context.waitTicks(20);
			left = server.computeOnServer(s -> MapPatch.pending(player(s).level()));
		}

		context.waitTicks(60);
		int count = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.SOLDIER, b -> true).size());
		int ice = server.computeOnServer(s -> {
			int found = 0;

			for (BlockPos pos : BlockPos.betweenClosed(ANCHOR.offset(-6, -1, -6), ANCHOR.offset(6, -1, 6))) {
				if (player(s).level().getBlockState(pos).is(Blocks.BLUE_ICE)) {
					found++;
					player(s).level().setBlock(pos, Blocks.SNOW_BLOCK.defaultBlockState(), 2);
				}
			}

			return found;
		});
		check("mundo antigo ganha o pátio e o Soldado", left == 0 && count == 1 && ice < 100, left + " pendentes, " + count + ", sobraram " + ice);
	}

	private boolean isShut() {
		return server.computeOnServer(s -> SoldierYard.gate().stream().flatMap(List::stream).anyMatch(pos -> !player(s).level().getBlockState(pos).isAir()));
	}

	private void gate() {
		server.runCommand("gamemode survival @p");
		tp(411.3, 112, 120.4, 155, 8);
		context.waitTicks(30);
		photo("a04-fechadura");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(30);
		check("sem a chave o portão não abre", isShut(), "portão");
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WIND_UP_KEY)));
		context.waitTicks(4);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		photo("a05-portao-subindo");
		context.waitTicks(40);
		photo("a06-aberto");
		check("a Chave de Corda abre o portão", !isShut(), "portão");
		check("e a chave não se gasta", server.computeOnServer(s -> player(s).getMainHandItem().is(ModItems.WIND_UP_KEY)), "chave");
		check("aberto, dá para entrar", !server.computeOnServer(SoldadoClientTest::isClosed), "caminho");
		server.runOnServer(s -> player(s).getInventory().clearContent());
	}

	private void intro() {
		tp(HOME.x + 4, HOME.y, HOME.z + 13, 165, -5);
		context.waitTicks(6);
		check("cena de entrada", context.computeOnClient(c -> BossCutscene.active()) && anim() == SoldierAnim.INTRO, "câmera");
		int now = 0;

		for (int at : new int[] { 12, 34, 50, 62, 80, 98, 112, 128, 140, 160, 184 }) {
			until(boss -> boss.anim() != SoldierAnim.INTRO || boss.animTime(0) >= at, 240);
			photo(String.format(Locale.ROOT, "b%02d-cena-%03d", 1 + now++, at));
		}

		until(boss -> boss.anim() != SoldierAnim.INTRO, 60);
		server.runOnServer(s -> boss(s).setPassive(true));
		context.waitTicks(4);
		check("a cena termina", !context.computeOnClient(c -> BossCutscene.active()), "câmera");
		photo("b20-luta-comeca");
	}

	private int tough;

	/** Resistência que dura até trocar: a arrumação entre um teste e outro tira todos os efeitos. */
	private void tough(int level) {
		tough = level;
		server.runCommand("effect clear @p");

		if (level > 0) {
			server.runCommand("effect give @p minecraft:resistance infinite " + (level - 1) + " true");
		}
	}

	private float lost() {
		return 20 - health();
	}

	private void giant() {
		// golpe preso
		stage(Vec3.ZERO, new Vec3(0, 0, 9));
		tough(3);
		look(new Vec3(-15, 6, 13), new Vec3(0, 6, 4));
		perform(0);
		until(SoldierAnim.HOLD, 60);
		context.waitTicks(4);
		photo("c01-golpe-preso");
		until(boss -> boss.anim() == SoldierAnim.STRIKE && boss.animTime(0) >= SoldierAnim.STRIKE_HIT, 80);
		photo("c02-pancada-a");
		context.waitTicks(3);
		photo("c03-pancada-b");
		check("a pancada é o golpe mais forte", Math.abs(lost() - SoldierEntity.SLAM_DAMAGE * 0.4F) < 0.5F, "perdeu " + lost());
		stage(Vec3.ZERO, new Vec3(0, 0, 9));
		perform(0);
		until(boss -> boss.anim() == SoldierAnim.STRIKE && boss.animTime(0) >= 3, 90);
		tp(HOME.x + 6, HOME.y, HOME.z + 8, 180, 0);
		context.waitTicks(10);
		check("quem sai do lado quando a espada desce não apanha", lost() == 0, "perdeu " + lost());
		float before = bossHealth();
		hitBoss(20);
		check("com a espada presa ele perde vida", Math.abs(before - bossHealth() - 20) < 0.5F, before + " para " + bossHealth());

		// vaivém
		stage(Vec3.ZERO, new Vec3(0, 0, 9));
		perform(1);
		until(boss -> boss.animTime(0) >= 20, 60);
		photo("c04-vaivem-armado");
		until(boss -> boss.animTime(0) >= 27, 60);
		photo("c05-vaivem-baixo");
		until(boss -> boss.animTime(0) >= 36, 60);
		check("parado, a passada baixa pega", Math.abs(lost() - SoldierEntity.LOW_DAMAGE * 0.4F) < 0.5F, "perdeu " + lost());
		server.runCommand("gamemode creative @p");
		tp(HOME.x, HOME.y, HOME.z + 9, 180, -8);
		until(boss -> boss.animTime(0) >= 46, 60);
		photo("c06-vaivem-alto");
		server.runCommand("gamemode survival @p");
		stage(Vec3.ZERO, new Vec3(0, 0, 9));
		perform(1);

		for (int i = 0; i < 100; i++) {
			float t = ask(boss -> boss.animTime(0));

			if (t >= 21 && t < 33) {
				tp(HOME.x, HOME.y + 1, HOME.z + 9, 180, 0);
			} else if (t >= 34 && t < 60) {
				context.getInput().holdKey(options -> options.keyShift);
			} else if (t >= 62) {
				context.getInput().releaseKey(options -> options.keyShift);
				tp(HOME.x + 7, HOME.y, HOME.z + 9, 180, 0);
			}

			context.waitTicks(1);
		}

		check("pular a primeira, agachar na segunda e sair da terceira salva", lost() == 0, "perdeu " + lost());

		// carga
		stage(new Vec3(-8, 0, -12), new Vec3(4, 0, 10));
		look(new Vec3(16, 10, 2), new Vec3(-2, 4, 2));
		perform(2);
		until(boss -> boss.animTime(0) >= 24, 60);
		photo("c07-carga-armada");
		until(boss -> boss.animTime(0) >= 48, 60);
		photo("c08-carga-correndo");
		until(boss -> boss.animTime(0) >= 66, 60);
		check("a carga atropela quem fica parado", lost() > 4, "perdeu " + lost());
		restore();
		until(boss -> boss.animTime(0) >= 84, 60);
		photo("c09-vira-e-bate");
		context.waitTicks(4);
		check("e ele vira e bate de novo", lost() > 4, "perdeu " + lost());

		// corda solta
		stage(new Vec3(0, 0, -6), new Vec3(0, 0, 6));
		look(new Vec3(-17, 9, 10), new Vec3(0, 4, 0));
		perform(3);
		until(boss -> boss.animTime(0) >= 24, 60);
		photo("c10-corda-solta");
		until(boss -> boss.animTime(0) >= 50, 60);
		photo("c11-giro-a");
		until(boss -> boss.animTime(0) >= 72, 60);
		photo("c12-giro-b");
		check("os giros pegam quem não pula", lost() > 4, "perdeu " + lost());
		server.runCommand("gamemode creative @p");
		until(boss -> boss.animTime(0) >= 108, 60);
		photo("c13-anel");
		context.waitTicks(8);
		photo("c14-anel-correndo");
		server.runCommand("gamemode survival @p");
		int passes = server.computeOnServer(s -> {
			int count = 0;

			for (int t = SoldierAnim.SPIN_FROM; t <= SoldierAnim.SPIN_TO; t++) {
				count += com.steelandblood.entity.SoldierBlade.crosses(SoldierAnim.SPIN, t, 0, 0) ? 1 : 0;
			}

			return count;
		});
		check("quatro voltas", passes >= 3 && passes <= 5, passes + " passadas");
		FilmCamera.at = null;
	}

	private void burst() {
		stage(new Vec3(0, 0, -2), new Vec3(0, 0, 8));
		tough(5);
		hitBoss(5000);
		context.waitTicks(3);
		float top = ask(boss -> boss.getMaxHealth());
		check("o gigante para na metade da vida", Math.abs(bossHealth() - top / 2) < 1 && anim() == SoldierAnim.BREAK, "vida " + bossHealth() + " de " + top);
		check("cena do peito", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		int now = 0;

		for (int at : new int[] { 10, 34, 50, 60, 72, 80, 90, 98, 112 }) {
			until(boss -> boss.anim() != SoldierAnim.BREAK || boss.animTime(0) >= at, 160);
			photo(String.format(Locale.ROOT, "d%02d-peito-%03d", 1 + now++, at));
		}

		check("sai o soldadinho", until(boss -> boss.isSmall(), 30), "fase");
		server.runOnServer(s -> boss(s).setPassive(true));
		context.waitTicks(4);
		float high = ask(boss -> boss.getBbHeight());
		check("do tamanho do jogador", high > 1.7 && high < 2.3, "altura " + high);
		photo("d20-soldadinho");
	}

	private void small() {
		SoldierAnim[] combos = { SoldierAnim.COMBO_A, SoldierAnim.COMBO_B, SoldierAnim.COMBO_C };
		int[][] shots = { { 8, 16, 23, 31, 42 }, { 6, 20, 40, 45 }, { 8, 21, 30, 38 } };

		for (int i = 0; i < 3; i++) {
			SoldierAnim combo = combos[i];
			stage(new Vec3(0, 0, -3), new Vec3(0, 0, 3));
			tough(4);
			look(new Vec3(-7, 2.6, 3), new Vec3(0, 1, 1));
			perform(10 + i);

			for (int at : shots[i]) {
				until(boss -> boss.anim() != combo || boss.animTime(0) >= at, 60);
				photo(String.format(Locale.ROOT, "e%d%02d-%s", i + 1, at, combo.file));
			}

			until(boss -> boss.anim() != combo, 60);
			check("sequência " + (i + 1) + ": vários golpes seguidos", lost() > 0.2 * 2.4 * SoldierEntity.CUT_DAMAGE, "perdeu " + lost());
		}

		// defesa e pausa
		stage(new Vec3(0, 0, -3), new Vec3(0, 0, 3));
		perform(10);
		context.waitTicks(3);
		float before = bossHealth();
		hitBoss(20);
		check("no meio da sequência o sabre apara quase tudo", Math.abs(before - bossHealth() - 20 * SoldierEntity.PARRY) < 0.5F, "perdeu " + (before - bossHealth()));
		until(SoldierAnim.GUARD, 80);
		perform(13);
		context.waitTicks(8);
		photo("e50-brecha");
		before = bossHealth();
		hitBoss(20);
		check("na pausa o golpe entra inteiro", Math.abs(before - bossHealth() - 20) < 0.5F, "perdeu " + (before - bossHealth()));
		FilmCamera.at = null;

		// caixinha de música
		stage(new Vec3(0, 0, -2), new Vec3(0, 0, 3));
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MUSIC_BOX)));
		context.waitTicks(4);
		perform(11);
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(4);
		check("a caixinha faz o soldadinho parar", anim() == SoldierAnim.LISTEN, "" + anim());
		look(new Vec3(-4.5, 2.4, 4), new Vec3(0, 1.1, 0));
		context.waitTicks(36);
		Vec3 at = ask(boss -> boss.position());
		photo("e51-caixinha");
		before = bossHealth();
		hitBoss(20);
		check("parado, ele apanha inteiro e não acorda", Math.abs(before - bossHealth() - 20) < 0.5F && anim() == SoldierAnim.LISTEN, "" + anim());
		context.waitTicks(56);
		check("fica parado por 5 segundos", anim() == SoldierAnim.LISTEN && ask(boss -> boss.position()).distanceTo(at) < 0.1, "" + anim());
		context.waitTicks(8);
		check("e depois volta", anim() != SoldierAnim.LISTEN, "" + anim());
		FilmCamera.at = null;
		server.runOnServer(s -> player(s).getInventory().clearContent());
	}

	/** A luta inteira, sem ninguém mandar: o jogador fica no pátio e bate sempre que dá. */
	private void fight() {
		server.runOnServer(s -> {
			boss(s).skipTo(1);
			boss(s).setPassive(false);
		});
		tp(HOME.x, HOME.y, HOME.z + 8, 180, 0);
		restore();
		tough(5);
		java.util.Set<SoldierAnim> seen = java.util.EnumSet.noneOf(SoldierAnim.class);
		int ticks = 0, open = 0, little = 0;
		double widest = 0;
		double deepest = 99;

		while (ticks < 6000 && bossHealth() > 40) {
			context.waitTicks(4);
			ticks += 4;
			seen.add(anim());
			widest = Math.max(widest, ask(boss -> boss.position().subtract(HOME).horizontalDistance()));

			if (ask(boss -> boss.isSmall() && !boss.anim().isScene())) {
				little += 4;
				open += ask(boss -> boss.isOpen()) ? 4 : 0;
				deepest = Math.min(deepest, ask(boss -> boss.position().subtract(boss.husk()).horizontalDistance()));
			}

			if (ticks % 16 == 0 && !anim().isScene()) {
				hitBoss(Math.min(14, bossHealth() - 30));
			}
		}

		check("a luta corre sozinha até o fim", bossHealth() <= 40, ticks + " ticks, soldadinho " + little + ", em pausa " + open);
		check("ele usa todos os golpes", seen.containsAll(List.of(SoldierAnim.STRIKE, SoldierAnim.SWEEP, SoldierAnim.CHARGE, SoldierAnim.SPIN,
				SoldierAnim.COMBO_A, SoldierAnim.COMBO_B, SoldierAnim.COMBO_C, SoldierAnim.BREATHE)), seen.toString());
		check("a pausa é de um quarto a metade do tempo", open > little * 0.22 && open < little * 0.55, open + " de " + little);
		check("nunca sai do pátio nem entra no corpo do gigante", widest < 23 && deepest > 4, "longe " + widest + ", perto do gigante " + deepest);
	}

	/** Quem morre ou sai recomeça direto com ele, com o portão aberto. */
	private void leave() {
		tp(411, 113, 130, 155, 0);
		context.waitTicks(130);
		check("se todos saem, ele volta a ser o gigante ajoelhado", ask(boss -> !boss.isSmall() && boss.anim() == SoldierAnim.SLEEP && boss.getHealth() == boss.getMaxHealth()),
				"" + anim());
		check("e o portão continua aberto", !isShut(), "portão");
		tp(HOME.x + 2, HOME.y, HOME.z + 12, 180, 0);
		context.waitTicks(8);
		check("da segunda vez não repete a cena", anim() != SoldierAnim.INTRO && !context.computeOnClient(c -> BossCutscene.active()), "" + anim());
	}

	private int experience() {
		return server.computeOnServer(s -> player(s).totalExperience + player(s).level().getEntitiesOfClass(ExperienceOrb.class,
				new AABB(ANCHOR).inflate(40)).stream().mapToInt(ExperienceOrb::getValue).sum());
	}

	private void zero() {
		server.runOnServer(s -> player(s).level().getEntitiesOfClass(ExperienceOrb.class, new AABB(ANCHOR).inflate(40)).forEach(ExperienceOrb::discard));
		server.runCommand("xp set @p 0 levels");
		server.runCommand("xp set @p 0 points");
		server.runOnServer(s -> player(s).totalExperience = 0);
	}

	private void ending() {
		zero();
		server.runOnServer(s -> boss(s).skipTo(2));
		stage(new Vec3(2, 0, 2), new Vec3(-2, 0, 7));
		tough(5);
		hitBoss(50000);
		context.waitTicks(4);
		check("a última batida não mata: cena do fim", context.computeOnClient(c -> BossCutscene.active()) && anim() == SoldierAnim.DEATH, "" + anim());
		int now = 0;

		for (int at : new int[] { 14, 40, 70, 100, 132, 150, 170 }) {
			until(boss -> boss.anim() != SoldierAnim.DEATH || boss.animTime(0) >= at, 200);
			photo(String.format(Locale.ROOT, "f%02d-fim-%03d", 1 + now++, at));
		}

		until(SoldierAnim.ATTENTION, 40);
		context.waitTicks(10);
		check("em sentido, ele espera a ordem do jogador", anim() == SoldierAnim.ATTENTION && !context.computeOnClient(c -> BossCutscene.active()), "" + anim());
		Vec3 him = ask(boss -> boss.position());
		tp(him.x, him.y, him.z + 2.4, 180, 10);
		context.waitTicks(10);
		photo("f10-espera-a-ordem");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(4);
		check("clicar nele dá a ordem", anim() == SoldierAnim.REST, "" + anim());

		for (int at : new int[] { 16, 44, 66, 90, 120, 140, 164 }) {
			until(boss -> boss.anim() != SoldierAnim.REST || boss.animTime(0) >= at, 200);
			photo(String.format(Locale.ROOT, "f%02d-descansa-%03d", 11 + now++ - 7, at));
		}

		until(SoldierAnim.RESTING, 40);
		context.waitTicks(20);
		tp(HOME.x, HOME.y, HOME.z - 5.5, 180, 0);
		context.waitTicks(100);
		photo("f19-descansando");
		check("ele fica lá, sentado junto do gigante", anim() == SoldierAnim.RESTING && ask(boss -> boss.isAlive()), "" + anim());
		check("36.000 de experiência na primeira vez", experience() == SoldierEntity.FIRST_XP, "xp " + experience());
		check("caem o coração e a corneta", count(ModItems.SOLDIER_HEART) == 1 && count(ModItems.SOLDIER_BUGLE) == 1, count(ModItems.SOLDIER_HEART) + " e "
				+ count(ModItems.SOLDIER_BUGLE));
		check("o mapa marca a vitória", SoldierYard.isCalm(), "mapa");
		hitBoss(50);
		check("descansando, ninguém machuca ele", bossHealth() > 0 && anim() == SoldierAnim.RESTING, "vida " + bossHealth());
	}

	private int count(Item item) {
		return server.computeOnServer(s -> {
			int total = 0;

			for (ItemEntity entity : player(s).level().getEntitiesOfClass(ItemEntity.class, new AABB(ANCHOR).inflate(40))) {
				total += entity.getItem().is(item) ? entity.getItem().getCount() : 0;
			}

			for (int i = 0; i < player(s).getInventory().getContainerSize(); i++) {
				ItemStack stack = player(s).getInventory().getItem(i);
				total += stack.is(item) ? stack.getCount() : 0;
			}

			return total;
		});
	}

	private void items() {
		tp(411, 113, 130, 155, 0);
		server.runCommand("effect clear @p");
		server.runOnServer(s -> {
			player(s).getInventory().clearContent();
			player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SOLDIER_BUGLE));
		});
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(4);
		photo("g01-corneta");
		check("a corneta dá força e velocidade", server.computeOnServer(s -> player(s).hasEffect(net.minecraft.world.effect.MobEffects.STRENGTH)
				&& player(s).hasEffect(net.minecraft.world.effect.MobEffects.SPEED) && player(s).getCooldowns().isOnCooldown(player(s).getMainHandItem())), "efeitos");
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.KINGDOM_MAP)));
		context.waitTicks(16);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(16);
		photo("g02-mapa-do-reino");
		context.runOnClient(c -> c.gui.setScreen(null));
		server.runCommand("effect clear @p");
	}

	private void recall() {
		BlockPos at = BossDrawings.place(BossDrawingBlock.Boss.SOLDADO);
		server.runOnServer(s -> player(s).getInventory().clearContent());
		tp(at.getX() + 0.5, at.getY(), at.getZ() + 2.3, 180, 14);
		context.waitTicks(90);
		var state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		check("o desenho dele está na porta, cheio", state.is(ModBlocks.BOSS_DRAWING) && state.getValue(BossDrawingBlock.FULL), state.toString());
		photo("h01-desenho");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		check("tocar no desenho chama o Soldado", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.SOLDIER, b -> true).size()) == 1
				&& anim() == SoldierAnim.SLEEP, "" + anim());
		check("e ele volta a contar como vivo no mapa", !SoldierYard.isCalm(), "mapa");
		tough(5);
		server.runOnServer(s -> {
			boss(s).skipTo(2);
			boss(s).setPassive(true);
		});
		tp(HOME.x, HOME.y, HOME.z + 4, 180, 0);
		context.waitTicks(20);
		zero();
		hitBoss(50000);
		until(SoldierAnim.ATTENTION, 260);
		server.runOnServer(s -> boss(s).dismiss(player(s).level()));
		until(SoldierAnim.RESTING, 260);
		context.waitTicks(20);
		tp(HOME.x, HOME.y, HOME.z - 5.5, 180, 0);
		context.waitTicks(80);
		check("1.500 de experiência nas outras vezes", experience() == SoldierEntity.NEXT_XP, "xp " + experience());
		check("só um Soldado no pátio", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.SOLDIER, b -> true).size()) == 1, "chefe");
		outside(false);
	}
}
