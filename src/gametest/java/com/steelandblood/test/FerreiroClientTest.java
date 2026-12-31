package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.block.ModBlocks;
import com.steelandblood.client.BossCutscene;
import com.steelandblood.client.BossMusic;
import com.steelandblood.client.MeiCall;
import com.steelandblood.entity.BossAnim;
import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.ModEntities;

/** Abre um mundo, cria a forja, chama o Ferreiro e confere dano, ataques e recompensas. */
public class FerreiroClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	/** Ponto no chão na frente do chefe: centro da arena de teste. */
	private Vec3 home;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		log("inicio");
		context.runOnClient(client -> {
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			log("mundo criado");
			context.waitTicks(40);
			server.runCommand("execute as @p at @s run sab forja");
			context.waitTicks(60);
			server.runCommand("execute as @p at @s run sab ferreiro");
			server.runCommand("gamemode survival @p");
			server.runOnServer(s -> {
				boss(s).setPassive(true);
				home = Vec3.atBottomCenterOf(boss(s).anchor());
			});
			context.waitTicks(20);

			log("forja e chefe prontos");
			double length = context.computeOnClient(client -> BossMusic.checkSong(false));
			check("música abre e os laços não param", length > 159 && length < 161, "duração " + length);
			hitbox();
			log("hitbox ok");
			song("música da fase 1", 1);
			attacks();
			log("ataques ok");
			embers();
			charges();
			log("brasas e investidas ok");
			phaseTwoAndDeath();
			log("morte ok");
			introduction();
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

	private static FerreiroEntity boss(MinecraftServer s) {
		ServerLevel level = player(s).level();
		return level.getEntities(ModEntities.FERREIRO, boss -> true).get(0);
	}

	private void song(String name, int expected) {
		int state = context.computeOnClient(client -> BossMusic.state());
		check(name, state == expected, "parte " + state);
	}

	private static boolean near(float a, float b) {
		return Math.abs(a - b) < 0.06F;
	}

	private float bossHealth() {
		return server.computeOnServer(s -> boss(s).getHealth());
	}

	/** Coloca o chefe num ponto conhecido, olhando para +z. */
	private void placeBoss() {
		server.runOnServer(s -> {
			FerreiroEntity boss = boss(s);
			boss.snapTo(home.x, home.y, home.z + 6, 0, 0);
			boss.setYBodyRot(0);
			boss.setYHeadRot(0);
		});
	}

	/** Põe o jogador a uma distância do chefe (à frente), mirando numa altura dele. */
	private void stand(double distance, double height) {
		// o olho fica a 1,62 do chão: calcula o ângulo para o centro do chefe
		double pitch = -Math.toDegrees(Math.atan2(height - 1.62, distance));
		server.runCommand("tp @p " + home.x + " " + home.y + " " + (home.z + 6 + distance) + " 180 " + (float) pitch);
	}

	private void restore() {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.removeAllEffects();
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(10); // sem regeneração durante a medida
		});
	}

	private float swing(double height) {
		placeBoss();
		stand(3.4, height);
		context.waitTicks(30);
		float before = bossHealth();
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(5);
		return before - bossHealth();
	}

	private void shot(String name, double height, int headshots) {
		// parado durante a medida: senão ele anda até o jogador antes do tiro
		server.runOnServer(s -> boss(s).setNoAi(true));
		placeBoss();
		stand(8, height);
		context.waitTicks(30);
		float before = bossHealth();
		int heads = server.computeOnServer(s -> boss(s).headshots());
		context.getInput().holdKey(options -> options.keyUse);
		context.waitTicks(25);
		context.getInput().releaseKey(options -> options.keyUse);
		context.waitTicks(10);
		float lost = before - bossHealth();
		int gained = server.computeOnServer(s -> boss(s).headshots()) - heads;
		check(name, lost > 0 && gained == headshots, "tirou " + lost + ", cabeça " + gained);
		server.runOnServer(s -> boss(s).setNoAi(false));
	}

	private void hitbox() {
		server.runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword");
		context.waitTicks(10);

		float torso = swing(1.5);
		check("espada no tronco tira vida", torso > 6.9F && torso < 7.1F, "tirou " + torso);
		float legs = swing(0.5);
		check("espada nas pernas tira vida", legs > 6.9F && legs < 7.1F, "tirou " + legs);
		float head = swing(2.75 * FerreiroEntity.SCALE);
		check("espada na cabeça tira x1,5", head > 10.4F && head < 10.6F, "tirou " + head);

		// tiros de arco de verdade, a 8 blocos (a mira da cabeça compensa a queda da flecha)
		server.runCommand("item replace entity @p weapon.mainhand with minecraft:bow");
		server.runCommand("give @p minecraft:arrow 16");
		shot("flecha no tronco", 1.4, 0);
		shot("flecha na cabeça conta como cabeça", 2.85 * FerreiroEntity.SCALE, 1);
		server.runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword");
		context.waitTicks(10);

		placeBoss();
		stand(5, 1.8);
		context.waitTicks(20);
		context.takeScreenshot("01-frente");
	}

	/** Manda um ataque e devolve quanto o jogador perdeu de vida. */
	private float attack(BossAnim anim, double distance, int ticks, String photo, int photoAt) {
		placeBoss();
		stand(distance, 1.8);
		context.waitTicks(30);
		restore();
		server.runOnServer(s -> boss(s).begin(anim, player(s)));

		if (photo != null) {
			context.waitTicks(photoAt);
			context.takeScreenshot(photo);
			context.waitTicks(ticks - photoAt);
		} else {
			context.waitTicks(ticks);
		}

		float lost = server.computeOnServer(s -> player(s).getMaxHealth() - player(s).getHealth());
		return lost;
	}

	private void attacks() {
		float kick = attack(BossAnim.KICK, 3.5, 18, "02-chute", 13);
		check("chute 2 corações", near(kick, FerreiroEntity.KICK_DAMAGE), "tirou " + kick);
		context.waitTicks(20);
		double pushed = server.computeOnServer(s -> player(s).getZ() - (home.z + 6 + 3.5));
		check("chute joga para trás", pushed > 1.0 && pushed < 4.0, "blocos " + pushed);
		context.waitTicks(30);

		float hammer = attack(BossAnim.HAMMER, 3.5, 22, "03-martelada", 14);
		boolean slow = server.computeOnServer(s -> player(s).hasEffect(MobEffects.SLOWNESS));
		check("martelada 3 corações e lentidão", near(hammer, FerreiroEntity.HAMMER_DAMAGE) && slow, "tirou " + hammer + " lentidão " + slow);
		context.waitTicks(40);

		float slam = attack(BossAnim.SLAM, 4.5, 24, "04-martelada-no-chao", 15);
		check("martelada no chão 3 corações", near(slam, FerreiroEntity.SLAM_DAMAGE), "tirou " + slam);
		context.waitTicks(40);

		float spin = attack(BossAnim.SPIN, 4.0, 55, "05-giro", 33);
		check("giro 7 corações uma vez", near(spin, FerreiroEntity.SPIN_DAMAGE), "tirou " + spin);
		context.waitTicks(40);

		placeBoss();
		stand(18, 2);
		context.waitTicks(30);
		restore();
		server.runOnServer(s -> boss(s).pull(player(s)));
		context.waitTicks(21);
		context.takeScreenshot("06-puxao");
		context.waitTicks(30);
		float pull = server.computeOnServer(s -> player(s).getMaxHealth() - player(s).getHealth());
		double near = server.computeOnServer(s -> (double) player(s).distanceTo(boss(s)));
		check("puxão 2 corações e traz até perto", near(pull, FerreiroEntity.PULL_DAMAGE) && near < 5 * FerreiroEntity.SCALE, "tirou " + pull + " ficou a " + near);
		context.waitTicks(40);
	}

	private void phaseTwoAndDeath() {
		boolean broke = server.computeOnServer(s -> {
			BlockPos floor = BlockPos.containing(home.x + 3, home.y - 1, home.z + 3);
			player(s).teleportTo(home.x + 3, home.y, home.z + 4.5);
			return player(s).gameMode.destroyBlock(floor);
		});
		check("não quebra bloco na área do chefe", !broke, "quebrou " + broke);

		server.runOnServer(s -> {
			restore(player(s));
			boss(s).setHealth(203);
		});
		float hit = swing(1.5);
		context.waitTicks(3);
		BossAnim anim = server.computeOnServer(s -> boss(s).anim());
		check("metade da vida começa o rugido", anim == BossAnim.ROAR, "animação " + anim + ", tirou " + hit);
		float during = swing(1.5);
		check("sem dano durante o rugido", during == 0, "tirou " + during);
		context.takeScreenshot("07-rugido");
		song("música pula para a fase 2 no rugido", 2);
		context.waitTicks(40);
		boolean chained = server.computeOnServer(s -> boss(s).isChained());
		check("corrente quebrada na fase 2", !chained, "acorrentado " + chained);

		server.runCommand("damage @e[type=sab:ferreiro_caido,limit=1] 5000");
		context.waitTicks(20);
		context.takeScreenshot("08-morte-caminhando");
		song("música vai para o final na morte", 3);
		boolean hurt = server.computeOnServer(s -> boss(s).hurtServer(player(s).level(),
				player(s).damageSources().playerAttack(player(s)), 10));
		check("invulnerável com vida zero", !hurt, "levou dano " + hurt);
		int waited = waitAnim(BossAnim.DEATH_END, 0, 260);
		double off = server.computeOnServer(s -> boss(s).position().subtract(home).horizontalDistance());
		check("caminha até o meio da arena", off < 0.6, "ficou a " + off + " em " + waited + " ticks");
		waitAnim(BossAnim.DEATH_END, 40, 80);
		context.takeScreenshot("09-morte-ergue");
		check("câmera da cena final", context.computeOnClient(client -> BossCutscene.active()), "ligada");
		waitAnim(BossAnim.DEATH_END, 52, 60);
		context.takeScreenshot("10-morte-pancada");
		waitAnim(BossAnim.DEATH_END, 73, 60);
		context.takeScreenshot("10b-morte-teto");
		waitAnim(BossAnim.DEATH_END, 81, 60);
		context.takeScreenshot("11-morte-estalactite");
		waitAnim(BossAnim.DEATH_END, 92, 60);
		context.takeScreenshot("12-morte-cabeca");
		waitAnim(BossAnim.DEATH_END, 114, 60);
		context.takeScreenshot("13-morte-corpo");
		context.waitTicks(8);
		context.takeScreenshot("14-morte-recompensa");
		context.waitTicks(100);
		check("Metre Mei fala depois da vitória", context.computeOnClient(client -> MeiCall.active()), "chamada");
		context.waitTicks(60);
		context.takeScreenshot("14b-mei-vitoria");
		int rungs = server.computeOnServer(s -> {
			int n = 0;
			for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(home).offset(-26, 0, -26),
					BlockPos.containing(home).offset(26, 7, 26))) {
				n += player(s).level().getBlockState(pos).is(ModBlocks.FORGE_LADDER) ? 1 : 0;
			}
			return n;
		});
		check("a escada desce", rungs == 7, "degraus " + rungs);
		String drops = server.computeOnServer(s -> {
			StringBuilder found = new StringBuilder();

			for (ItemEntity item : player(s).level().getEntitiesOfClass(ItemEntity.class,
					new AABB(BlockPos.containing(home)).inflate(30))) {
				found.append(item.getItem().getItem()).append('x').append(item.getItem().getCount()).append(' ');
			}

			return found.toString() + "picked=" + player(s).getInventory().getNonEquipmentItems().stream()
					.filter(stack -> !stack.isEmpty()).map(stack -> stack.getItem() + "x" + stack.getCount()).toList();
		});
		check("deixa o Olho da Forja e os minérios", drops.contains("forge_eye") && drops.contains("diamond")
				&& drops.contains("iron_ingot") && drops.contains("gold_ingot"), drops);
		boolean gone = server.computeOnServer(
				s -> player(s).level().getEntities(ModEntities.FERREIRO, boss -> true).isEmpty());
		check("o corpo some depois de morrer", gone, "sumiu " + gone);
	}

	/** Espera a animação chegar num tick. */
	private int waitAnim(BossAnim anim, int tick, int limit) {
		for (int i = 0; i < limit; i++) {
			if (server.computeOnServer(s -> boss(s).anim() == anim && boss(s).animTime(0) >= tick)) {
				return i;
			}

			context.waitTicks(1);
		}

		check("chegou em " + anim + " " + tick, false, "não chegou em " + limit + " ticks");
		return limit;
	}

	/** Vai para um ponto e olha para outro. */
	private void look(Vec3 feet, Vec3 target) {
		Vec3 d = target.subtract(feet.add(0, 1.62, 0));
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", feet.x, feet.y, feet.z,
				Math.toDegrees(Math.atan2(-d.x, d.z)), Math.toDegrees(-Math.atan2(d.y, d.horizontalDistance()))));
	}

	private void embers() {
		placeBoss();
		stand(10, 1.5);
		context.waitTicks(30);
		restore();
		server.runOnServer(s -> boss(s).throwEmbers(player(s)));
		waitAnim(BossAnim.EMBER, 52, 80);
		context.takeScreenshot("15-brasas-na-mao");
		look(home.add(0, 0, 16), home.add(0, 5.2, 6));
		waitAnim(BossAnim.EMBER, 70, 80);
		context.takeScreenshot("16-brasas-voando");
		waitAnim(BossAnim.EMBER, 86, 80);
		float hit = server.computeOnServer(s -> player(s).getMaxHealth() - player(s).getHealth());
		check("brasa tira 2 corações", near(hit, FerreiroEntity.EMBER_DAMAGE), "tirou " + hit);
		server.runOnServer(s -> player(s).clearFire());
		context.waitTicks(32);
		float floor = server.computeOnServer(s -> player(s).getMaxHealth() - player(s).getHealth()) - hit;
		check("brasas no chão queimam", floor >= 2, "tirou mais " + floor);
		stand(16, 1.0);
		context.waitTicks(8);
		context.takeScreenshot("17-brasas-no-chao");
		restore();
		context.waitTicks(40);
		float safe = server.computeOnServer(s -> player(s).getMaxHealth() - player(s).getHealth());
		check("fora das brasas não queima", safe == 0, "tirou " + safe);
		context.waitTicks(70);
	}

	private void charges() {
		placeBoss();
		stand(12, 1.5);
		context.waitTicks(20);
		restore();
		server.runOnServer(s -> boss(s).startCharges());
		float worst = 0;
		double farthest = 0;
		int hits = 0;
		boolean photo = false;

		for (int i = 0; i < 600; i++) {
			context.waitTicks(1);
			float lost = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				float l = p.getMaxHealth() - p.getHealth();
				p.setHealth(p.getMaxHealth());
				return l;
			});
			worst = Math.max(worst, lost);
			hits += lost > 1 ? 1 : 0;
			farthest = Math.max(farthest, server.computeOnServer(s -> {
				Vec3 o = boss(s).position().subtract(home);
				return Math.max(Math.abs(o.x), Math.abs(o.z));
			}));

			if (!photo && server.computeOnServer(s -> boss(s).anim() == BossAnim.CHARGE_RUN && boss(s).chargesMade() == 1 && boss(s).animTime(0) >= 2)) {
				photo = true;
				Vec3 b = server.computeOnServer(s -> boss(s).position());
				look(home.add(3, 0, 3), b.add(0, 1.6, 0));
				context.waitTicks(3);
				context.takeScreenshot("18-investida");
			}

			if (server.computeOnServer(s -> boss(s).anim() == BossAnim.DIZZY)) {
				break;
			}
		}

		int made = server.computeOnServer(s -> boss(s).chargesMade());
		check("de 4 a 8 investidas", made >= 4 && made <= 8, "fez " + made);
		check("investida tira 5 corações", near(worst, FerreiroEntity.CHARGE_DAMAGE), "tirou " + worst + ", acertou " + hits);
		check("não atravessa a parede", farthest < 25, "longe " + farthest);
		Vec3 at = server.computeOnServer(s -> boss(s).position());
		context.waitTicks(4);
		look(at.add(home.subtract(at).multiply(1, 0, 1).normalize().scale(9)), at.add(0, 2.2, 0));
		context.waitTicks(36);
		log("tonto em " + at + ", jogador em " + server.computeOnServer(s -> player(s).position() + " " + player(s).getYRot()));
		Vec3 now = server.computeOnServer(s -> boss(s).position().add(Vec3.directionFromRotation(0, boss(s).getYRot() - 25).scale(7)));
		look(now, server.computeOnServer(s -> boss(s).position()).add(0, 2.6, 0));
		context.waitTicks(4);
		context.takeScreenshot("19-tonto");
		float before = bossHealth();
		server.runOnServer(s -> boss(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 10));
		check("tonto leva dano", bossHealth() < before, "tirou " + (before - bossHealth()));
		int still = 0;

		while (still < 200 && server.computeOnServer(s -> boss(s).anim() == BossAnim.DIZZY)) {
			context.waitTicks(1);
			still++;
		}

		check("tonto por uns 6 segundos", still + 45 > 115 && still + 45 < 150, "ticks " + (still + 45));
	}

	/** Chefe novo, sem travas: pisar na arena começa a cena. */
	private void introduction() {
		server.runCommand("gamemode creative @p");
		server.runCommand("execute as @p at @s run sab ferreiro");
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f", home.x + 1, home.y, home.z - 20));
		context.waitTicks(20);
		restore();
		server.runCommand("gamemode survival @p");
		waitAnim(BossAnim.INTRO, 10, 60);
		context.waitTicks(4);
		check("câmera da apresentação", context.computeOnClient(client -> BossCutscene.active()), "ligada");
		int bars = server.computeOnServer(s -> {
			int n = 0;
			for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(home).offset(-26, 0, -26),
					BlockPos.containing(home).offset(26, 5, 26))) {
				BlockPos o = pos.subtract(BlockPos.containing(home));
				boolean door = Math.min(Math.abs(o.getX()), Math.abs(o.getZ())) <= 2;
				n += door && player(s).level().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.IRON_BARS) ? 1 : 0;
			}
			return n;
		});
		check("a grade fecha a porta", bars == 30, "barras " + bars);
		check("a cena do chefe encerra a chamada", !context.computeOnClient(client -> MeiCall.active()), "chamada");
		waitAnim(BossAnim.INTRO, 50, 80);
		context.takeScreenshot("20-intro-soco");
		waitAnim(BossAnim.INTRO, 100, 80);
		context.takeScreenshot("21-intro-rugido");
		waitAnim(BossAnim.INTRO, 138, 80);
		context.takeScreenshot("22-intro-nome");
		boolean safe = server.computeOnServer(s -> !player(s).hurtServer(player(s).level(),
				player(s).damageSources().generic(), 5));
		check("jogador protegido na cena", safe, "protegido " + safe);
		context.waitTicks(50);
		check("a câmera volta", !context.computeOnClient(client -> BossCutscene.active()), "desligada");
		song("música começa depois da cena", 1);
		boolean fighting = false;

		for (int i = 0; i < 300 && !fighting; i++) {
			context.waitTicks(1);
			server.runOnServer(s -> player(s).setHealth(20));
			fighting = server.computeOnServer(s -> !boss(s).anim().loop && boss(s).anim() != BossAnim.INTRO);
		}

		check("a luta começa sozinha", fighting, "atacou " + fighting);
		// quanto tempo passa entre um golpe e o outro, com o jogador parado na frente dele
		java.util.List<Integer> gaps = new java.util.ArrayList<>();
		BossAnim before = BossAnim.IDLE;
		int since = -1;

		for (int i = 0; i < 700; i++) {
			context.waitTicks(1);
			server.runOnServer(s -> player(s).setHealth(20));

			if (i % 10 == 0) {
				Vec3 at = server.computeOnServer(s -> boss(s).position().add(Vec3.directionFromRotation(0, boss(s).getYRot()).scale(3.6)));
				server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f", at.x, home.y, at.z));
			}

			BossAnim now = server.computeOnServer(s -> boss(s).anim());
			boolean strike = now == BossAnim.KICK || now == BossAnim.HAMMER;

			if (strike && !(before == BossAnim.KICK || before == BossAnim.HAMMER)) {
				if (since >= 0) {
					gaps.add(i - since);
				}

				since = i;
			} else if (!strike && now != BossAnim.IDLE && now != BossAnim.WALK) {
				since = -1; // brasas no meio não contam
			}

			before = now;
		}

		double average = gaps.stream().mapToInt(n -> n).average().orElse(0);
		check("um golpe a cada 2 segundos", gaps.size() >= 6 && average > 36 && average < 46, "média " + average / 20 + " s em " + gaps);
	}

	private static void restore(ServerPlayer player) {
		player.setHealth(player.getMaxHealth());
	}

	/** Fotos da parede de armas e de um chefe novo, visto de lado. */
	private void photos() {
		server.runCommand("gamemode creative @p");
		server.runCommand("tp @p " + (home.x + 4) + " " + (home.y + 1) + " " + (home.z + 19) + " facing "
				+ (home.x + 4) + " " + (home.y + 2.5) + " " + (home.z + 25));
		context.waitTicks(40);
		context.takeScreenshot("23-suportes");
		server.runCommand("tp @p " + home.x + " " + home.y + " " + (home.z - 14) + " facing " + home.x + " "
				+ (home.y + 1.5) + " " + home.z);
		server.runCommand("execute as @p at @s run sab ferreiro");
		context.waitTicks(10);
		server.runOnServer(s -> boss(s).setPassive(true));
		context.waitTicks(30);
		context.takeScreenshot("24-acorrentado");
		server.runCommand("tp @p " + (home.x + 6) + " " + home.y + " " + (home.z - 4) + " facing " + home.x + " "
				+ (home.y + 1.8) + " " + (home.z - 4));
		context.waitTicks(30);
		context.takeScreenshot("25-lado");
	}
}
