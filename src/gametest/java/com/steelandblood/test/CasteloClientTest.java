package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.client.BossCutscene;
import com.steelandblood.entity.BeachBallEntity;
import com.steelandblood.entity.CastleAnim;
import com.steelandblood.entity.CastleEntity;
import com.steelandblood.entity.CastlePropEntity;
import com.steelandblood.entity.HenchmanEntity;
import com.steelandblood.entity.LightTempleEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.CastleArena;
import com.steelandblood.world.LightPuzzle;

/** Areias Vazias: Templo da Luz, Castelo Esquecido, os três capangas, a fortaleza e a confissão do Metre Mei. */
public class CasteloClientTest implements FabricClientGameTest {
	private static final BlockPos ANCHOR = new BlockPos(70, 72, 736);
	private static final BlockPos TEMPLE = new BlockPos(122, 72, 747);
	private static final Vec3 HOME = Vec3.atBottomCenterOf(ANCHOR);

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
			client.options.renderDistance().set(10);
			client.options.fov().set(70);
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(40);
			server.runCommand("gamemode creative @p");
			server.runCommand("execute as @p run sab quadro");
			context.waitTicks(60);
			server.runCommand("time set 6000");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:natural_health_regeneration false");
			// de chapéu: aqui o que se confere é a luta, não o sol
			server.runOnServer(srv -> com.steelandblood.item.Accessory.set(player(srv), new ItemStack(ModItems.HATS.get(8))));
			slider();
			temple();
			intro();
			henchmen();
			attacks();
			fortress();
			death();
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

	private void tp(double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute in sab:quadro run tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
	}

	private void photo(String name) {
		context.takeScreenshot(name);
		log("foto " + name);
	}

