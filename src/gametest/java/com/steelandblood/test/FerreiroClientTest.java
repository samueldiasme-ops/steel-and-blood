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

import com.steelandblood.client.BossMusic;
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
			double length = context.computeOnClient(client -> BossMusic.checkSong());
			check("música abre e os laços não param", length > 159 && length < 161, "duração " + length);
			hitbox();
			log("hitbox ok");
			song("música da fase 1", 1);
			attacks();
			log("ataques ok");
			phaseTwoAndDeath();
			log("morte ok");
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
		float head = swing(2.75);
		check("espada na cabeça tira x1,5", head > 10.4F && head < 10.6F, "tirou " + head);

		// tiros de arco de verdade, a 8 blocos (a mira da cabeça compensa a queda da flecha)
		server.runCommand("item replace entity @p weapon.mainhand with minecraft:bow");
		server.runCommand("give @p minecraft:arrow 16");
		shot("flecha no tronco", 1.4, 0);
		shot("flecha na cabeça conta como cabeça", 2.85, 1);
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
		float kick = attack(BossAnim.KICK, 3.5, 26, "02-chute", 20);
		check("chute 2 corações", kick == 4, "tirou " + kick);
		context.waitTicks(20);
		double pushed = server.computeOnServer(s -> player(s).getZ() - (home.z + 6 + 3.5));
		check("chute joga para trás", pushed > 1.0 && pushed < 4.0, "blocos " + pushed);
		context.waitTicks(30);

		float hammer = attack(BossAnim.HAMMER, 3.5, 30, "03-martelada", 22);
		boolean slow = server.computeOnServer(s -> player(s).hasEffect(MobEffects.SLOWNESS));
		check("martelada 3 corações e lentidão", hammer == 6 && slow, "tirou " + hammer + " lentidão " + slow);
		context.waitTicks(40);

		float slam = attack(BossAnim.SLAM, 4.5, 30, "04-martelada-no-chao", 23);
		check("martelada no chão 3 corações", slam == 6, "tirou " + slam);
		context.waitTicks(40);

		float spin = attack(BossAnim.SPIN, 4.0, 70, "05-giro", 46);
		check("giro 7 corações uma vez", spin == 14, "tirou " + spin);
		context.waitTicks(40);

		placeBoss();
		stand(18, 2);
		context.waitTicks(30);
		restore();
		server.runOnServer(s -> boss(s).pull(player(s)));
		context.waitTicks(30);
		context.takeScreenshot("06-puxao");
		context.waitTicks(30);
		float pull = server.computeOnServer(s -> player(s).getMaxHealth() - player(s).getHealth());
		double near = server.computeOnServer(s -> (double) player(s).distanceTo(boss(s)));
		check("puxão 2 corações e traz até perto", pull == 4 && near < 5, "tirou " + pull + " ficou a " + near);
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
		context.waitTicks(25);
		context.takeScreenshot("08-morte");
		song("música vai para o final na morte", 3);
		context.waitTicks(40);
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

	private static void restore(ServerPlayer player) {
		player.setHealth(player.getMaxHealth());
	}

	/** Fotos da parede de armas e de um chefe novo, visto de lado. */
	private void photos() {
		server.runCommand("gamemode creative @p");
		server.runCommand("tp @p " + (home.x + 4) + " " + (home.y + 1) + " " + (home.z + 19) + " facing "
				+ (home.x + 4) + " " + (home.y + 2.5) + " " + (home.z + 25));
		context.waitTicks(40);
		context.takeScreenshot("09-suportes");
		server.runCommand("tp @p " + home.x + " " + home.y + " " + (home.z - 14) + " facing " + home.x + " "
				+ (home.y + 1.5) + " " + home.z);
		server.runCommand("execute as @p at @s run sab ferreiro");
		context.waitTicks(10);
		server.runOnServer(s -> boss(s).setPassive(true));
		context.waitTicks(30);
		context.takeScreenshot("10-acorrentado");
		server.runCommand("tp @p " + (home.x + 6) + " " + home.y + " " + (home.z - 4) + " facing " + home.x + " "
				+ (home.y + 1.8) + " " + (home.z - 4));
		context.waitTicks(30);
		context.takeScreenshot("11-lado");
	}
}
