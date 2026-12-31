package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.entity.CogEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.Cogs;
import com.steelandblood.world.MapPatch;

/** Engrenagens da Forja: achar, carregar nas costas, errar e acertar os pinos, abrir o portão do Ferreiro. */
public class EngrenagemClientTest implements FabricClientGameTest {
	private static final String[] NAMES = { "ferro", "jade", "cobre", "latao" };
	private static final double[] SPEED = { 0.90, 0.80, 0.65, 0.45 };
	/** Lugar livre e reto para as fotos, na sala do portão. */
	private static final Vec3 ROOM = new Vec3(768.5, 40, 686.5);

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
			client.options.renderDistance().set(8);
			client.options.fov().set(70);
			client.options.gamma().set(1.0);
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
			server.runCommand("gamerule minecraft:keep_inventory true");
			calls();
			rooms();
			machine();
			carrying();
			lifting();
			dropping();
			wrong();
			right();
			after();
			old();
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
		return server.computeOnServer(s -> player(s).position());
	}

	/** Olha de um ponto para outro. */
	private void look(Vec3 feet, Vec3 target) {
		Vec3 way = target.subtract(feet.add(0, 1.62, 0));
		tp(feet.x, feet.y, feet.z, Math.toDegrees(Math.atan2(-way.x, way.z)), -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
	}

	private void use() {
		context.waitTicks(6);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(4);
	}

	private int carried() {
		return server.computeOnServer(s -> Cogs.carried(player(s)));
	}

	private int cogs(int kind) {
		return server.computeOnServer(s -> player(s).level().getEntities(ModEntities.COG, cog -> cog.kind() == kind).size());
	}

	private Vec3 spot(int kind) {
		return server.computeOnServer(s -> Cogs.spot(player(s).level(), kind));
	}

	private void give(int kind) {
		server.runOnServer(s -> Cogs.summon(player(s), kind));
		context.waitTicks(4);
	}

	private void clear() {
		server.runCommand("execute in sab:quadro run kill @e[type=!player,type=!sab:engrenagem,type=!sab:maquina_do_portao,x=768,y=40,z=684,distance=..34]");
	}

	private boolean isShut() {
		return server.computeOnServer(s -> player(s).level().getBlockState(new BlockPos(768, 41, 695)).is(Blocks.BARRIER));
	}

	// ---------- partes

	/** Deixa o Moldureiro falar tudo antes, para o quadro dele não tapar as fotos. */
	private void calls() {
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(ROOM.x, ROOM.y, ROOM.z, 90, 0);
		context.waitTicks(120);
		clear();

		for (int i = 0; i < 150 && (i < 6 || context.computeOnClient(client -> com.steelandblood.client.MeiCall.active())); i++) {
			context.waitTicks(20);
		}

		server.runCommand("effect clear @p");
		server.runCommand("clear @p");
	}

	private void rooms() {
		server.runCommand("gamemode spectator @p");

		for (int kind = 0; kind < 4; kind++) {
			Vec3 home = Cogs.home(kind);
			look(home.add(kind == 2 ? 3.6 : -3.6, 0.2, 3.2), home.add(0, 0.6, 0));
			context.waitTicks(kind == 0 ? 160 : 100);
			photo("a" + kind + "-sala-" + NAMES[kind]);
			check("a engrenagem de " + NAMES[kind] + " está na sala dela", cogs(kind) == 1, "achadas " + cogs(kind));
		}
	}

	private void machine() {
		look(new Vec3(764.5, 41, 685), new Vec3(764.5, 43, 694));
		context.waitTicks(120);
		clear();
		context.waitTicks(30);
		photo("b0-maquina");
		look(new Vec3(768.5, 40.3, 688), new Vec3(766, 43, 694));
		context.waitTicks(20);
		photo("b1-portao-fechado");
		check("o portão começa fechado", isShut(), "vão livre");
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:night_vision infinite 0 true");
		look(new Vec3(768.5, 40, 692), new Vec3(768.5, 41.6, 700));
		context.waitTicks(10);
		context.getInput().holdKeyFor(options -> options.keyUp, 40);
		context.waitTicks(4);
		check("andar contra a grade não passa", where().z < 695.1, "z " + where().z);
		look(new Vec3(763, 40, 691.4), new Vec3(763, 43, 694));
		use();
		photo("b2-faltam");
	}

	private void carrying() {
		server.runCommand("gamemode creative @p");
		server.runOnServer(s -> player(s).getAbilities().flying = false);

		for (int kind = 0; kind < 4; kind++) {
			int now = kind;
			tp(ROOM.x, ROOM.y, ROOM.z, 90, 0);
			context.waitTicks(10);
			give(kind);
			check("a de " + NAMES[kind] + " vai para as costas", carried() == kind && cogs(kind) == 0, "nas costas " + carried());
			double speed = server.computeOnServer(s -> player(s).getSpeed() / 0.1);
			check("velocidade com a de " + NAMES[kind], Math.abs(speed - SPEED[kind]) < 0.02, "" + speed);
			outside(true);
			context.waitTicks(6);
			photo("c" + kind + "0-costas-" + NAMES[now]);
			context.getInput().holdKey(options -> options.keyUp);
			context.waitTicks(kind == 3 ? 14 : 9);
			photo("c" + kind + "1-andando-" + NAMES[now]);
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(3);
			photo("c" + kind + "2-de-frente-" + NAMES[now]);
			context.getInput().releaseKey(options -> options.keyUp);
			outside(false);
			context.waitTicks(6);
			photo("c" + kind + "3-visao-" + NAMES[now]);
			server.runOnServer(s -> Cogs.reset(player(s).level()));
			context.waitTicks(20);
		}

		// andando de lado, o corpo vira e dá para ver o quanto ele se dobra
		for (int kind = 0; kind < 4; kind++) {
			tp(ROOM.x + 1, ROOM.y, ROOM.z, 90, 0);
			give(kind);
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.getInput().holdKey(options -> options.keyLeft);
			context.waitTicks(12);
			photo("c5" + kind + "-de-lado-" + NAMES[kind]);
			context.getInput().releaseKey(options -> options.keyLeft);
			outside(false);
			server.runOnServer(s -> Cogs.reset(player(s).level()));
			context.waitTicks(20);
		}

		// com armadura completa
		server.runCommand("item replace entity @p armor.head with sab:umbrita_helmet");
		server.runCommand("item replace entity @p armor.chest with minecraft:diamond_chestplate");
		server.runCommand("item replace entity @p armor.legs with minecraft:diamond_leggings");
		give(3);
		outside(true);
		context.runOnClient(client -> client.player.setYHeadRot(client.player.getYRot()));
		context.waitTicks(6);
		photo("c40-latao-com-armadura");
		outside(false);
		server.runCommand("clear @p");
		server.runOnServer(s -> Cogs.reset(player(s).level()));
		context.waitTicks(20);
	}

	private void lifting() {
		server.runCommand("gamemode survival @p");
		Vec3 home = Cogs.home(3);
		look(home.add(-1.6, -0.5, 1.4), home.add(0, 0.7, 0));
		context.waitTicks(100);
		use();
		photo("d0-pegou");
		check("clicar pega a engrenagem do apoio", carried() == 3 && cogs(3) == 0, "nas costas " + carried());
		server.runCommand("execute at @p run summon minecraft:pig ~ ~ ~-2 {NoAI:1b,Silent:1b}");
		look(where(), where().add(0, 0.4, -2));
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(4);
		float pig = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, player(s).getBoundingBox().inflate(8)).get(0).getHealth());
		check("não dá para atacar carregando", pig == 10, "vida do porco " + pig);
		photo("d1-sem-atacar");
		server.runCommand("kill @e[type=pig]");
		context.waitTicks(4);
	}

	private void dropping() {
		tp(ROOM.x, ROOM.y, ROOM.z, 0, 60);
		context.waitTicks(80);
		check("teleporte deixa a engrenagem para trás", carried() == -1 && spot(3).distanceTo(ROOM) > 20, "nas costas " + carried() + " em " + spot(3));
		give(2);
		check("só uma por vez", carried() == 2, "" + carried());
		give(1);
		check("a segunda é recusada", carried() == 2, "" + carried());
		restore();
		server.runCommand("damage @p 3 minecraft:generic");
		context.waitTicks(4);
		check("golpe fraco não derruba", carried() == 2, "" + carried());
		context.waitTicks(20);
		server.runCommand("damage @p 8 minecraft:generic");
		context.waitTicks(4);
		photo("e0-caindo");
		context.waitTicks(20);
		check("golpe forte derruba no lugar", carried() == -1 && cogs(2) == 1 && spot(2).distanceTo(ROOM) < 1.5, "em " + spot(2));
		look(ROOM.add(-2.4, 0, -2), ROOM.add(0, 0.3, 0));
		context.waitTicks(6);
		photo("e1-no-chao");
		use();
		check("dá para pegar de novo do chão", carried() == 2, "" + carried());
		tp(ROOM.x - 2, ROOM.y, ROOM.z, 0, 70);
		context.waitTicks(4);
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(4);
		use();
		context.getInput().releaseKey(options -> options.keyShift);
		context.waitTicks(10);
		check("agachar e clicar solta", carried() == -1 && cogs(2) == 1, "" + carried());
		give(0);
		server.runCommand("kill @p");
		context.waitTicks(20);
		context.runOnClient(client -> client.player.respawn());
		context.waitTicks(60);
		check("quem morre deixa a engrenagem onde caiu", carried() == -1 && spot(0).distanceTo(ROOM) < 4, "em " + spot(0));
		double speed = server.computeOnServer(s -> player(s).getSpeed() / 0.1);
		check("quem renasce anda normal", Math.abs(speed - 1) < 0.02, "" + speed);
		tp(ROOM.x, ROOM.y, ROOM.z, 0, 0);
		context.waitTicks(140);
		check("e ela continua lá", cogs(0) == 1, "achadas " + cogs(0));
	}

	/** Vai até a frente da máquina com a engrenagem e clica num pino. */
	private void fit(int kind, int pin) {
		server.runCommand("gamemode survival @p");
		restore();
		tp(763, 40, 691, 0, 0);
		context.waitTicks(6);
		give(kind);
		Vec3 at = Cogs.pin(pin);
		look(new Vec3(at.x + 0.3, 40, 691.6), new Vec3(at.x, at.y, 694));
		use();
	}

	private void wrong() {
		server.runOnServer(s -> Cogs.reset(player(s).level()));
		context.waitTicks(30);
		clear();
		server.runCommand("effect give @p minecraft:night_vision infinite 0 true");
		fit(2, 1);
		photo("f0-tamanho-errado");
		check("peça errada sai das costas e não conta", carried() == -1 && server.computeOnServer(s -> Cogs.bits(player(s).level())) == 0, "" + carried());
		context.waitTicks(9);
		photo("f1-cuspindo");
		context.waitTicks(25);
		photo("f2-no-chao");
		check("a máquina cospe a peça no chão", cogs(2) == 1 && Math.abs(spot(2).y - 40) < 0.1 && spot(2).z < 691, "em " + spot(2));
	}

	private void right() {
		int[] pins = { 1, 2, 3, 4 };

		for (int pin : pins) {
			int kind = Cogs.PIN_COG[pin];
			fit(kind, pin);
			context.waitTicks(4);
			check("a de " + NAMES[kind] + " encaixa", server.computeOnServer(s -> (Cogs.bits(player(s).level()) >> kind & 1) != 0) && carried() == -1, "pino " + pin);
			server.runCommand("gamemode spectator @p");
			look(new Vec3(764.5, 41, 685), new Vec3(764.5, 43, 694));
			context.waitTicks(pin == 4 ? 1 : 4);
			photo("g" + pin + "-pino");
		}

		for (int i = 0; i < 5; i++) {
			context.waitTicks(14);
			photo("h" + i + "-girando");
		}

		context.waitTicks(50);
		photo("h9-aberto");
		check("o portão abriu", !isShut() && server.computeOnServer(s -> Cogs.isOpen(player(s).level())), "barreiras");
		server.runCommand("gamemode survival @p");
		look(new Vec3(768.5, 40, 692), new Vec3(768.5, 41.6, 705));
		context.waitTicks(10);
		context.getInput().holdKeyFor(options -> options.keyUp, 40);
		context.waitTicks(4);
		check("agora dá para passar", where().z > 698, "z " + where().z);
	}

	private void after() {
		server.runCommand("gamemode spectator @p");
		tp(394, 90, 680, 0, 0);
		context.waitTicks(260);
		check("longe, a máquina some da memória", server.computeOnServer(s -> player(s).level().getEntities(ModEntities.COG_MACHINE, m -> true).size()) == 0, "ainda lá");
		look(new Vec3(764, 41, 684), new Vec3(766, 43, 694));
		context.waitTicks(200);
		photo("i0-voltou-aberto");
		check("de volta, o portão continua aberto e só há uma máquina", !isShut() && server.computeOnServer(s ->
				player(s).level().getEntities(ModEntities.COG_MACHINE, m -> true).size()) == 1, "fechado");
	}

	/** Mundo de antes desta versão: a parede e os apoios aparecem sozinhos. */
	private void old() {
		server.runOnServer(s -> {
			var level = player(s).level();
			Cogs.reset(level);
			BlockPos.betweenClosed(new BlockPos(758, 40, 694), new BlockPos(764, 46, 694)).forEach(pos ->
					level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2));
			MapPatch.forget(level);
		});
		boolean back = false;

		for (int i = 0; i < 40 && !back; i++) {
			context.waitTicks(20);
			back = server.computeOnServer(s -> !player(s).level().getBlockState(new BlockPos(760, 42, 694)).is(Blocks.DIRT)) && isShut();
		}

		context.waitTicks(40);
		photo("j0-mundo-antigo");
		check("mundo antigo ganha a máquina e o portão fechado", back && server.computeOnServer(s ->
				player(s).level().getEntities(ModEntities.COG_MACHINE, m -> true).size()) == 1, "parede " + back);
		server.runCommand("gamemode survival @p");
		tp(768.5, 40, 696.6, 180, 0);
		context.waitTicks(30);
		check("quem estava do lado de dentro sai", where().z < 694, "z " + where().z);
	}
}
