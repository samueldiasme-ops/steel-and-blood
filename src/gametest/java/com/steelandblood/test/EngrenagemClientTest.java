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
import com.steelandblood.client.CaveMapScreen;
import com.steelandblood.client.KingdomMapScreen;
import com.steelandblood.world.CaveMap;
import com.steelandblood.world.Cogs;
import com.steelandblood.world.KingdomMap;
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
			trader();
			map();
			kingdomMap();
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

	private net.minecraft.world.entity.npc.villager.Villager villager(MinecraftServer s) {
		return player(s).level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, player(s).getBoundingBox().inflate(12),
				v -> v.entityTags().contains("sab_garimpeiro")).stream().findFirst().orElse(null);
	}

	/** O Garimpeiro vende o mapa por 10 diamantes; o de um mundo antigo também ganha a troca, uma vez só. */
	private void trader() {
		double[][] places = { { 602, 63, 549 }, { 642, 58, 572 }, { 597, 54, 609 }, { 688, 58, 563 }, { 639, 51, 632 }, { 621, 44, 663 }, { 701, 44, 714 },
				{ 697, 47, 644 }, { 732, 44, 655 } };
		int at = server.computeOnServer(s -> (int) Math.floorMod(player(s).level().getSeed(), 9L));
		double[] p = places[at];
		server.runCommand("gamemode spectator @p");
		look(new Vec3(p[0] + 0.5, p[1] + 0.2, p[2] + 2.6), new Vec3(p[0] + 0.5, p[1] + 1.4, p[2] + 0.5));
		context.waitTicks(140);
		check("o Garimpeiro está na caverna", server.computeOnServer(s -> villager(s) != null), "lugar " + at);
		check("o mapa é a primeira troca e custa 10 diamantes", server.computeOnServer(s -> {
			var offer = villager(s).getOffers().get(0);
			return offer.getResult().is(ModItems.CAVE_MAP) && offer.getCostA().is(net.minecraft.world.item.Items.DIAMOND) && offer.getCostA().getCount() == 10;
		}), "trocas " + server.computeOnServer(s -> villager(s).getOffers().size()));
		int total = server.computeOnServer(s -> {
			var offers = villager(s).getOffers();
			offers.remove(0);
			CaveMap.stock(villager(s));
			CaveMap.stock(villager(s));
			return offers.size();
		});
		check("Garimpeiro antigo ganha a troca uma vez só", total == 8, "trocas " + total);
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		server.runCommand("clear @p");
		server.runCommand("give @p minecraft:diamond 12");
		server.runCommand("execute as @e[tag=sab_garimpeiro,limit=1] at @s run tp @p ^ ^ ^1.8 facing entity @s eyes");
		context.waitTicks(60);
		look(server.computeOnServer(s -> player(s).position()), server.computeOnServer(s -> villager(s).getEyePosition()));
		context.waitTicks(20);
		use();
		context.waitTicks(10);
		photo("k0-troca");
		boolean bought = server.computeOnServer(s -> {
			if (!(player(s).containerMenu instanceof net.minecraft.world.inventory.MerchantMenu menu)) {
				return false;
			}

			menu.setSelectionHint(0);
			menu.tryMoveItems(0);
			menu.quickMoveStack(player(s), 2);
			return player(s).getInventory().countItem(ModItems.CAVE_MAP) == 1;
		});
		context.waitTicks(6);
		photo("k1-comprou");
		server.runOnServer(s -> player(s).closeContainer());
		context.waitTicks(4);
		int left = server.computeOnServer(s -> player(s).getInventory().countItem(net.minecraft.world.item.Items.DIAMOND));
		check("dá para comprar o mapa", bought && left == 2, "diamantes que sobraram " + left);
	}

	private boolean isMapOpen() {
		return context.computeOnClient(client -> client.gui.screen() instanceof CaveMapScreen);
	}

	private void map() {
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:night_vision infinite 0 true");
		server.runCommand("clear @p");
		hold(ModItems.CAVE_MAP, false);
		int[][] spots = { { 608, 62, 551, 90 }, { 623, 57, 597, 130 }, { 689, 49, 620, 0 }, { 768, 40, 684, 0 } };

		for (int i = 0; i < spots.length; i++) {
			tp(spots[i][0] + 0.5, spots[i][1] + 1, spots[i][2] + 0.5, spots[i][3], 8);
			context.waitTicks(i == 0 ? 80 : 60);
			photo("m" + i + "0-na-mao");
			use();
			context.waitTicks(6);
			check("clicar abre o mapa (" + i + ")", isMapOpen(), "fechado");
			photo("m" + i + "1-aberto");
			context.runOnClient(client -> client.gui.setScreen(null));
			context.waitTicks(4);
		}

		for (int kind = 0; kind < 4; kind++) {
			int now = kind;
			Vec3 shown = context.computeOnClient(client -> CaveMapScreen.state().spots().get(now));
			check("o mapa marca a de " + NAMES[kind], shown.distanceTo(Cogs.home(kind)) < 0.1, "em " + shown);
		}

		check("a menor está no Poço Seco e a maior na Catedral", CaveMap.nearest(Cogs.home(0).x, Cogs.home(0).z).name().equals("poco")
				&& CaveMap.nearest(Cogs.home(1).x, Cogs.home(1).z).name().equals("mina") && CaveMap.nearest(Cogs.home(2).x, Cogs.home(2).z).name().equals("ninho")
				&& CaveMap.nearest(Cogs.home(3).x, Cogs.home(3).z).name().equals("catedral"), "salas");

		// uma nas costas, uma solta fora do lugar e uma encaixada
		give(0);
		context.waitTicks(10);
		use();
		context.waitTicks(6);
		photo("m50-carregando");
		check("o mapa diz quem carrega", !context.computeOnClient(client -> CaveMapScreen.state().carriers().get(0)).isEmpty(), "ninguém");
		context.runOnClient(client -> client.gui.setScreen(null));
		fit(0, 1);
		context.waitTicks(10);
		give(1);
		server.runCommand("damage @p 8 minecraft:generic");
		context.waitTicks(20);
		hold(ModItems.CAVE_MAP, false);
		look(new Vec3(766, 40, 686), new Vec3(766, 41.6, 680));
		context.waitTicks(10);
		use();
		context.waitTicks(6);
		photo("m60-encaixada-e-solta");
		check("encaixada sai do mapa", context.computeOnClient(client -> (CaveMapScreen.state().bits() & 1) == 1), "bits");
		Vec3 loose = context.computeOnClient(client -> CaveMapScreen.state().spots().get(1));
		check("a que caiu aparece onde está agora", loose.distanceTo(Cogs.home(1)) > 40 && loose.distanceTo(spot(1)) < 0.6, "em " + loose);
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		check("Esc fecha o mapa", !isMapOpen(), "aberto");

		// fora da caverna
		tp(394, 72, 680, 0, 0);
		context.waitTicks(80);
		photo("m70-fora-na-mao");
		use();
		context.waitTicks(6);
		photo("m71-fora-aberto");
		check("fora da caverna ele também abre", isMapOpen(), "fechado");
		context.runOnClient(client -> client.gui.setScreen(null));
		context.runOnClient(client -> client.options.guiScale().set(3));
		context.runOnClient(client -> client.resizeGui());
		tp(608.5, 63, 551.5, 90, 8);
		context.waitTicks(80);
		use();
		context.waitTicks(6);
		photo("m80-tela-grande");
		context.runOnClient(client -> client.gui.setScreen(null));
		context.runOnClient(client -> client.options.guiScale().set(0));
		context.runOnClient(client -> client.resizeGui());
		server.runCommand("clear @p");
		server.runCommand("gamemode creative @p");
		server.runCommand("effect clear @p");
		server.runOnServer(s -> Cogs.reset(player(s).level()));
		context.waitTicks(20);
	}

	/** O mapa do reino inteiro, que a Padeira da vila vende por 5 diamantes. */
	private void kingdomMap() {
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p minecraft:resistance infinite 4 true");
		tp(370.5, 71, 672.6, 180, 4);
		context.waitTicks(160);
		check("a Padeira vende o mapa por 5 diamantes", server.computeOnServer(s -> player(s).level()
				.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, player(s).getBoundingBox().inflate(40)).stream().filter(KingdomMap::isBaker)
				.filter(v -> v.getOffers().get(0).getResult().is(ModItems.KINGDOM_MAP) && v.getOffers().get(0).getCostA().getCount() == 5
						&& v.getOffers().size() == 4).count()) == 1, "sem a troca");
		check("só ela vende", server.computeOnServer(s -> player(s).level()
				.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, player(s).getBoundingBox().inflate(40)).stream()
				.filter(v -> v.getOffers().stream().anyMatch(offer -> offer.getResult().is(ModItems.KINGDOM_MAP))).count()) == 1, "mais gente");
		server.runCommand("clear @p");
		server.runCommand("give @p minecraft:diamond 5");
		use();
		context.waitTicks(10);
		photo("n0-padeira");
		server.runOnServer(s -> player(s).closeContainer());
		hold(ModItems.KINGDOM_MAP, false);
		int[][] spots = { { 390, 72, 690, 180 }, { 300, 90, 560, 60 }, { 580, 72, 515, 0 }, { 640, 90, 290, 180 } };

		for (int i = 0; i < spots.length; i++) {
			tp(spots[i][0] + 0.5, spots[i][1], spots[i][2] + 0.5, spots[i][3], 6);
			context.waitTicks(i == 0 ? 60 : 110);
			photo("n" + (i + 1) + "0-na-mao");
			use();
			context.waitTicks(6);
			check("o mapa do reino abre (" + i + ")", context.computeOnClient(client -> client.gui.screen() instanceof KingdomMapScreen), "fechado");
			photo("n" + (i + 1) + "1-aberto");
			context.runOnClient(client -> client.gui.setScreen(null));
			context.waitTicks(4);
		}

		// Cama e Castelo vencidos: os pontos ficam verdes e a noite troca de nome
		server.runCommand("sab manha");
		server.runCommand("sab brisa");
		context.waitTicks(30);
		use();
		context.waitTicks(6);
		photo("n60-vencidos");
		check("quem foi vencido aparece no mapa", context.computeOnClient(client -> KingdomMapScreen.state().beaten()) == 10 && context.computeOnClient(client ->
				KingdomMapScreen.state().morning()), "bits " + context.computeOnClient(client -> KingdomMapScreen.state().beaten()));
		context.runOnClient(client -> client.gui.setScreen(null));
		server.runCommand("sab noite");
		server.runCommand("sab sol");
		server.runCommand("clear @p");
		server.runCommand("effect clear @p");
		context.waitTicks(20);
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