	private void restore() {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.removeAllEffects();
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(10);
			player.setAirSupply(player.getMaxAirSupply());
		});
	}

	/** Perdeu de 1 a max golpes desse dano, com a vida cheia em 20? */
	private boolean took(float damage, int max) {
		float lost = 20 - health();

		for (int n = 1; n <= max; n++) {
			if (Math.abs(lost - n * damage) < 0.35F) {
				return true;
			}
		}

		return false;
	}

	private float health() {
		return server.computeOnServer(s -> player(s).getHealth());
	}

	private void hold(Item item, boolean off) {
		server.runOnServer(s -> player(s).setItemInHand(off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
				item == null ? ItemStack.EMPTY : new ItemStack(item)));
		context.waitTicks(3);
	}

	private void outside(boolean on) {
		context.runOnClient(client -> client.options.setCameraType(on ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
	}

	private Vec3 where() {
		return context.computeOnClient(c -> c.player.position());
	}

	private int count(Item item, Vec3 at, double range) {
		return server.computeOnServer(s -> {
			int total = 0;

			for (ItemEntity entity : player(s).level().getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(range))) {
				total += entity.getItem().is(item) ? entity.getItem().getCount() : 0;
			}

			for (int i = 0; i < player(s).getInventory().getContainerSize(); i++) {
				ItemStack stack = player(s).getInventory().getItem(i);
				total += stack.is(item) ? stack.getCount() : 0;
			}

			return total;
		});
	}

	private static CastleEntity castle(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.CASTLE, boss -> true).get(0);
	}

	private static LightTempleEntity temple(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.LIGHT_TEMPLE, temple -> true).get(0);
	}

	private static HenchmanEntity mate(MinecraftServer s, int kind) {
		return player(s).level().getEntities(ModEntities.HENCHMAN, mob -> mob.isAlive() && mob.kind() == kind).stream().findFirst().orElse(null);
	}

	private static BeachBallEntity ball(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.BEACH_BALL, ball -> !ball.isRemoved()).stream().findFirst().orElse(null);
	}

	private int mates() {
		return server.computeOnServer(s -> castle(s).henchmen(player(s).level()).size());
	}

	private CastleAnim anim() {
		return server.computeOnServer(s -> castle(s).anim());
	}

	private boolean until(CastleAnim anim, int most) {
		for (int i = 0; i < most; i += 2) {
			if (anim() == anim) {
				return true;
			}

			context.waitTicks(2);
		}

		return false;
	}

	/** Ele parado no meio, o jogador na frente (leste), a tantos blocos. */
	private void stage(double distance, double side) {
		server.runOnServer(s -> {
			castle(s).snapTo(HOME.x, HOME.y, HOME.z, -90, 0);
			castle(s).setPassive(true);
			castle(s).play(CastleAnim.IDLE);
			player(s).setDeltaMovement(Vec3.ZERO);
		});
		tp(HOME.x + distance, HOME.y, HOME.z + side, 90, -8);
		restore();
		context.waitTicks(14);
		restore();
	}

	private void begin(CastleAnim anim) {
		server.runOnServer(s -> castle(s).begin(anim, player(s)));
	}

	// ---------- partes

	/** A barra de volume só das músicas do mod. */
	private void slider() {
		context.setScreen(() -> new net.minecraft.client.gui.screens.options.SoundOptionsScreen(null, net.minecraft.client.Minecraft.getInstance().options));
		context.waitTicks(10);
		photo("a00-barra-da-musica");
		float game = context.computeOnClient(c -> c.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC));
		context.runOnClient(client -> com.steelandblood.client.MusicVolume.option().set(0.5));
		check("a barra da música muda só a música do mod", context.computeOnClient(c -> Math.abs(com.steelandblood.client.MusicVolume.of(1) - 0.5F) < 0.01F
				&& c.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) == game), "volume " + game);
		context.runOnClient(client -> com.steelandblood.client.MusicVolume.option().set(1.0));
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	private void temple() {
		server.runCommand("gamemode spectator @p");
		tp(163, 112, 742, 20, 48);
		context.waitTicks(260);
		photo("a01-templo-de-cima");
		LightPuzzle puzzle = server.computeOnServer(s -> temple(s).puzzle());
		check("onze espelhos e três selos", puzzle.mirrors.length == 11 && puzzle.seals.length == 3, puzzle.mirrors.length + " e " + puzzle.seals.length);
		oldWorld();
		tp(TEMPLE.getX() + 22, 78, TEMPLE.getZ() + 40, 180, 16);
		context.waitTicks(60);
		photo("a02-templo-por-dentro");
		tp(TEMPLE.getX() + 14, 76, TEMPLE.getZ() + 14, 90, 6);
		context.waitTicks(40);
		photo("a03-selos-apagados");

		// gira um espelho de verdade, com o botão direito
		server.runCommand("gamemode survival @p");
		LightPuzzle.Spot spot = puzzle.mirrors[1];
		tp(TEMPLE.getX() + spot.x() * 4 + 2, TEMPLE.getY(), TEMPLE.getZ() + spot.z() * 4 + 4.4, 180, 4);
		context.waitTicks(30);
		photo("a04-espelho");
		int before = server.computeOnServer(s -> temple(s).bits());
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(6);
		photo("a05-espelho-girando");
		context.waitTicks(20);
		int after = server.computeOnServer(s -> temple(s).bits());
		check("o botão direito gira o espelho e os ligados a ele", after == puzzle.turn(before, 1), before + " para " + after);
		server.runOnServer(s -> temple(s).hurry());
		context.waitTicks(6);
		int blown = server.computeOnServer(s -> temple(s).bits());
		check("a rajada vira um espelho", Integer.bitCount(blown ^ after) == 1, after + " para " + blown);
		photo("a06-rajada");
		server.runOnServer(s -> temple(s).almost(player(s).level()));
		context.waitTicks(20);
		check("faltando um giro a porta segue fechada", !server.computeOnServer(s -> player(s).level().getBlockState(TEMPLE.offset(-3, 2, 2)).isAir()), "porta");
		server.runOnServer(s -> temple(s).push(player(s).level(), 0));
		server.runCommand("gamemode spectator @p");
		tp(TEMPLE.getX() + 24, 82, TEMPLE.getZ() + 24, 125, 24);
		context.waitTicks(20);
		photo("a07-selos-acesos");
		context.waitTicks(50);
		check("os três selos abrem a porta", server.computeOnServer(s -> temple(s).isSolved()
				&& player(s).level().getBlockState(TEMPLE.offset(-3, 2, 2)).isAir() && player(s).level().getBlockState(TEMPLE.offset(-4, 0, 4)).isAir()), "porta");
		tp(TEMPLE.getX() + 6, 74, TEMPLE.getZ() + 2.5, 90, 2);
		context.waitTicks(40);
		photo("a08-porta-aberta");
	}

	/** Um mundo de antes do castelo ganha a arena e o templo quando alguém chega perto. */
	private void oldWorld() {
		tp(112, 100, 745, 90, 50);
		context.waitTicks(120);
		server.runOnServer(s -> {
			var level = player(s).level();
			castle(s).discard();
			temple(s).discard();

			for (BlockPos pos : BlockPos.betweenClosed(TEMPLE.offset(0, 0, 0), TEMPLE.offset(12, 6, 12))) {
				level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
			}

			com.steelandblood.world.MapPatch.forget(level);
		});
		int left = 1;

		for (int i = 0; i < 60 && left > 0; i++) {
			context.waitTicks(20);
			left = server.computeOnServer(s -> com.steelandblood.world.MapPatch.pending(player(s).level()));
		}

		context.waitTicks(100);
		int castles = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.CASTLE, b -> true).size());
		int temples = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.LIGHT_TEMPLE, b -> true).size());
		check("mundo antigo ganha o castelo e o templo", left == 0 && castles == 1 && temples == 1, left + " pendentes, " + castles + " e " + temples);
		check("e o chão é refeito", !server.computeOnServer(s -> player(s).level().getBlockState(TEMPLE.offset(5, 1, 5)).is(net.minecraft.world.level.block.Blocks.DIRT)), "chão");
	}

	private void intro() {
		tp(HOME.x + 34, 92, HOME.z + 26, 125, 28);
		context.waitTicks(120);
		photo("b01-arena");
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(player(s).level())
				.withSuppressedOutput(), "summon minecraft:husk 80 72 736"));
		context.waitTicks(4);
		int intruders = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Mob.class, new AABB(ANCHOR).inflate(38),
				m -> !(m instanceof CastleEntity)).size());
		check("nenhum mob nasce na arena", intruders == 0, "achados " + intruders);
		server.runCommand("gamemode survival @p");
		tp(HOME.x + 20, HOME.y, HOME.z, 90, 4);
		context.waitTicks(30);
		photo("b02-castelinho");
		check("de longe ele dorme", anim() == CastleAnim.SLEEP, "" + anim());
		tp(HOME.x + 13, HOME.y, HOME.z, 90, 0);
		context.waitTicks(16);
		check("cena de entrada", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		photo("b03-cena-a");
		context.waitTicks(22);
		photo("b04-cena-b");
		context.waitTicks(24);
		photo("b05-cena-nome");
		context.waitTicks(26);
		photo("b06-cena-riso");
		context.waitTicks(30);
		check("a cena termina", !context.computeOnClient(c -> BossCutscene.active()), "câmera");
		check("a porta da arena fecha", server.computeOnServer(s -> CastleArena.isGateClosed(player(s).level(), ANCHOR)), "porta");
	}

	private void henchmen() {
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		check("ele chama os capangas", until(CastleAnim.SUMMON, 120), "" + anim());
		context.waitTicks(28);
		photo("c01-redoma-subindo");
		context.waitTicks(34);
		check("são três capangas de 100", mates() == 3 && server.computeOnServer(s -> mate(s, 0).getMaxHealth()) == 100, mates() + "");
		stage(17, 0);
		server.runOnServer(s -> {
			for (int kind = 0; kind < 3; kind++) {
				mate(s, kind).snapTo(HOME.x + 9, HOME.y, HOME.z + (kind - 1) * 2.6, -90, 0);
				mate(s, kind).act(HenchmanEntity.IDLE);
			}
		});
		context.waitTicks(3);
		photo("c02-capangas");
		boolean spoke = false;

		for (int i = 0; i < 400 && !spoke; i += 2) {
			context.waitTicks(2);
			spoke = server.computeOnServer(s -> castle(s).isSpeaking());
		}

		context.waitTicks(40);
		photo("c03-balao");
		check("os três falam juntos", spoke, "balão");
		float life = server.computeOnServer(s -> castle(s).getHealth());
		server.runOnServer(s -> castle(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 40));
		context.waitTicks(2);
		photo("c04-redoma-segura");
		check("com capanga vivo ele não perde vida", server.computeOnServer(s -> castle(s).getHealth()) == life, "vida " + life);

		// cada um bate com a força combinada
		server.runCommand("effect clear @p");
		float[] want = { HenchmanEntity.LID_DAMAGE, HenchmanEntity.HOOK_DAMAGE, HenchmanEntity.RAKE_DAMAGE };

		for (int kind = 0; kind < 3; kind++) {
			int now = kind;
			server.runOnServer(s -> {
				for (HenchmanEntity mob : castle(s).henchmen(player(s).level())) {
					mob.snapTo(HOME.x - 16, HOME.y, HOME.z + mob.kind() * 3, -90, 0);
					mob.setNoAi(mob.kind() != now);
				}
			});
			stage(20, 0);
			server.runOnServer(s -> {
				mate(s, now).snapTo(player(s).getX() - (now == 1 ? 9 : 2.6), HOME.y, player(s).getZ(), -90, 0);
				mate(s, now).setTarget(player(s));
			});
			float lost = 0;

			for (int i = 0; i < 260 && lost == 0; i++) {
				context.waitTicks(1);
				lost = 20 - health();

				if (now == 1 && i % 2 == 0 && lost == 0 && server.computeOnServer(s -> mate(s, 1) != null && mate(s, 1).line() != null)) {
					photo("c05-linha");
				}
			}

			photo("c06-golpe-" + kind);
			check("golpe do capanga " + kind, Math.abs(lost - want[kind]) < 0.6, "tirou " + lost);
		}

		// sobra um: em 20 s ele refaz os amigos
		server.runOnServer(s -> {
			castle(s).henchmen(player(s).level()).forEach(mob -> mob.setNoAi(false));
			mate(s, 0).hurtServer(player(s).level(), player(s).damageSources().genericKill(), 999);
			mate(s, 1).hurtServer(player(s).level(), player(s).damageSources().genericKill(), 999);
		});
		context.waitTicks(12);
		photo("c07-morte");
		server.runCommand("gamemode creative @p");
		context.waitTicks(8);
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		check("sobra um", mates() == 1, mates() + "");
		context.waitTicks(420);
		check("o último refaz os outros", mates() == 3, mates() + "");
		server.runOnServer(s -> castle(s).henchmen(player(s).level()).forEach(mob ->
				mob.hurtServer(player(s).level(), player(s).damageSources().genericKill(), 999)));
		context.waitTicks(8);
		photo("c08-redoma-caindo");
		context.waitTicks(20);
		check("sem capangas a redoma cai", !server.computeOnServer(s -> castle(s).isShielded()), "redoma");
		server.runOnServer(s -> castle(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 40));
		context.waitTicks(2);
		check("e aí ele se machuca", server.computeOnServer(s -> castle(s).getHealth()) < life, "vida");
		server.runCommand("effect clear @p");
	}

	private void attacks() {
		stage(9, 0);
		begin(CastleAnim.WAVE);
		context.waitTicks(29);
		photo("d01-onda");
		context.waitTicks(16);
		check("a onda tira o dano certo", took(CastleEntity.WAVE_DAMAGE, 2), "vida " + health());
		context.waitTicks(30);

		stage(10, 0);
		begin(CastleAnim.BUCKET);
		context.waitTicks(28);
		photo("d02-balde-voando");
		context.waitTicks(22);
		photo("d03-preso-no-balde");
		boolean caught = server.computeOnServer(s -> player(s).isPassenger() || !player(s).level().getEntities(ModEntities.CASTLE_PROP,
				p -> p.kind() == CastlePropEntity.BUCKET).isEmpty());
		check("o balde prende", caught, "balde");
		outside(true);
		context.waitTicks(10);
		photo("d04-balde-por-fora");
		context.waitTicks(46);
		outside(false);
		check("sem sair, a pancada tira o dano certo", took(CastleEntity.SLAM_DAMAGE, 1), "vida " + health());
		context.waitTicks(20);

		stage(10, 0);
		begin(CastleAnim.BUCKET);
		context.waitTicks(46);

		for (int i = 0; i < 3; i++) {
			context.getInput().pressKey(options -> options.keyAttack);
			context.waitTicks(8);
		}

		check("três batidas quebram o balde", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.CASTLE_PROP,
				p -> p.kind() == CastlePropEntity.BUCKET).isEmpty()), "balde");
		photo("d05-saiu-do-balde");
		context.waitTicks(60);

		stage(14, 0);
		begin(CastleAnim.TOWERS);
		context.waitTicks(36);
		photo("d06-chuva-de-torres");
		context.waitTicks(40);
		photo("d07-torres-no-chao");
		check("a torre tira o dano certo", took(CastleEntity.TOWER_DAMAGE, 1), "vida " + health());
		context.waitTicks(60);

		stage(13, 0);
		begin(CastleAnim.BRIDGE);
		context.waitTicks(30);
		photo("d08-ponte-suga");
		double pulled = 13 - (where().x - HOME.x);
		context.waitTicks(70);
		check("a ponte puxa", pulled > 1, "puxou " + pulled);
		photo("d09-mordida");
		check("a mordida tira o dano certo", took(CastleEntity.BITE_DAMAGE, 1), "vida " + health());

		// atrás do muro baixo
		Vec3 low = server.computeOnServer(s -> {
			for (BlockPos pos : BlockPos.betweenClosed(ANCHOR.offset(8, 0, -26), ANCHOR.offset(22, 0, 26))) {
				if (!player(s).level().getBlockState(pos).isAir() && !player(s).level().getBlockState(pos.above()).isAir()
						&& player(s).level().getBlockState(pos.east()).isAir()) {
					return Vec3.atBottomCenterOf(pos.east());
				}
			}

			return null;
		});
		check("há muros baixos para se esconder", low != null, "" + low);

		if (low != null) {
			stage(low.x - HOME.x + 0.2, low.z - HOME.z);
			begin(CastleAnim.BRIDGE);
			context.waitTicks(40);
			outside(true);
			context.waitTicks(3);
			photo("d10-atras-do-muro");
			outside(false);
			context.waitTicks(60);
			check("o muro baixo protege", health() == 20, "vida " + health() + " em " + where());
		}

		stage(12, 0);
		begin(CastleAnim.CRUMBLE);
		context.waitTicks(12);
		photo("d11-desmonta");
		context.waitTicks(17);
		photo("d12-avalanche");
		context.waitTicks(24);
		check("a avalanche tira o dano certo", took(CastleEntity.SLIDE_DAMAGE, 1), "vida " + health());
		context.waitTicks(50);

		// capanga voador, no jogador e no chão
		stage(14, 0);
		server.runOnServer(s -> castle(s).callHenchmen());
		context.waitTicks(75);
		server.runOnServer(s -> castle(s).henchmen(player(s).level()).forEach(mob -> {
			mob.snapTo(HOME.x + (mob.kind() == HenchmanEntity.RAKE ? 5 : -18), HOME.y, HOME.z + mob.kind() * 3, -90, 0);
			mob.setNoAi(mob.kind() != HenchmanEntity.RAKE);
			mob.act(HenchmanEntity.IDLE);
		}));
		stage(16, 0);
		begin(CastleAnim.THROW);
		context.waitTicks(26);
		photo("d13-capanga-na-mao");
		context.waitTicks(14);
		photo("d14-capanga-voando");
		context.waitTicks(16);
		check("o capanga voador tira o dano certo", took(HenchmanEntity.THROWN_DAMAGE, 1), "vida " + health());
		context.waitTicks(30);
		server.runOnServer(s -> {
			mate(s, 2).snapTo(HOME.x + 5, HOME.y, HOME.z, -90, 0);
			mate(s, 2).act(HenchmanEntity.IDLE);
		});
		stage(16, 0);
		begin(CastleAnim.THROW);
		context.waitTicks(36);
		tp(HOME.x + 16, HOME.y, HOME.z + 7, 150, 6);
		context.waitTicks(22);
		check("errou: ele entala de cabeça para baixo", server.computeOnServer(s -> mate(s, 2).animId()) == HenchmanEntity.STUCK, "animação");
		photo("d15-entalado");
	}

	private void fortress() {
		tp(HOME.x + 10, HOME.y, HOME.z, 90, -10);
		restore();
		server.runOnServer(s -> {
			castle(s).setPassive(true);
			castle(s).setUrchin(0);
			castle(s).skipToFortress(player(s).level());
		});
		context.waitTicks(30);
		photo("e01-fortaleza-subindo");
		context.waitTicks(30);
		photo("e02-fortaleza-nome");
		context.waitTicks(40);
		tp(HOME.x + 16, HOME.y, HOME.z, 90, -14);
		context.waitTicks(6);
		photo("e03-fortaleza");
		check("golpe direto não machuca a fortaleza", server.computeOnServer(s -> {
			float life = castle(s).getHealth();
			castle(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 50);
			return castle(s).getHealth() == life && castle(s).towers() == 3;
		}), "vida");
		server.runOnServer(s -> castle(s).setNeed(3));
		restore();
		server.runOnServer(s -> castle(s).serve());
		int swings = 0;
		boolean paddled = false;

		for (int i = 0; i < 500 && server.computeOnServer(s -> castle(s).towers()) == 3; i++) {
			context.waitTicks(1);
			paddled |= anim() == CastleAnim.FORT_PADDLE;

			if (i == 16) {
				photo("e04-bola-vindo");
			}

			boolean near = server.computeOnServer(s -> ball(s) != null && ball(s).isComing() && ball(s).ticksLeft() <= 2);

			if (near) {
				server.runOnServer(s -> ball(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 1));
				swings++;
				context.waitTicks(6);

				if (swings == 1) {
					photo("e05-bola-voltando");
				}
			}
		}

		check("três rebatidas derrubam a torre", swings == 3 && server.computeOnServer(s -> castle(s).towers()) == 2, swings + " rebatidas");
		check("a pá devolve a bola", paddled, "pá");
		context.waitTicks(10);
		photo("e06-torre-caindo");
		context.waitTicks(40);
		photo("e07-duas-torres");

		// rebatida de verdade, com o botão do mouse
		restore();
		tp(HOME.x + 16, HOME.y, HOME.z, 90, -14);
		server.runOnServer(s -> {
			castle(s).setNeed(8);
			castle(s).serve();
		});
		boolean hit = false;

		for (int i = 0; i < 80 && !hit; i++) {
			context.waitTicks(1);
			server.runOnServer(s -> {
				BeachBallEntity ball = ball(s);

				if (ball != null && ball.isComing()) {
					Vec3 way = ball.position().add(0, BeachBallEntity.RADIUS, 0).subtract(player(s).getEyePosition());
					player(s).teleportTo(player(s).level(), player(s).getX(), player(s).getY(), player(s).getZ(), java.util.Set.of(),
							(float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90,
							(float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), true);
				}
			});

			if (server.computeOnServer(s -> ball(s) != null && ball(s).isComing() && ball(s).position().distanceTo(player(s).position()) < 3.4)) {
				context.getInput().pressKey(options -> options.keyAttack);
				context.waitTicks(2);
				hit = server.computeOnServer(s -> castle(s).hits()) > 0;
			}
		}

		check("o clique do mouse rebate a bola", hit, "rebatidas " + server.computeOnServer(s -> castle(s).hits()));
		restore();
		context.waitTicks(70);
		check("errar a bola tira o dano certo", took(CastleEntity.BALL_DAMAGE, 1), "vida " + health());
		server.runOnServer(s -> player(s).level().getEntities(ModEntities.BEACH_BALL, b -> true).forEach(Entity::discard));
		context.waitTicks(4);
		restore();
		tp(HOME.x + 16, HOME.y, HOME.z, 90, -14);
		server.runOnServer(s -> {
			castle(s).setUrchin(1);
			castle(s).serve();
		});
		context.waitTicks(30);
		photo("e08-ourico");
		context.waitTicks(22);
		check("o ouriço tira 8 corações sem armadura", health() == 4, "vida " + health());
		photo("e09-ourico-estoura");
		server.runCommand("item replace entity @p armor.chest with minecraft:diamond_chestplate");
		server.runCommand("item replace entity @p armor.legs with minecraft:diamond_leggings");
		restore();
		tp(HOME.x + 16, HOME.y, HOME.z, 90, -14);
		server.runOnServer(s -> castle(s).serve());
		context.waitTicks(56);
		check("a armadura diminui o ouriço", health() > 5 && health() < 20, "vida " + health());
		server.runCommand("item replace entity @p armor.chest with minecraft:air");
		server.runCommand("item replace entity @p armor.legs with minecraft:air");
		restore();
	}

	private void death() {
		tp(HOME.x + 16, HOME.y, HOME.z, 90, -14);
		server.runOnServer(s -> {
			castle(s).setUrchin(0);
			castle(s).setTowers(0);
			castle(s).play(CastleAnim.FORT_IDLE);
			castle(s).serve();
		});
		context.waitTicks(24);
		photo("g01-boca-aberta");

		for (int i = 0; i < 80 && anim() != CastleAnim.FORT_GULP; i++) {
			context.waitTicks(1);
			server.runOnServer(s -> {
				if (ball(s) != null && ball(s).isComing() && ball(s).ticksLeft() <= 2) {
					ball(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 1);
				}
			});
		}

		check("a última bola entra na boca", anim() == CastleAnim.FORT_GULP, "" + anim());
		context.waitTicks(20);
		photo("g02-engole");
		context.waitTicks(40);
		check("cena da morte", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		photo("g03-desaba");
		context.waitTicks(36);
		photo("g04-desabando");
		context.waitTicks(50);
		photo("g05-castelinho");
		context.waitTicks(20);
		photo("g06-fim");
		context.waitTicks(30);
		check("ele some", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.CASTLE, b -> true).isEmpty()), "chefe");
		check("a porta abre", !server.computeOnServer(s -> CastleArena.isGateClosed(player(s).level(), ANCHOR)), "porta");
		check("solta a Bandeirinha e o Baldinho", count(ModItems.CASTLE_FLAG, HOME, 40) == 1 && count(ModItems.SAND_BUCKET, HOME, 40) == 1,
				count(ModItems.CASTLE_FLAG, HOME, 40) + " e " + count(ModItems.SAND_BUCKET, HOME, 40));
		context.waitTicks(30);
		check("o Metre Mei liga para confessar", context.computeOnClient(c -> com.steelandblood.client.MeiCall.active()), "chamada");

		for (int i = 0; i < 12; i++) {
			int line = i;

			for (int k = 0; k < 200 && context.computeOnClient(c -> com.steelandblood.client.MeiCall.line()) < line; k++) {
				context.waitTicks(2);
			}

			if (i % 3 == 0 || i == 10 || i == 5) {
				context.waitTicks(i == 5 || i == 10 ? 88 : 40);
				photo("g07-confissao-" + String.format("%02d", i));
			}
		}

		context.waitTicks(120);
		check("a chamada termina", !context.computeOnClient(c -> com.steelandblood.client.MeiCall.active()), "chamada");

		// o Baldinho: forte de areia
		restore();
		hold(ModItems.SAND_BUCKET, false);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		outside(true);
		context.waitTicks(3);
		photo("g08-baldinho");
		server.runCommand("damage @p 8 minecraft:generic");
		context.waitTicks(4);
		check("o forte de areia segura o dano", health() == 20, "vida " + health());
		context.waitTicks(100);
		outside(false);
		server.runCommand("damage @p 8 minecraft:generic");
		context.waitTicks(4);
		check("depois de 5 s acaba", health() == 12, "vida " + health());
		restore();
		hold(null, false);
	}

	private void recall() {
		server.runOnServer(s -> player(s).level().getEntitiesOfClass(ItemEntity.class, new AABB(ANCHOR).inflate(60)).forEach(ItemEntity::discard));
		touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss.CASTELO, 0, 2, 180, "h1-desenho");
		check("o castelo está de volta", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.CASTLE, b -> true).size()) == 1, "chefe");
		check("a porta do templo segue aberta", server.computeOnServer(s -> temple(s).isSolved()), "templo");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(HOME.x + 13, HOME.y, HOME.z, 90, 0);
		context.waitTicks(20);
		check("chamado de volta, tem a cena", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		photo("h2-de-volta");
	}

	/** Vai até o desenho, tira foto e toca nele de verdade, com o botão direito. */
	private void touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss boss, double dx, double dz, double yaw, String name) {
		BlockPos at = com.steelandblood.world.BossDrawings.place(boss);
		server.runCommand("gamemode survival @p");
		server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY));
		tp(at.getX() + 0.5 + dx, at.getY(), at.getZ() + 0.5 + dz, yaw, 14);
		context.waitTicks(80);
		var state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		boolean full = state.is(com.steelandblood.block.ModBlocks.BOSS_DRAWING)
				&& state.getValue(com.steelandblood.block.BossDrawingBlock.FULL);
		check("o desenho do chefe está na porta, cheio (" + name + ")", full, state.toString());
		photo(name + "-1-cheio");
		// um bicho do lago pode ter empurrado o jogador enquanto isso
		tp(at.getX() + 0.5 + dx, at.getY(), at.getZ() + 0.5 + dz, yaw, 14);
		context.waitTicks(4);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(12);
		state = server.computeOnServer(s -> player(s).level().getBlockState(at));
		check("tocar no desenho solta o chefe (" + name + ")", state.is(com.steelandblood.block.ModBlocks.BOSS_DRAWING)
				&& !state.getValue(com.steelandblood.block.BossDrawingBlock.FULL), state.toString());
		photo(name + "-2-vazio");
	}
}
