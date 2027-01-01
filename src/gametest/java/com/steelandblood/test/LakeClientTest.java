package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.client.BossCutscene;
import com.steelandblood.entity.KeeperEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.OctoAnim;
import com.steelandblood.entity.OctopusEntity;
import com.steelandblood.entity.PlankEntity;
import com.steelandblood.entity.SailorEntity;
import com.steelandblood.entity.UmbrellaEntity;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.DrainArena;
import com.steelandblood.world.KeeperArena;

/** Lago Fundo: mapa, Faroleiro, lanterna, Polvo do Ralo, corrente, tábuas e mobs. */
public class LakeClientTest implements FabricClientGameTest {
	private static final BlockPos DRAIN = new BlockPos(706, 63, 184);
	private static final BlockPos RING = new BlockPos(666, 65, 106);
	private static final Vec3 HOME = Vec3.atBottomCenterOf(DRAIN);
	private static final Vec3 SAND = Vec3.atBottomCenterOf(RING);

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
			client.options.renderDistance().set(12);
		});
		context.waitTicks(100);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(40);
			server.runCommand("gamemode creative @p");
			server.runCommand("execute as @p run sab quadro");
			context.waitTicks(60);
			server.runCommand("execute in sab:quadro run sab banheira abrir");
			scenery();
			jamesCall();
			keeper();
			lantern();
			storm();
			octopus();
			octopusDeath();
			calm();
			recall();
			mobs();
			items();
			respawn();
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

	private static OctopusEntity octo(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.OCTOPUS, boss -> true).get(0);
	}

	private static KeeperEntity keeper(MinecraftServer s) {
		return player(s).level().getEntities(ModEntities.KEEPER, boss -> true).get(0);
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

	// ---------- partes

	private void scenery() {
		server.runCommand("time set 5000");
		server.runCommand("gamerule minecraft:advance_time false");
		server.runCommand("gamerule minecraft:send_command_feedback false");
		server.runCommand("gamemode spectator @p");
		tp(640, 118, 262, 197, 34);
		context.waitTicks(320);
		photo("l01-lago");
		tp(598, 80, 204, 172, 22);
		context.waitTicks(120);
		photo("l02-pato");
		tp(592, 78, 102, 180, 14);
		context.waitTicks(120);
		photo("l03-castelo");
		tp(622, 57, 176, 200, 26);
		context.waitTicks(100);
		photo("l04-recife");
		tp(753, 53, 128, 180, 4);
		context.waitTicks(140);
		photo("l05-templo");
		tp(706, 92, 224, 180, 46);
		context.waitTicks(140);
		photo("l06-arena");
		tp(740, 112, 300, 135, 38);
		context.waitTicks(100);
		photo("l07-james-e-polvo");
		int corals = server.computeOnServer(s -> {
			int total = 0;

			for (BlockPos pos : BlockPos.betweenClosed(600, 25, 150, 630, 61, 180)) {
				var state = player(s).level().getBlockState(pos);
				total += net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("coral") ? 1 : 0;
			}

			return total;
		});
		check("recifes vivos", corals > 200, corals + " blocos");
	}

	/** O Metre Mei apresenta o James, com a piada da salada de fruta. */
	private void jamesCall() {
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(SAND.x, SAND.y, SAND.z + 14.5, 180, -4);
		server.runOnServer(s -> keeper(s).setPassive(true));
		context.waitTicks(45);
		check("o Metre Mei liga perto do James", callActive(), "chamada");
		photo("j01-chamada");
		int[] meme = { -1 };

		for (int i = 0; i < 160 && meme[0] < 7; i++) {
			context.waitTicks(5);
			meme[0] = context.computeOnClient(c -> com.steelandblood.client.MeiCall.line());

			if (meme[0] == 6 && i % 4 == 0) {
				photo("j02-salada");
			}
		}

		context.waitTicks(40);
		photo("j03-habilidade");
		check("conta a piada da salada de fruta", meme[0] == 7, "fala " + meme[0]);
		server.runCommand("effect clear @p");
		context.waitTicks(500);
		check("a chamada termina", !callActive(), "chamada");
		server.runOnServer(s -> keeper(s).setPassive(false));
		restore();
	}

	private boolean callActive() {
		return context.computeOnClient(c -> com.steelandblood.client.MeiCall.active());
	}

	private void begin(int attack) {
		server.runOnServer(s -> keeper(s).begin(attack, player(s)));
	}

	private void keeper() {
		server.runCommand("gamemode spectator @p");
		tp(SAND.x, SAND.y + 9, SAND.z + 17, 180, 34);
		context.waitTicks(120);
		photo("f01-espaco");
		server.runCommand("gamemode creative @p");
		check("sete pedras de pé", server.computeOnServer(s -> KeeperArena.standing(player(s).level(), RING)) == 7, "pedras");
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(player(s).level())
				.withSuppressedOutput(), "summon minecraft:zombie 694 65 260"));
		context.waitTicks(4);
		int intruders = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Mob.class, new AABB(RING).inflate(15),
				m -> !(m instanceof KeeperEntity)).size());
		check("nenhum mob nasce no espaço do Faroleiro", intruders == 0, "achados " + intruders);
		server.runCommand("gamemode survival @p");
		tp(SAND.x, SAND.y, SAND.z + 12, 180, -6);
		context.waitTicks(26);
		check("ele acorda", server.computeOnServer(s -> keeper(s).isLit()), "luz");
		photo("f02-acorda");
		server.runOnServer(s -> keeper(s).setPassive(true));
		context.waitTicks(40);
		Vec3 rock = server.computeOnServer(s -> KeeperArena.center(RING, 0));
		Vec3 behind = SAND.add(rock.subtract(SAND).normalize().scale(10.2));

		// atrás da pedra: protegido até ela quebrar
		stageKeeper(behind);
		begin(KeeperEntity.BEAM);
		outside(true);
		context.waitTicks(50);
		photo("f03-luz");
		check("a pedra protege da luz", health() == 20, "vida " + health());
		context.waitTicks(48);
		check("a luz quebra a pedra em 3 s", !server.computeOnServer(s -> KeeperArena.stands(player(s).level(), RING, 0)), "pedra");
		context.waitTicks(20);
		check("sem pedra, a luz queima", health() < 20, "vida " + health());
		photo("f04-pedra-quebrada");
		context.waitTicks(20);

		// ancorada na pedra: presa
		rock = server.computeOnServer(s -> KeeperArena.center(RING, 1));
		Vec3 dir = rock.subtract(SAND).normalize();
		stageKeeper(SAND.add(dir.scale(13)));
		server.runOnServer(s -> {
			Vec3 at = SAND.add(KeeperArena.center(RING, 1).subtract(SAND).normalize().scale(4));
			keeper(s).snapTo(at.x, at.y, at.z, 0, 0);
			keeper(s).begin(KeeperEntity.SMASH, player(s));
		});
		context.waitTicks(40);
		check("a âncora prende na pedra", server.computeOnServer(s -> keeper(s).animId()) == KeeperEntity.STUCK, "animação");
		check("e a pedra quebra", !server.computeOnServer(s -> KeeperArena.stands(player(s).level(), RING, 1)), "pedra");
		photo("f05-presa");
		context.waitTicks(50);

		// ancorada no jogador
		stageKeeper(SAND.add(0, 0, 3.7));
		begin(KeeperEntity.SMASH);
		context.waitTicks(30);
		check("ancorada tira o dano certo", took(KeeperEntity.ANCHOR_DAMAGE, 1), "vida " + health());
		context.waitTicks(30);

		// puxão, com e sem pedra
		stageKeeper(SAND.add(KeeperArenaDirection(3).scale(10.4)));
		begin(KeeperEntity.AIM);
		context.waitTicks(24);
		photo("f06-ancora-voando");
		context.waitTicks(30);
		check("a pedra vai no lugar do jogador", health() == 20
				&& !server.computeOnServer(s -> KeeperArena.stands(player(s).level(), RING, 3)), "vida " + health());
		stageKeeper(SAND.add(KeeperArenaDirection(0).scale(9)));
		begin(KeeperEntity.AIM);
		context.waitTicks(27);
		photo("f07-puxao");
		context.waitTicks(30);
		check("puxão com beliscão tira o dano certo", took(KeeperEntity.PINCH_DAMAGE, 1), "vida " + health());
		int before = server.computeOnServer(s -> KeeperArena.standing(player(s).level(), RING));
		context.waitTicks(320);
		int after = server.computeOnServer(s -> KeeperArena.standing(player(s).level(), RING));
		check("a maré traz pedra nova", after > before, before + " para " + after);

		// facho chegando, visto dos olhos do jogador
		outside(false);
		stageKeeper(SAND.add(KeeperArenaDirection(4).scale(6)).add(KeeperArenaDirection(6).scale(5)));
		begin(KeeperEntity.BEAM);
		context.waitTicks(16);
		photo("f10-facho");
		context.waitTicks(120);
		outside(true);

		// luta sozinho e morte
		server.runOnServer(s -> keeper(s).setPassive(false));
		boolean[] used = new boolean[10];

		for (int i = 0; i < 60; i++) {
			context.waitTicks(10);
			restore();
			used[server.computeOnServer(s -> keeper(s).animId())] = true;
		}

		check("ele ataca sozinho", (used[3] ? 1 : 0) + (used[4] ? 1 : 0) + (used[6] || used[7] ? 1 : 0) >= 2,
				"luz " + used[3] + ", âncora " + used[4] + ", puxão " + (used[6] || used[7]));
		server.runOnServer(s -> {
			keeper(s).setPassive(true);
			keeper(s).setHealth(1);
		});
		context.waitTicks(8);
		stageKeeper(SAND.add(0, 0, 7));
		server.runOnServer(s -> {
			keeper(s).play(KeeperEntity.IDLE);
			keeper(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 20);
		});
		context.waitTicks(30);
		photo("f08-morte");
		context.waitTicks(40);
		check("o farol acende quando o James cai", server.computeOnServer(s -> {
			for (BlockPos pos : BlockPos.betweenClosed(661, 108, 124, 676, 110, 139)) {
				if (player(s).level().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.SEA_LANTERN)) {
					return true;
				}
			}

			return false;
		}), "apagado");
		check("solta uma lanterna", count(ModItems.KEEPER_LANTERN, SAND, 20) == 1, "lanternas " + count(ModItems.KEEPER_LANTERN, SAND, 20));
		photo("f09-lanterna");
		outside(false);
	}

	private static Vec3 KeeperArenaDirection(int rock) {
		return KeeperArena.center(RING, rock).subtract(SAND).multiply(1, 0, 1).normalize();
	}

	/** Faroleiro no meio e o jogador no lugar dado, olhando para ele. */
	private void stageKeeper(Vec3 at) {
		server.runOnServer(s -> {
			KeeperEntity keeper = keeper(s);
			keeper.getNavigation().stop();
			keeper.play(KeeperEntity.IDLE);
			keeper.snapTo(SAND.x, SAND.y, SAND.z, 0, 0);
		});
		Vec3 way = SAND.subtract(at);
		tp(at.x, at.y, at.z, Math.toDegrees(Math.atan2(way.z, way.x)) - 90, 0);
		context.waitTicks(6);
		server.runOnServer(s -> {
			KeeperEntity keeper = keeper(s);
			keeper.getNavigation().stop();
			keeper.play(KeeperEntity.IDLE);
			keeper.snapTo(SAND.x, SAND.y, SAND.z, 0, 0);
		});
		restore();
	}

	private void lantern() {
		server.runOnServer(s -> player(s).getInventory().clearContent());
		tp(690, 64, 140, 0, 10);
		context.waitTicks(40);
		check("sem lanterna, afunda", where().y < 62.8, "y " + where().y);
		hold(ModItems.KEEPER_LANTERN, true);
		context.waitTicks(40);
		double y = where().y;
		check("com a lanterna, sobe e fica de pé na água", y > 62.88 && y < 63.05, "y " + y);
		context.getInput().holdKeyFor(options -> options.keyUp, 30);
		check("e anda sobre a água", where().z > 143 && where().y > 62.88, "foi até " + where());
		outside(true);
		photo("a01-andando-na-agua");
		outside(false);
		context.getInput().holdKeyFor(options -> options.keyShift, 25);
		check("agachado, mergulha", where().y < 62.7, "y " + where().y);
		context.waitTicks(30);
	}

	private void beginOcto(OctoAnim attack) {
		server.runOnServer(s -> octo(s).begin(attack, player(s)));
	}

	/** Jogador a esta distância do ralo, ao sul, com ou sem lanterna. */
	private void stageOcto(double distance, boolean lantern) {
		hold(lantern ? ModItems.KEEPER_LANTERN : null, true);
		server.runOnServer(s -> octo(s).play(OctoAnim.IDLE));
		tp(HOME.x, HOME.y + 0.1, HOME.z + distance, 180, -8);
		context.waitTicks(8);
		restore();
	}

	private void octopus() {
		hold(null, true);
		server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(player(s).level())
				.withSuppressedOutput(), "summon minecraft:squid 716 62 184"));
		context.waitTicks(5);
		int intruders = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Mob.class, new AABB(DRAIN).inflate(23),
				m -> !(m instanceof OctopusEntity)).size());
		check("nenhum mob nasce na arena do Polvo", intruders == 0, "achados " + intruders);
		check("cinco tábuas", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.PLANK, p -> true).size()) == 5, "tábuas");
		tp(HOME.x, HOME.y + 1, HOME.z + 16, 180, 0);
		context.waitTicks(14);
		check("a cena começa", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		context.waitTicks(12);
		photo("p01-tampa");
		context.waitTicks(66);
		photo("p02-tentaculos");
		context.waitTicks(28);
		photo("p03-olhos");
		context.waitTicks(48);
		photo("p04-rugido");
		context.waitTicks(20);
		photo("p05-nome");
		check("a entrada se fecha", server.computeOnServer(s -> DrainArena.isGateClosed(player(s).level(), DRAIN)), "portão");
		// a vida é medida no instante em que a cena acaba: depois dela a luta já vale
		float unhurt = health();

		for (int i = 0; i < 90 && context.computeOnClient(c -> BossCutscene.active()); i++) {
			unhurt = health();
			context.waitTick();
		}

		check("a cena termina", !context.computeOnClient(c -> BossCutscene.active()), "câmera");
		server.runOnServer(s -> octo(s).setPassive(true));
		check("vida do Polvo", server.computeOnServer(s -> octo(s).getMaxHealth()) == 800, "vida");
		check("ninguém se machuca na cena", unhurt == 20, "vida " + unhurt);

		// corrente em espiral, longe da volta das tábuas
		stageOcto(12.5, false);
		Vec3 a = where();
		context.waitTicks(60);
		Vec3 b = where();
		double turn = Math.toDegrees(Math.atan2(b.z - HOME.z, b.x - HOME.x) - Math.atan2(a.z - HOME.z, a.x - HOME.x));
		double in = a.subtract(HOME).horizontalDistance() - b.subtract(HOME).horizontalDistance();
		check("a corrente leva em espiral", turn > 8 && in > 1, String.format(Locale.ROOT, "girou %.1f graus, entrou %.2f blocos", turn, in));
		stageOcto(11, true);
		a = where();
		context.waitTicks(60);
		b = where();
		check("com a lanterna, não leva", a.distanceTo(b) < 0.3 && b.y > 62.88, "andou " + a.distanceTo(b));
		outside(true);
		photo("p06-luta");

		// veneno: só na água
		// se uma tábua estiver passando ali, ele cai em cima dela e não na água: tenta de novo
		for (int i = 0; i < 5; i++) {
			stageOcto(15, false);
			context.waitTicks(30);

			if (server.computeOnServer(s -> player(s).isInWater())) {
				break;
			}
		}

		photo("p06b-veneno");
		server.runOnServer(s -> System.out.println("SABTEST bioma no ralo " + player(s).level().getBiome(DRAIN.offset(12, -1, 0)).getRegisteredName()));
		boolean venom = server.computeOnServer(s -> {
			var effect = player(s).getEffect(net.minecraft.world.effect.MobEffects.POISON);
			return effect != null && effect.getAmplifier() == 1 && effect.getDuration() <= 100;
		});
		check("a água dá Veneno II", venom && health() < 20, "vida " + health());
		check("a água fica roxa", server.computeOnServer(s -> player(s).level().getBiome(player(s).blockPosition()).getRegisteredName())
				.equals("sab:lago_envenenado"), "bioma");
		hold(ModItems.KEEPER_LANTERN, true);
		context.waitTicks(125);
		check("fora da água, o veneno acaba em 5 s", !server.computeOnServer(s -> player(s).hasEffect(net.minecraft.world.effect.MobEffects.POISON)), "efeito");
		restore();
		context.waitTicks(60);
		check("de pé na água, não envenena", health() == 20, "vida " + health());

		// tampa giratória
		stageOcto(9, true);
		beginOcto(OctoAnim.LID);
		context.waitTicks(40);
		photo("p07-tampa-girando");
		restore();
		context.waitTicks(70);
		check("tampa tira o dano certo por volta", took(OctopusEntity.LID_DAMAGE, 2), "vida " + health());

		// barcada
		stageOcto(10, true);
		beginOcto(OctoAnim.BOAT_NEAR);
		context.waitTicks(9);
		photo("p08-sombra-do-barco");
		context.waitTicks(10);
		photo("p09-barcada");
		check("barcada tira o dano certo", took(OctopusEntity.BOAT_DAMAGE, 1), "vida " + health());
		restore();
		context.waitTicks(80);

		// tinta
		stageOcto(11, true);
		beginOcto(OctoAnim.INK);
		context.waitTicks(56);
		photo("p10-tinta");
		check("tinta tira o dano certo", took(OctopusEntity.INK_DAMAGE, 2), "vida " + health());
		check("a poça deixa lento", server.computeOnServer(s -> player(s).hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS)), "efeito");
		context.waitTicks(20);

		// metade da vida
		stageOcto(12, true);
		server.runOnServer(s -> octo(s).setHealth(390));
		context.waitTicks(42);
		photo("p11-metade");
		context.waitTicks(60);
		check("segunda fase", server.computeOnServer(s -> octo(s).isSecondPhase()), "fase");

		// redemoinho sem e com lanterna
		stageOcto(12, false);
		beginOcto(OctoAnim.WHIRL);
		context.waitTicks(70);
		photo("p12-redemoinho");
		context.waitTicks(70);
		check("redemoinho morde o dano certo", 20 - health() >= OctopusEntity.BITE_DAMAGE - 1, "vida " + health());
		stageOcto(12, true);
		beginOcto(OctoAnim.WHIRL);
		context.waitTicks(20);
		double start = where().subtract(HOME).horizontalDistance();
		context.getInput().holdKeyFor(options -> options.keyDown, 80);
		double end = where().subtract(HOME).horizontalDistance();
		check("com a lanterna, dá para ir contra", end > start - 0.5 && health() == 20,
				String.format(Locale.ROOT, "de %.1f para %.1f blocos, vida %.0f", start, end, health()));
		context.waitTicks(40);

		// onda, parado e pulando
		stageOcto(12, true);
		beginOcto(OctoAnim.WAVE);
		context.waitTicks(28);
		photo("p13-onda");
		context.waitTicks(20);
		check("onda tira o dano certo", took(OctopusEntity.WAVE_DAMAGE, 1), "vida " + health());
		context.waitTicks(20);
		stageOcto(12, true);
		beginOcto(OctoAnim.WAVE);
		context.waitTicks(25);
		context.getInput().holdKeyFor(options -> options.keyJump, 4);
		context.waitTicks(30);
		check("pular livra da onda", health() == 20, "vida " + health());

		// tábua leva o jogador
		hold(null, true);
		Vec3 plank = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.PLANK, p -> true).get(0).position());
		tp(plank.x, plank.y + 0.5, plank.z, 180, 20);
		context.waitTicks(40);
		photo("p14-tabua");
		double gap = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.PLANK, p -> true).stream()
				.mapToDouble(p -> p.position().subtract(player(s).position()).horizontalDistance()).min().orElse(99));
		check("a tábua carrega o jogador", gap < 1.3 && where().y > 62.95, "distância " + gap + ", y " + where().y);

		// a IA usa todos os golpes
		hold(ModItems.KEEPER_LANTERN, true);
		tp(HOME.x, HOME.y + 0.1, HOME.z + 12, 180, 0);
		server.runOnServer(s -> octo(s).setPassive(false));
		java.util.Set<OctoAnim> used = java.util.EnumSet.noneOf(OctoAnim.class);

		for (int i = 0; i < 150 && used.size() < 6; i++) {
			context.waitTicks(10);
			restore();
			used.add(server.computeOnServer(s -> octo(s).anim()));
		}

		check("usa golpes variados", used.size() >= 5, used.toString());
		server.runOnServer(s -> octo(s).setPassive(true));

		// o último golpe ainda está no ar: o jogador não pode morrer aqui, senão o resto do teste perde o polvo
		for (int i = 0; i < 12; i++) {
			context.waitTicks(10);
			restore();
		}
	}

	private int water() {
		return server.computeOnServer(s -> {
			int total = 0;

			for (BlockPos pos : BlockPos.betweenClosed(DRAIN.offset(-16, -3, -16), DRAIN.offset(16, -1, 16))) {
				total += player(s).level().getBlockState(pos).is(Blocks.WATER) ? 1 : 0;
			}

			return total;
		});
	}

	private void octopusDeath() {
		outside(false);
		int full = water();
		stageOcto(13, true);
		server.runOnServer(s -> {
			octo(s).setHealth(1);
			octo(s).hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 20);
		});
		context.waitTicks(20);
		check("cena da morte", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		context.waitTicks(28);
		photo("p15-girando");
		context.waitTicks(46);
		photo("p16-pendurado");
		context.waitTicks(26);
		int dry = water();
		check("a água da arena desce", dry < full / 20, full + " para " + dry);
		context.waitTicks(34);
		photo("p17-tentaculo");
		context.waitTicks(28);
		photo("p18-tampa");
		context.waitTicks(46);
		photo("p19-patinho");
		context.waitTicks(40);
		int back = water();
		check("a água volta", back == full, full + " e " + back);
		check("ele some", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.OCTOPUS, b -> true).isEmpty()), "chefe");
		check("a entrada abre", !server.computeOnServer(s -> DrainArena.isGateClosed(player(s).level(), DRAIN)), "portão");
		check("solta a Tampa e a Corrente", count(ModItems.DRAIN_PLUG, HOME, 26) == 1 && count(ModItems.DRAIN_CHAIN, HOME, 26) == 1,
				count(ModItems.DRAIN_PLUG, HOME, 26) + " e " + count(ModItems.DRAIN_CHAIN, HOME, 26));
		int lost = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(ItemEntity.class, new AABB(HOME, HOME).inflate(5, 16, 5),
				i -> i.getY() < HOME.y - 1.5).size());
		check("nenhum item cai no buraco do ralo", lost == 0, "perdidos " + lost);
		check("a água volta limpa", server.computeOnServer(s -> player(s).level().getBiome(DRAIN.offset(14, 0, 0)).getRegisteredName()).equals("sab:lago"), "bioma");
		context.waitTicks(10);
		photo("p20-depois");
	}

	/** Vai até o desenho, tira foto e toca nele de verdade, com o botão direito. */
	private void touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss boss, double dx, double dz, double yaw, String name) {
		BlockPos at = com.steelandblood.world.BossDrawings.place(boss);
		server.runCommand("gamemode survival @p");
		server.runOnServer(s -> player(s).setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY));
		tp(at.getX() + 0.5 + dx, at.getY(), at.getZ() + 0.5 + dz, yaw, 14);
		context.waitTicks(60);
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

	private float rain() {
		return context.computeOnClient(c -> c.level.getRainLevel(1));
	}

	/** Colunas de chuva em volta do jogador: dentro e fora do lago. */
	private int[] columns() {
		return context.computeOnClient(c -> {
			int[] wet = new int[2];

			for (int dx = -60; dx <= 60; dx += 4) {
				for (int dz = -60; dz <= 60; dz += 4) {
					BlockPos at = c.player.blockPosition().offset(dx, 0, dz);

					if (c.level.getPrecipitationAt(at) != net.minecraft.world.level.biome.Biome.Precipitation.NONE) {
						wet[com.steelandblood.world.Storm.isOver(at.getX(), at.getZ()) ? 0 : 1]++;
					}
				}
			}

			return wet;
		});
	}

	private void storm() {
		server.runCommand("gamemode creative @p");
		server.runCommand("weather clear");
		tp(724, 78, 226, 120, 8);
		context.waitTicks(120);
		check("no Lago Fundo é sempre tempestade", rain() > 0.95F && context.computeOnClient(c -> c.level.isThundering()), "chuva " + rain());
		photo("w1-tempestade");
		int[] wet = columns();
		check("a chuva cai só no lago", wet[0] > 100 && wet[1] == 0, wet[0] + " colunas no lago, " + wet[1] + " fora");
		boolean flash = false;

		for (int i = 0; i < 1600 && !flash; i++) {
			context.waitTick();
			flash = context.computeOnClient(c -> {
				for (var entity : c.level.entitiesForRendering()) {
					if (entity instanceof net.minecraft.world.entity.LightningBolt) {
						return true;
					}
				}

				return false;
			});
		}

		photo("w2-raio-ao-longe");
		check("cai raio ao longe", flash, "");
		tp(400, 110, 400, 180, 10);
		context.waitTicks(100);
		check("fora do lago não chove", rain() < 0.05F, "chuva " + rain());
		tp(HOME.x, HOME.y + 0.1, HOME.z + 15, 180, 0);
		context.waitTicks(100);
		server.runCommand("gamemode survival @p");
		restore();
	}

	private void calm() {
		check("o Polvo morreu: a tempestade acaba", com.steelandblood.world.Storm.isCalm(), "");
		context.waitTicks(190);
		check("e o céu abre", rain() < 0.05F, "chuva " + rain());
		server.runCommand("gamemode creative @p");
		tp(724, 78, 226, 120, 8);
		context.waitTicks(40);
		photo("w3-calmaria");
		server.runCommand("weather thunder");
		context.waitTicks(150);
		check("não chove mais no lago, nem quando chove no mundo", rain() < 0.05F && columns()[0] == 0, "chuva " + rain());
		server.runCommand("weather clear");
		context.waitTicks(140);
	}

	private void recall() {
		outside(false);
		server.runOnServer(s -> player(s).level().getEntitiesOfClass(ItemEntity.class, new AABB(DRAIN).inflate(30)).forEach(ItemEntity::discard));
		touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss.JAMES, 0, 1.6, 180, "z2-james");
		check("James está de volta", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.KEEPER, b -> true).size()) == 1, "chefe");
		server.runOnServer(s -> keeper(s).discard());
		touchDrawing(com.steelandblood.block.BossDrawingBlock.Boss.POLVO, -2.6, 0, -90, "z3-polvo");
		check("o Polvo está de volta", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.OCTOPUS, b -> true).size()) == 1, "chefe");
		hold(ModItems.KEEPER_LANTERN, true);
		tp(HOME.x, HOME.y + 0.1, HOME.z + 15, 180, 0);
		context.waitTicks(14);
		check("com o Polvo de volta, a tempestade volta", !com.steelandblood.world.Storm.isCalm(), "");
		check("chamado de volta, tem a cena", context.computeOnClient(c -> BossCutscene.active()), "câmera");
		photo("z3-polvo-3-cena");
		context.waitTicks(240);
		server.runCommand("gamemode creative @p");
		context.waitTicks(125);
		server.runCommand("gamemode survival @p");
		restore();
		context.waitTicks(14);
		check("na segunda vez, sem cena", !context.computeOnClient(c -> BossCutscene.active())
				&& server.computeOnServer(s -> octo(s).isIntroduced()), "câmera");
		server.runOnServer(s -> octo(s).discard());
		context.waitTicks(10);
	}

	private <T extends Mob> T mob(MinecraftServer s, net.minecraft.world.entity.EntityType<T> type, Vec3 at) {
		ServerLevel level = player(s).level();
		T mob = type.create(level, EntitySpawnReason.COMMAND);
		mob.snapTo(at.x, at.y, at.z, 0, 0);
		mob.setPersistenceRequired();
		level.addFreshEntity(mob);
		return mob;
	}

	private void mobs() {
		// praia a leste do Faroleiro, fora das áreas dos chefes
		Vec3 beach = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();

			for (int x = 712; x < 742; x++) {
				for (int z = 216; z < 236; z++) {
					int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
					boolean flat = true;

					for (int dx = -4; dx <= 4 && flat; dx++) {
						for (int dz = -4; dz <= 4 && flat; dz++) {
							flat = Math.abs(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz) - y) <= 1
									&& level.getFluidState(new BlockPos(x + dx, y - 1, z + dz)).isEmpty();
						}
					}

					if (flat) {
						return new Vec3(x + 0.5, y, z + 0.5);
					}
				}
			}

			return new Vec3(724.5, 66, 222.5);
		});
		log("praia " + beach);
		hold(null, true);
		server.runOnServer(s -> player(s).getInventory().clearContent());
		server.runCommand("gamemode creative @p");
		tp(beach.x, beach.y, beach.z + 4, 180, -4);
		context.waitTicks(80);
		server.runOnServer(s -> {
			player(s).level().getEntities(ModEntities.UMBRELLA, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
			player(s).level().getEntities(ModEntities.SAILOR, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
			mob(s, ModEntities.UMBRELLA, beach.add(-1.6, 1.6, -1)).setNoAi(true);
			mob(s, ModEntities.SAILOR, beach.add(1.5, 0, 0)).setNoAi(true);
		});
		context.waitTicks(20);
		photo("m01-mobs");
		server.runOnServer(s -> {
			player(s).level().getEntities(ModEntities.UMBRELLA, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
			player(s).level().getEntities(ModEntities.SAILOR, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
		});
		server.runCommand("gamemode survival @p");
		restore();
		server.runOnServer(s -> mob(s, ModEntities.UMBRELLA, beach.add(0, 2, -5)).begin(player(s)));
		context.waitTicks(12);
		photo("m02-aviso");
		context.waitTicks(8);
		photo("m03-raio");
		context.waitTicks(4);
		check("raio tira 2,5 corações", health() == 15, "vida " + health());
		server.runOnServer(s -> player(s).level().getEntities(ModEntities.UMBRELLA, m -> true).forEach(net.minecraft.world.entity.Entity::discard));
		restore();
		server.runOnServer(s -> mob(s, ModEntities.SAILOR, beach.add(0, 0, 2.2)));

		for (int i = 0; i < 100 && health() == 20; i++) {
			context.waitTick();
		}

		check("marujo tira 1 coração", health() == 18, "vida " + health());
		photo("m04-marujo");
		boolean safe = server.computeOnServer(s -> {
			SailorEntity sailor = player(s).level().getEntities(ModEntities.SAILOR, m -> true).get(0);
			sailor.hide();
			return true;
		});
		context.waitTicks(20);
		boolean blocked = server.computeOnServer(s -> {
			SailorEntity sailor = player(s).level().getEntities(ModEntities.SAILOR, m -> true).get(0);
			float before = sailor.getHealth();
			sailor.hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 8);
			return sailor.isShut() && sailor.getHealth() == before;
		});
		check("fechado, não leva dano", safe && blocked, "garrafa");
		photo("m05-fechado");
		int[] loot = server.computeOnServer(s -> {
			ServerLevel level = player(s).level();
			int[] out = new int[4];
			LivingEntity umbrella = ModEntities.UMBRELLA.create(level, EntitySpawnReason.COMMAND);
			LivingEntity sailor = ModEntities.SAILOR.create(level, EntitySpawnReason.COMMAND);

			for (int i = 0; i < 1000; i++) {
				umbrella.dropFromLootTable(level, level.damageSources().generic(), true, umbrella.getLootTable().orElseThrow(), stack -> {
					out[0] += stack.is(Items.PRISMARINE_CRYSTALS) ? stack.getCount() : 0;
					out[1] += stack.is(ModItems.STORM_UMBRELLA) ? 1 : 0;
				});
				sailor.dropFromLootTable(level, level.damageSources().generic(), true, sailor.getLootTable().orElseThrow(), stack -> {
					out[2] += stack.is(Items.EXPERIENCE_BOTTLE) ? stack.getCount() : 0;
					out[3] += stack.is(Items.NAUTILUS_SHELL) ? 1 : 0;
				});
			}

			return out;
		});
		check("drops dos mobs", loot[0] > 1700 && loot[1] > 60 && loot[1] < 145 && loot[2] > 1300 && loot[3] > 60 && loot[3] < 145,
				"cristais " + loot[0] + ", guarda-chuvas " + loot[1] + ", XP " + loot[2] + ", conchas " + loot[3]);
		server.runOnServer(s -> player(s).level().getEntities(ModEntities.SAILOR, m -> true).forEach(net.minecraft.world.entity.Entity::discard));

		for (int i = 0; i < 33; i++) {
			context.waitTicks(10);
			restore();
		}

		int born = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.SAILOR, m -> true).size()
				+ player(s).level().getEntities(ModEntities.UMBRELLA, m -> true).size());
		check("os mobs nascem no lago", born > 0, born + " em volta");
		restore();
	}

	private void respawn() {
		server.runCommand("gamemode survival @p");
		server.runCommand("kill @p");
		context.waitTicks(20);
		context.runOnClient(c -> c.player.respawn());
		context.waitTicks(60);
		boolean home = server.computeOnServer(s -> player(s).isAlive()
				&& player(s).level().dimension() == com.steelandblood.world.PaintedKingdom.LEVEL);
		check("quem morre no reino volta na vila", home, "lugar " + where());
		photo("r01-voltou-na-vila");
	}

	private void items() {
		server.runOnServer(s -> {
			player(s).level().getEntities(ModEntities.SAILOR, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
			player(s).level().getEntities(ModEntities.UMBRELLA, m -> true).forEach(net.minecraft.world.entity.Entity::discard);
		});
		// guarda-chuva: cair de 25 blocos sem se machucar
		hold(ModItems.STORM_UMBRELLA, false);
		restore();
		tp(724, 92, 224, 180, 20);
		context.waitTicks(20);
		outside(true);
		photo("i01-guarda-chuva");
		outside(false);
		double height = where().y;
		context.waitTicks(20);
		check("o guarda-chuva faz cair devagar", height - where().y < 4, "desceu " + (height - where().y) + " em 1 s");
		server.runCommand("gamemode creative @p");
		// corrente: puxa um zumbi
		tp(SAND.x, SAND.y, SAND.z + 6, 180, 0);
		context.waitTicks(10);
		server.runCommand("gamemode survival @p");
		hold(ModItems.DRAIN_CHAIN, false);
		server.runOnServer(s -> {
			Mob zombie = net.minecraft.world.entity.EntityTypes.SHEEP.create(player(s).level(), EntitySpawnReason.COMMAND);
			zombie.setCustomName(net.minecraft.network.chat.Component.literal("alvo"));
			zombie.snapTo(SAND.x, SAND.y, SAND.z - 5, 0, 0);
			player(s).level().addFreshEntity(zombie);
		});
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(3);
		photo("i02-corrente");
		context.waitTicks(25);
		double gap = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Mob.class, new AABB(RING).inflate(16),
				m -> m.hasCustomName()).stream().mapToDouble(m -> m.distanceTo(player(s))).min().orElse(99));
		check("a corrente puxa o bicho", gap < 5, "ficou a " + gap + " blocos");
		// itens na mão e na mochila
		server.runOnServer(s -> {
			player(s).getInventory().clearContent();
			player(s).getInventory().setItem(0, new ItemStack(ModItems.KEEPER_LANTERN));
			player(s).getInventory().setItem(1, new ItemStack(ModItems.STORM_UMBRELLA));
			player(s).getInventory().setItem(2, new ItemStack(ModItems.DRAIN_PLUG));
			player(s).getInventory().setItem(3, new ItemStack(ModItems.DRAIN_CHAIN));
		});
		context.waitTicks(10);
		photo("i03-lanterna-na-mao");
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		photo("i04-mochila");
		context.setScreen(() -> null);
		context.waitTicks(5);
	}
}
