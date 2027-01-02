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
import com.steelandblood.entity.BallerinaAnim;
import com.steelandblood.entity.BallerinaEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;
import com.steelandblood.item.MusicBoxItem;
import com.steelandblood.world.BossDrawings;
import com.steelandblood.world.MapPatch;
import com.steelandblood.world.MirrorLake;

/** Lago Espelhado: a Bailarina de Gelo inteira, das danças ao escuro, a escada, os itens e o desenho na porta. */
public class BailarinaClientTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(458, 69, 146);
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
			lake();
			intro();
			dance();
			duet();
			darkness();
			fight();
			death();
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

	private static BallerinaEntity boss(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.BALLERINA, boss -> !boss.isTwin()).get(0);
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
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private float bossHealth() {
		return server.computeOnServer(s -> boss(s).getHealth());
	}

	private BallerinaAnim anim() {
		return server.computeOnServer(s -> boss(s).anim());
	}

	private <T> T ask(java.util.function.Function<BallerinaEntity, T> what) {
		return server.computeOnServer(s -> what.apply(boss(s)));
	}

	private boolean until(Predicate<BallerinaEntity> wanted, int most) {
		for (int i = 0; i < most; i++) {
			if (server.computeOnServer(s -> wanted.test(boss(s)))) {
				return true;
			}

			roll(1);
		}

		return false;
	}

	private boolean until(BallerinaAnim anim, int most) {
		return until(boss -> boss.anim() == anim, most);
	}

	/** Ela parada num ponto, o jogador em outro, os dois contados a partir do meio do lago. */
	private void stage(Vec3 dancer, Vec3 me) {
		server.runOnServer(s -> {
			boss(s).setPassive(true);
			boss(s).place(HOME.add(dancer));
		});
		float yaw = (float) Math.toDegrees(Math.atan2(-(dancer.x - me.x), dancer.z - me.z));
		tp(HOME.x + me.x, HOME.y, HOME.z + me.z, yaw, -8);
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

	private void lake() {
		tp(HOME.x + 30, 104, HOME.z + 42, 145, 32);
		context.waitTicks(260);
		photo("a01-lago");
		oldWorld();
		tp(HOME.x - 34, 82, HOME.z + 30, -130, 16);
		context.waitTicks(60);
		photo("a02-entrada");
		tp(HOME.x - 2, 72.5, HOME.z + 11, 170, 30);
		context.waitTicks(60);
		photo("a03-debaixo-do-gelo");
		check("ela dorme debaixo do gelo", anim() == BallerinaAnim.SLEEP, "" + anim());
		check("o gelo do lago não escorrega e deixa ver", server.computeOnServer(s -> player(s).level().getBlockState(ANCHOR.below()).is(ModBlocks.LAKE_ICE)
				&& ModBlocks.LAKE_ICE.getFriction() < 0.7F), "gelo");
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(player(s).level())
				.withSuppressedOutput(), "summon minecraft:zombie 462 69 150"));
		context.waitTicks(4);
		check("nenhum mob nasce no lago", server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Mob.class, new AABB(ANCHOR).inflate(20),
				m -> !(m instanceof BallerinaEntity)).size()) == 0, "mobs");
	}

	/** Um mundo de antes do lago ganha o lago quando alguém chega perto. */
	private void oldWorld() {
		server.runOnServer(s -> {
			boss(s).discard();

			for (BlockPos pos : BlockPos.betweenClosed(ANCHOR.offset(-6, -1, -6), ANCHOR.offset(6, -1, 6))) {
				player(s).level().setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
			}

			MapPatch.forget(player(s).level());
		});
		int left = 1;

		for (int i = 0; i < 60 && left > 0; i++) {
			context.waitTicks(20);
			left = server.computeOnServer(s -> MapPatch.pending(player(s).level()));
		}

		context.waitTicks(60);
		int count = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.BALLERINA, b -> true).size());
		check("mundo antigo ganha o lago e a Bailarina", left == 0 && count == 1
				&& server.computeOnServer(s -> player(s).level().getBlockState(ANCHOR.below()).is(ModBlocks.LAKE_ICE)), left + " pendentes, " + count);
	}

	private void intro() {
		server.runCommand("gamemode survival @p");
		tp(HOME.x, HOME.y, HOME.z + 15, 180, 20);
		context.waitTicks(30);
		photo("b01-reflexo-de-perto");
		tp(HOME.x, HOME.y, HOME.z + 9, 180, 10);
		context.waitTicks(6);
		check("cena de entrada", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		int now = 0;

		for (int at : new int[] { 20, 46, 54, 66, 90, 112, 140, 168, 180, 205, 226 }) {
			int t = at;
			until(boss -> boss.anim() != BallerinaAnim.INTRO || boss.animTime(0) >= t, 240);
			photo(String.format(Locale.ROOT, "b%02d-cena-%03d", 2 + now++, at));
		}

		until(boss -> boss.anim() != BallerinaAnim.INTRO, 60);
		server.runOnServer(s -> boss(s).setPassive(true));
		context.waitTicks(4);
		check("a cena termina", !context.computeOnClient(c -> BossCutscene.active()), "câmera");
		photo("b20-luta-comeca");
	}

	private void dance() {
		// risco: quem fica em cima do risco apanha da passada e das lascas
		stage(new Vec3(-16, 0, 0), new Vec3(4, 0, 0));
		look(new Vec3(-2, 7, 17), new Vec3(-2, 1, 0));
		perform(0);
		context.waitTicks(9);
		photo("c01-risco-aviso");
		until(boss -> boss.anim() == BallerinaAnim.GLIDE && boss.animTime(0) > 9, 40);
		photo("c02-risco-passada");
		until(boss -> boss.anim() == BallerinaAnim.TURN, 60);
		check("a passada machuca", Math.abs(20 - health() - BallerinaEntity.GLIDE_DAMAGE) < 0.4F, "perdeu " + (20 - health()));
		server.runCommand("gamemode creative @p");
		context.waitTicks(18);
		photo("c03-risco-estoura");
		server.runCommand("gamemode survival @p");
		stage(new Vec3(-16, 0, 0), new Vec3(4, 0, 0));
		perform(0);
		context.waitTicks(3);
		tp(HOME.x + 4, HOME.y, HOME.z + 9, 180, 0);
		until(boss -> boss.anim() == BallerinaAnim.GLIDE, 30);
		until(boss -> boss.anim() == BallerinaAnim.TURN, 60);
		check("quem sai do risco não apanha", health() == 20, "vida " + health());

		// pião: dentro da falha nada acontece
		stage(Vec3.ZERO, new Vec3(0, 0, 9));
		look(new Vec3(0, 17, 21), new Vec3(0, 1, 1));
		server.runCommand("effect give @p minecraft:resistance infinite 2 true");
		perform(1);
		until(boss -> boss.anim() == BallerinaAnim.SPIN && boss.animTime(0) >= 26, 60);
		photo("c04-piao-a");
		until(boss -> boss.animTime(0) >= 52, 40);
		photo("c05-piao-b");
		context.waitTicks(40);
		check("parado, a falha passa e as lascas pegam", health() < 20, "vida " + health());
		stage(Vec3.ZERO, new Vec3(0, 0, 6));
		perform(1);

		for (int i = 0; i < 92; i++) {
			float gap = ask(boss -> boss.anim() == BallerinaAnim.SPIN ? boss.gapNow(Math.max(20, boss.animTime(0)) - 5) : 0F);
			tp(HOME.x + Math.sin(Math.toRadians(gap)) * 6, HOME.y, HOME.z + Math.cos(Math.toRadians(gap)) * 6, 180 - gap, 0);
			context.waitTicks(1);
		}

		check("correndo junto com a falha ninguém apanha", health() == 20, "vida " + health());

		// salto: a queda é o golpe mais forte; longe, dá para pular a onda
		stage(new Vec3(-12, 0, 0), new Vec3(3, 0, 0));
		look(new Vec3(-3, 5, 18), new Vec3(-3, 2.5, 0));
		perform(2);
		until(boss -> boss.anim() == BallerinaAnim.LEAP && boss.animTime(0) >= 18, 40);
		photo("c06-salto");
		server.runCommand("effect give @p minecraft:resistance infinite 2 true");
		until(boss -> boss.animTime(0) >= 31, 40);
		float lost = 20 - health();
		check("a queda em cima do jogador é o golpe mais forte", Math.abs(lost - BallerinaEntity.LEAP_DAMAGE * 0.4F) < 0.5F, "perdeu " + lost);
		context.waitTicks(4);
		photo("c07-salto-onda");
		check("depois dos saltos ela fica presa", until(BallerinaAnim.STUCK, 60), "" + anim());
		context.waitTicks(16);
		photo("c08-brecha");
		FilmCamera.at = null;
		float before = bossHealth();
		hitBoss(20);
		check("na brecha ela perde vida", bossHealth() < before, before + " para " + bossHealth());

		// investida
		stage(new Vec3(-8, 0, 0), new Vec3(0, 0, 0));
		look(new Vec3(-4, 3.4, 11), new Vec3(-3.5, 2.6, 0));
		perform(5);
		until(boss -> boss.anim() == BallerinaAnim.LUNGE && boss.animTime(0) >= 15, 40);
		photo("c09-investida-a");
		until(boss -> boss.animTime(0) >= 24, 40);
		photo("c10-investida-b");
		context.waitTicks(4);
		check("a investida machuca", Math.abs(20 - health() - BallerinaEntity.LUNGE_DAMAGE) < 0.4F, "perdeu " + (20 - health()));
		check("acertou: ela agradece a plateia", until(BallerinaAnim.TAUNT, 30), "" + anim());
		context.waitTicks(14);
		photo("c11-reverencia");
		FilmCamera.at = null;
	}

	private void duet() {
		server.runOnServer(s -> boss(s).skipTo(player(s).level(), 1));
		stage(new Vec3(0, 0, -3), new Vec3(0, 0, 12));
		float top = ask(boss -> boss.getMaxHealth());
		hitBoss(5000);
		check("a primeira fase para em dois terços da vida", Math.abs(bossHealth() - top * 2 / 3) < 1 && ask(boss -> boss.phase()) == 2, "vida " + bossHealth());
		look(new Vec3(0, 4.5, 15), new Vec3(0, 2, 0));
		check("ela toca o gelo", until(BallerinaAnim.MERGE, 120), "" + anim());
		until(boss -> boss.animTime(0) >= 40, 60);
		photo("d01-toca-o-gelo");
		until(boss -> boss.animTime(0) >= 76, 60);
		photo("d02-reflexo-sai");
		check("o reflexo é outra bailarina", ask(boss -> boss.twin() != null), "reflexo");
		until(BallerinaAnim.SWEEP, 60);
		float meet = 14;
		until(boss -> boss.twin() != null && boss.position().distanceTo(boss.twin().position()) < 9, 60);
		photo("d03-cruzam");
		until(BallerinaAnim.TURN, 60);
		check("de pé, a cruzada machuca", Math.abs(20 - health() - BallerinaEntity.SWEEP_DAMAGE) < 0.4F, "perdeu " + (20 - health()));
		restore();
		context.getInput().holdKey(options -> options.keyShift);
		until(BallerinaAnim.SWEEP, 60);
		until(boss -> boss.anim() != BallerinaAnim.SWEEP, 80);
		context.getInput().releaseKey(options -> options.keyShift);
		check("agachado, as lâminas passam por cima", health() == 20, "vida " + health());
		server.runCommand("gamemode creative @p");
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		check("as duas param lado a lado", until(BallerinaAnim.WATCH, 400), "" + anim());
		Vec3 a = ask(boss -> boss.position()), b = ask(boss -> boss.twin().position());
		Vec3 middle = a.lerp(b, 0.5);
		Vec3 across = b.subtract(a).cross(new Vec3(0, 1, 0)).normalize();
		double wide = Math.max(7, a.distanceTo(b) * 0.85);
		FilmCamera.look(middle.add(across.scale(wide)).add(0, 4.4, 0), middle.add(0, 1.2, 0));
		context.waitTicks(16);
		photo("d04-qual-e-a-verdadeira");
		float before = bossHealth();
		hitBoss(10);
		context.waitTicks(3);
		photo("d05-acertou-a-verdadeira");
		check("acertar a verdadeira quebra o reflexo", ask(boss -> boss.twin() == null) && bossHealth() < before, "vida " + bossHealth());
		check("e ela fica presa", until(BallerinaAnim.STUCK, 40), "" + anim());

		// agora a falsa
		server.runOnServer(s -> boss(s).skipTo(player(s).level(), 2));
		server.runCommand("effect clear @p");
		stage(new Vec3(4, 0, 0), new Vec3(0, 0, 14));
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		perform(3);
		check("o dueto recomeça", until(BallerinaAnim.WATCH, 600), "" + anim());
		restore();
		context.waitTicks(14);
		before = bossHealth();
		server.runOnServer(s -> boss(s).twin().hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 10));
		context.waitTicks(3);
		int frozen = server.computeOnServer(s -> player(s).getTicksFrozen());
		check("bater na falsa congela e machuca", health() < 20 && frozen > 100 && bossHealth() == before, "vida " + health() + ", gelo " + frozen);
		FilmCamera.at = null;
		photo("d06-era-o-reflexo");
	}

	private void darkness() {
		server.runOnServer(s -> boss(s).skipTo(player(s).level(), 2));
		stage(Vec3.ZERO, new Vec3(0, 0, 8));
		hitBoss(5000);
		check("a segunda fase para em um terço da vida", ask(boss -> boss.phase()) == 3 && Math.abs(bossHealth() - ask(boss -> boss.getMaxHealth()) / 3) < 1,
				"vida " + bossHealth());
		look(new Vec3(8, 6, 17), new Vec3(0, 1.5, 2));
		check("a luz se apaga", until(boss -> boss.isDark(), 120), "escuro");
		context.waitTicks(16);
		photo("e01-holofote");
		FilmCamera.at = null;
		server.runOnServer(s -> boss(s).setPassive(true));
		Vec3 light = ask(boss -> boss.light());
		tp(light.x, light.y, light.z, 180, 0);
		restore();
		context.waitTicks(60);
		check("na luz ninguém congela", health() == 20 && server.computeOnServer(s -> player(s).getTicksFrozen()) == 0, "vida " + health());
		photo("e02-de-dentro-da-luz");
		tp(light.x, light.y, light.z + 8, 180, 0);
		context.waitTicks(60);
		photo("e03-fora-da-luz");
		context.waitTicks(50);
		check("fora dela o frio machuca", health() < 20, "vida " + health());
		tp(light.x, light.y, light.z, 180, 0);
		restore();
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		server.runOnServer(s -> {
			boss(s).setPassive(false);
			boss(s).place(HOME.add(-15, 0, -8));
		});
		until(BallerinaAnim.GLIDE, 200);
		context.waitTicks(4);
		photo("e04-vem-do-escuro");
		look(new Vec3(6, 8, 19), new Vec3(0, 1, 0));
		until(BallerinaAnim.LUNGE, 600);
		context.waitTicks(22);
		photo("e05-investida-no-escuro");
		FilmCamera.at = null;
		server.runOnServer(s -> boss(s).setPassive(true));
		context.waitTicks(40);
	}

	/** A luta inteira, sem ninguém mandar: o jogador fica no gelo e bate sempre que dá. */
	private void fight() {
		server.runOnServer(s -> {
			boss(s).skipTo(player(s).level(), 1);
			boss(s).setPassive(false);
		});
		tp(HOME.x, HOME.y, HOME.z + 6, 180, 0);
		restore();
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		java.util.Set<BallerinaAnim> seen = java.util.EnumSet.noneOf(BallerinaAnim.class);
		int ticks = 0;
		int[] phase = { 0, 0, 0, 0 };
		double widest = 0;
		double closest = 99;

		while (ticks < 4000 && bossHealth() > 30) {
			context.waitTicks(5);
			ticks += 5;
			seen.add(anim());
			phase[ask(BallerinaEntity::phase)] += 5;
			widest = Math.max(widest, ask(boss -> boss.position().distanceTo(HOME)));

			if (anim() == BallerinaAnim.WATCH) {
				closest = Math.min(closest, ask(boss -> boss.twin() == null ? 99 : boss.position().distanceTo(boss.twin().position())));
			}

			if (ticks % 20 == 0) {
				hitBoss(Math.min(14, bossHealth() - 20));
			}
		}

		check("a luta corre sozinha até o fim", bossHealth() <= 30, ticks + " ticks, fases " + phase[1] + " " + phase[2] + " " + phase[3]);
		check("ela usa todos os números", seen.containsAll(List.of(BallerinaAnim.GLIDE, BallerinaAnim.TURN, BallerinaAnim.LUNGE, BallerinaAnim.SPIN,
				BallerinaAnim.LEAP, BallerinaAnim.STUCK, BallerinaAnim.MERGE, BallerinaAnim.SWEEP, BallerinaAnim.LIGHTS_OUT)), seen.toString());
		check("nunca sai do gelo", widest < 23, "longe " + widest);
		log("parada das duas: distância menor " + closest);
	}

	private void death() {
		server.runOnServer(s -> player(s).level().getEntitiesOfClass(ExperienceOrb.class, new AABB(ANCHOR).inflate(40)).forEach(ExperienceOrb::discard));
		server.runCommand("xp set @p 0 levels");
		server.runCommand("xp set @p 0 points");
		stage(new Vec3(5, 0, 3), new Vec3(-4, 0, 12));
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		hitBoss(5000);
		context.waitTicks(4);
		check("cena da morte", context.computeOnClient(c -> BossCutscene.active()) && anim() == BallerinaAnim.DEATH, "câmera");
		int now = 0;

		for (int at : new int[] { 20, 60, 96, 120, 145, 165, 200, 225, 258, 275, 300, 325, 345 }) {
			int t = at;
			until(boss -> boss.animTime(0) >= t, 200);
			photo(String.format(Locale.ROOT, "f%02d-morte-%03d", 1 + now++, at));
		}

		context.waitTicks(30);
		check("ela some no fim", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.BALLERINA, b -> true).size()) == 0, "chefe");
		check("a escada subiu", server.computeOnServer(s -> MirrorLake.stair().stream().flatMap(List::stream)
				.allMatch(pos -> player(s).level().getBlockState(pos).is(ModBlocks.ICE_STEP))), MirrorLake.stair().size() + " degraus");
		check("nenhuma luz ficou para trás", server.computeOnServer(s -> {
			for (BlockPos pos : BlockPos.betweenClosed(ANCHOR.offset(-22, 0, -22), ANCHOR.offset(22, 3, 22))) {
				if (player(s).level().getBlockState(pos).is(Blocks.LIGHT)) {
					return false;
				}
			}

			return true;
		}), "luz");
		tp(HOME.x, HOME.y, HOME.z, 140, -20);
		context.waitTicks(120);
		int xp = server.computeOnServer(s -> player(s).totalExperience + player(s).level().getEntitiesOfClass(ExperienceOrb.class,
				new AABB(ANCHOR).inflate(40)).stream().mapToInt(ExperienceOrb::getValue).sum());
		check("24.000 de experiência na primeira vez", xp == BallerinaEntity.FIRST_XP, "xp " + xp);
		check("caem a chave e a caixinha", count(ModItems.WIND_UP_KEY) == 1 && count(ModItems.MUSIC_BOX) == 1, count(ModItems.WIND_UP_KEY) + " e "
				+ count(ModItems.MUSIC_BOX));
		check("o mapa marca a vitória", MirrorLake.isCalm(), "mapa");
		server.runCommand("gamemode spectator @p");
		tp(HOME.x + 14, 84, HOME.z + 26, 158, 4);
		context.waitTicks(60);
		photo("f20-escada");

		// a escada leva até lá em cima andando
		server.runCommand("gamemode survival @p");
		List<List<BlockPos>> rows = MirrorLake.stair();
		int fine = 0;

		for (int i = 0; i < rows.size(); i += 6) {
			BlockPos pos = rows.get(i).get(rows.get(i).size() - 1);
			tp(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 90, 0);
			context.waitTicks(4);
			fine += server.computeOnServer(s -> player(s).onGround()) ? 1 : 0;
		}

		check("dá para pisar na escada inteira", fine == (rows.size() + 5) / 6, fine + " pontos");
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
		tp(400.5, 113, 124.5, 0, 10);
		context.waitTicks(80);
		server.runCommand("effect clear @p");
		restore();
		server.runOnServer(s -> {
			player(s).getInventory().clearContent();
			player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.MUSIC_BOX));
			player(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.WIND_UP_KEY));
		});
		server.runCommand("execute at @p run summon minecraft:husk ~ ~ ~4");
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(6);
		photo("g01-caixinha");
		Predicate<MinecraftServer> held = s -> player(s).level().getEntitiesOfClass(Mob.class, player(s).getBoundingBox().inflate(12),
				mob -> mob.getType() == net.minecraft.world.entity.EntityTypes.HUSK && MusicBoxItem.isHeld(mob) && mob.isNoAi()).size() == 1;
		check("a caixinha segura o monstro", server.computeOnServer(held::test), "parado");
		check("e recarrega em 15 segundos", server.computeOnServer(s -> player(s).getCooldowns().isOnCooldown(player(s).getMainHandItem()))
				&& MusicBoxItem.COOLDOWN_TICKS == 300, "recarga");
		context.waitTicks(100);
		check("depois de 5 segundos ele volta a andar", !server.computeOnServer(held::test), "solto");
		server.runCommand("kill @e[type=minecraft:husk]");
	}

	private void recall() {
		BlockPos at = BossDrawings.place(BossDrawingBlock.Boss.BAILARINA);
		server.runOnServer(s -> player(s).getInventory().clearContent());
		tp(at.getX() - 1.5, at.getY(), at.getZ() + 0.5, -90, 14);
		context.waitTicks(90);
		var state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		check("o desenho dela está na porta, cheio", state.is(ModBlocks.BOSS_DRAWING) && state.getValue(BossDrawingBlock.FULL), state.toString());
		photo("h01-desenho");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		check("tocar no desenho chama a Bailarina", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.BALLERINA, b -> true).size()) == 1,
				"chefe");
		check("e ela volta a contar como viva no mapa", !MirrorLake.isCalm(), "mapa");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(HOME.x, HOME.y, HOME.z + 8, 180, 0);
		until(boss -> boss.anim() == BallerinaAnim.IDLE, 300);
		server.runOnServer(s -> {
			boss(s).skipTo(player(s).level(), 3);
			boss(s).setPassive(true);
			player(s).giveExperiencePoints(-player(s).totalExperience);
		});
		server.runCommand("xp set @p 0 levels");
		server.runCommand("xp set @p 0 points");
		server.runOnServer(s -> player(s).totalExperience = 0);
		hitBoss(5000);
		context.waitTicks(400);
		tp(HOME.x, HOME.y, HOME.z, 140, -20);
		context.waitTicks(80);
		int xp = server.computeOnServer(s -> player(s).totalExperience + player(s).level().getEntitiesOfClass(ExperienceOrb.class,
				new AABB(ANCHOR).inflate(40)).stream().mapToInt(ExperienceOrb::getValue).sum());
		check("1.000 de experiência nas outras vezes", xp == BallerinaEntity.NEXT_XP, "xp " + xp);
		outside(false);
	}
}
