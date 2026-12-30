package com.steelandblood.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.block.DreamPaintingBlock;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.client.MeiCall;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.MoldureiroEntity;
import com.steelandblood.world.PaintedKingdom;
import com.steelandblood.world.PainterVillage;

/** O Moldureiro numa vila de verdade: a casa, a conversa, o pagamento e o quadro que se atravessa. */
public class MoldureiroClientTest implements FabricClientGameTest {
	private final List<String> failures = new ArrayList<>();
	private ClientGameTestContext context;
	private TestServerContext server;
	private BlockPos door;
	private Direction facing;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.renderDistance().set(10);
			client.options.fov().set(70);
			client.options.languageCode = "pt_br";
			client.getLanguageManager().setSelected("pt_br");
			client.reloadResourcePacks();
		});
		context.waitTicks(100);
		context.waitTicks(40);

		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setSeed("20261230");
			settings.setAllowCommands(true);
		}).create()) {
			server = world.getServer();
			context.waitTicks(60);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:show_advancement_messages false");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("weather clear");
			server.runCommand("time set 2500");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @p");
			server.runCommand("execute as @p at @s run sab moldureiro");

			if (house(0, "comando")) {
				photos("v");
				meeting();
				painting();
				sturdy();
				villages();
			}
		}

		System.out.println("SABTEST FIM falhas=" + failures.size());

		if (!failures.isEmpty()) {
			throw new AssertionError(String.join("; ", failures));
		}
	}

	private void check(String name, boolean ok, String detail) {
		System.out.println("SABTEST " + (ok ? "OK    " : "FALHA ") + name + " (" + detail + ")");

		if (!ok) {
			failures.add(name + " " + detail);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	/** Espera a casa aparecer além das que já existem. */
	private boolean house(int known, String where) {
		for (int i = 0; i < 90; i++) {
			context.waitTicks(20);
			int count = server.computeOnServer(s -> PainterVillage.all(s.overworld()).size());

			if (count > known) {
				server.runOnServer(s -> {
					BlockPos here = player(s).blockPosition();
					PainterVillage.House house = PainterVillage.all(s.overworld()).stream()
							.min(java.util.Comparator.comparingDouble(h -> h.door().distSqr(here))).orElseThrow();
					door = house.door();
					facing = house.facing();
				});
				check("casa na vila: " + where, true, door + " " + facing + " em " + i + " s");
				context.waitTicks(40);
				floating(where);
				return true;
			}
		}

		check("casa na vila: " + where, false, "não apareceu em 90 s");
		return false;
	}

	/** Nada pode ficar solto no ar em volta da casa: nem copa de árvore, nem pedaço de telhado. */
	private void floating(String where) {
		List<BlockPos> loose = server.computeOnServer(s -> {
			var level = s.overworld();
			int r = 30;
			int low = door.getY() - 8;
			int high = door.getY() + 40;
			java.util.Set<BlockPos> solid = new java.util.HashSet<>();
			java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();

			for (BlockPos pos : BlockPos.betweenClosed(door.getX() - r, low, door.getZ() - r, door.getX() + r, high, door.getZ() + r)) {
				var state = level.getBlockState(pos);

				if (!state.isAir()) {
					BlockPos at = pos.immutable();
					solid.add(at);

					if (at.getY() == low || Math.abs(at.getX() - door.getX()) == r || Math.abs(at.getZ() - door.getZ()) == r) {
						queue.add(at);
					}
				}
			}

			solid.removeAll(queue);

			while (!queue.isEmpty()) {
				BlockPos at = queue.poll();

				for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
					if (solid.remove(near)) {
						queue.add(near.immutable());
					}
				}
			}

			// na beirada da área olhada, o apoio pode estar do lado de fora
			solid.removeIf(at -> Math.abs(at.getX() - door.getX()) > r - 3 || Math.abs(at.getZ() - door.getZ()) > r - 3);
			return new ArrayList<>(solid);
		});
		String what = loose.isEmpty() ? "" : server.computeOnServer(s -> loose.stream().limit(6)
				.map(pos -> pos.toShortString() + " " + s.overworld().getBlockState(pos).getBlock()).toList().toString());
		check("nada flutuando: " + where, loose.isEmpty(), loose.size() + " soltos " + what);
	}

	/** Coordenada do desenho da casa (porta em 8, 1, 0) para o mundo. */
	private Vec3 at(double x, double y, double z) {
		double dx = x - 8.5;
		double dz = z - 0.5;
		Direction right = facing.getCounterClockWise();
		return new Vec3(door.getX() + 0.5 + right.getStepX() * dx + facing.getStepX() * dz, door.getY() - 1 + y,
				door.getZ() + 0.5 + right.getStepZ() * dx + facing.getStepZ() * dz);
	}

	private void go(double x, double y, double z, float yaw, float pitch) {
		Vec3 p = at(x, y, z);
		server.runCommand(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @p %.3f %.3f %.3f %.1f %.1f", p.x,
				p.y, p.z, yaw + facing.toYRot(), pitch));
	}

	private void look(String name, double x, double y, double z, float yaw, float pitch) {
		go(x, y, z, yaw, pitch);
		context.waitTicks(25);
		context.takeScreenshot(name);
	}

	private void photos(String name) {
		server.runCommand("gamemode spectator @p");
		context.waitTicks(100);
		look(name + "1-frente", 8.5, 5, 25, 180, 0);
		look(name + "2-lado", 34, 10, 14, 122, 12);
		look(name + "3-outro-lado", -16, 9, 12, -128, 8);
		look(name + "4-costas", 24, 12, -28, 35, 14);
		look(name + "5-alto", 8.5, 42, 46, 180, 38);
		look(name + "6-rua", 8.5, 14, -22, 0, 24);
		look(name + "7-sala", 11.6, 1.3, -2.6, 148, 6);
		look(name + "8-sala", 5.4, 1.4, -8.2, -40, 8);
		look(name + "9-sotao", 11.5, 5.2, -3, 135, 6);
	}

	private int entities(EntityType<?> type) {
		return server.computeOnServer(s -> {
			int n = 0;

			for (var entity : s.overworld().getAllEntities()) {
				n += entity.getType() == type ? 1 : 0;
			}

			return n;
		});
	}

	private int has(Item item) {
		return server.computeOnServer(s -> {
			int n = 0;

			for (int i = 0; i < player(s).getInventory().getContainerSize(); i++) {
				var stack = player(s).getInventory().getItem(i);
				n += stack.is(item) ? stack.getCount() : 0;
			}

			return n;
		});
	}

	private MoldureiroEntity framer(MinecraftServer s) {
		return (MoldureiroEntity) s.overworld().getEntities(ModEntities.FRAMER, e -> true).stream()
				.min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player(s)))).orElseThrow();
	}

	private int anim() {
		return server.computeOnServer(s -> framer(s).anim());
	}

	private void click() {
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(14);
	}

	private void meeting() {
		check("um Moldureiro só", entities(ModEntities.FRAMER) == 1, entities(ModEntities.FRAMER) + "");
		server.runCommand("gamemode survival @p");
		server.runCommand("clear @p");
		// parado na frente dele, olhando para o rosto
		go(6.2, 1, -3.4, 173, -2);
		context.waitTicks(30);
		check("ele acena para quem chega", anim() == MoldureiroEntity.WAVE, "gesto " + anim());
		context.takeScreenshot("m1-aceno");
		click();
		check("a conversa abre no primeiro clique", context.computeOnClient(client -> MeiCall.active()), "");
		context.waitTicks(80);
		context.takeScreenshot("m2-conversa");
		check("ele gesticula enquanto fala", anim() == MoldureiroEntity.TALK, "gesto " + anim());
		context.waitTicks(560);
		context.takeScreenshot("m3-pedido");
		check("a legenda chega ao pedido", context.computeOnClient(client -> MeiCall.line()) == 6,
				"linha " + context.computeOnClient(client -> MeiCall.line()));
		context.waitTicks(260);
		check("a conversa termina", !context.computeOnClient(client -> MeiCall.active()), "");
		server.runCommand("give @p gold_ingot 9");
		server.runCommand("give @p iron_ingot 3");
		context.waitTicks(10);
		click();
		context.takeScreenshot("m4-falta");
		check("com 9 de ouro e 3 de ferro ele não aceita", has(Items.GOLD_INGOT) == 9 && has(Items.IRON_INGOT) == 3
				&& has(ModBlocks.DREAM_PAINTING.asItem()) == 0, has(Items.GOLD_INGOT) + " ouro " + has(Items.IRON_INGOT) + " ferro");
		server.runCommand("give @p gold_ingot 5");
		server.runCommand("give @p iron_ingot 4");
		context.waitTicks(10);
		click();
		check("ele cobra 10 de ouro e 5 de ferro", has(Items.GOLD_INGOT) == 4 && has(Items.IRON_INGOT) == 2,
				"sobrou " + has(Items.GOLD_INGOT) + " ouro " + has(Items.IRON_INGOT) + " ferro");
		context.waitTicks(100);
		context.takeScreenshot("m5-martelo");
		context.waitTicks(40);
		context.takeScreenshot("m6-entrega");
		context.waitTicks(50);
		check("o jogador recebe um quadro", has(ModBlocks.DREAM_PAINTING.asItem()) == 1, has(ModBlocks.DREAM_PAINTING.asItem()) + "");
		context.takeScreenshot("m7-recebido");
		click();
		check("clicar de novo não dá outro", has(ModBlocks.DREAM_PAINTING.asItem()) == 1, has(ModBlocks.DREAM_PAINTING.asItem()) + "");
		// o desenho sem moldura não leva a lugar nenhum
		go(8.5, 1, -7.4, 180, 0);
		context.getInput().holdKeyFor(options -> options.keyUp, 40);
		context.waitTicks(5);
		context.takeScreenshot("m8-desenho");
		check("sem moldura não entra", server.computeOnServer(s -> player(s).level() == s.overworld()), "");
	}

	private int parts(BlockPos around) {
		return server.computeOnServer(s -> {
			int n = 0;

			for (BlockPos pos : BlockPos.betweenClosed(around.offset(-4, -4, -4), around.offset(4, 4, 4))) {
				n += s.overworld().getBlockState(pos).is(ModBlocks.DREAM_PAINTING) ? 1 : 0;
			}

			return n;
		});
	}

	private int dropped() {
		return server.computeOnServer(s -> {
			int n = 0;

			for (var entity : s.overworld().getAllEntities()) {
				if (entity instanceof net.minecraft.world.entity.item.ItemEntity item
						&& item.getItem().is(ModBlocks.DREAM_PAINTING.asItem())) {
					n += item.getItem().getCount();
				}
			}

			return n;
		});
	}

	/** Uma parede de tábuas no alto, longe de tudo, com chão de grama na frente. */
	private void painting() {
		BlockPos b = BlockPos.containing(at(8.5, 60, 60));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:grass_block", b.getX() - 6, b.getY() - 1, b.getZ() - 1,
				b.getX() + 6, b.getY() - 1, b.getZ() + 9));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:spruce_planks", b.getX() - 3, b.getY(), b.getZ() - 1,
				b.getX() + 3, b.getY() + 4, b.getZ() - 1));
		String tp = "tp @p " + (b.getX() + 0.5) + " " + b.getY() + " ";
		// parede com um buraco: não cabe
		server.runCommand(String.format("setblock %d %d %d minecraft:air", b.getX(), b.getY() + 2, b.getZ() - 1));
		server.runCommand(tp + (b.getZ() + 3.5) + " 180 18");
		server.runCommand("item replace entity @p weapon.mainhand with sab:dream_painting");
		context.waitTicks(30);
		click();
		check("sem parede livre ele não pendura", parts(b) == 0 && has(ModBlocks.DREAM_PAINTING.asItem()) >= 1, parts(b) + " partes");
		server.runCommand(String.format("setblock %d %d %d minecraft:spruce_planks", b.getX(), b.getY() + 2, b.getZ() - 1));
		server.runCommand("clear @p");
		server.runCommand("item replace entity @p weapon.mainhand with sab:dream_painting");
		context.waitTicks(10);
		click();
		check("pendurado inteiro", parts(b) == 9 && has(ModBlocks.DREAM_PAINTING.asItem()) == 0, parts(b) + " partes, item "
				+ has(ModBlocks.DREAM_PAINTING.asItem()));
		server.runCommand(tp + (b.getZ() + 4.5) + " 180 -2");
		context.waitTicks(20);
		context.takeScreenshot("q1-quadro");
		server.runCommand("tp @p " + (b.getX() + 3.6) + " " + b.getY() + " " + (b.getZ() + 2.6) + " 142 -4");
		context.waitTicks(20);
		context.takeScreenshot("q2-quadro-lado");
		server.runCommand(tp + (b.getZ() + 2.5) + " 180 0");
		context.waitTicks(10);
		check("perto não basta", server.computeOnServer(s -> player(s).level() == s.overworld()), "");
		context.getInput().holdKey(options -> options.keyUp);

		for (int i = 0; i < 100 && server.computeOnServer(s -> player(s).level() == s.overworld()); i++) {
			context.waitTick();

			if (i == 14) {
				context.takeScreenshot("q3-atravessando");
			}
		}

		context.getInput().releaseKey(options -> options.keyUp);
		check("andar contra a tela leva ao reino", server.computeOnServer(s -> player(s).level().dimension() == PaintedKingdom.LEVEL), "");
		context.waitTicks(120);
		context.takeScreenshot("q4-reino");
		server.runCommand("execute as @p at @s run sab quadro");
		context.waitTicks(60);
		String back = server.computeOnServer(s -> player(s).position() + " " + player(s).getYRot());
		check("na volta sai na frente do quadro, de costas para ele", server.computeOnServer(s -> player(s).level() == s.overworld()
				&& player(s).position().distanceTo(new Vec3(b.getX() + 0.5, b.getY(), b.getZ() + 1.5)) < 0.6
				&& Math.abs(net.minecraft.util.Mth.wrapDegrees(player(s).getYRot())) < 2), back);
		context.waitTicks(60);
		check("e não é puxado de novo", server.computeOnServer(s -> player(s).level() == s.overworld()), "");
		context.takeScreenshot("q5-volta");

		// quebrar um canto derruba tudo e devolve um item só
		server.runOnServer(s -> player(s).gameMode.destroyBlock(corner(s, b)));
		context.waitTicks(4);
		check("quebrar um pedaço derruba o quadro inteiro", parts(b) == 0, parts(b) + " partes");
		check("e devolve um item só", dropped() + has(ModBlocks.DREAM_PAINTING.asItem()) == 1,
				dropped() + " no chão, " + has(ModBlocks.DREAM_PAINTING.asItem()) + " na bolsa");
		server.runCommand("kill @e[type=item]");
		server.runCommand("clear @p");
		server.runCommand(tp + (b.getZ() + 3.5) + " 180 18");
		server.runCommand("item replace entity @p weapon.mainhand with sab:dream_painting");
		context.waitTicks(20);
		click();
		int hung = parts(b);
		server.runCommand(String.format("setblock %d %d %d minecraft:air", b.getX() + 1, b.getY() + 1, b.getZ() - 1));
		context.waitTicks(4);
		check("sem a parede o quadro cai", hung == 9 && parts(b) == 0, hung + " -> " + parts(b));
		check("e também devolve um só", dropped() + has(ModBlocks.DREAM_PAINTING.asItem()) == 1, dropped() + "");
		server.runCommand("kill @e[type=item]");
		server.runCommand("clear @p");

		// perdeu o quadro: agachado, ele faz outro de graça
		go(6.2, 1, -3.4, 173, -2);
		context.waitTicks(30);
		click();
		context.takeScreenshot("m9-perdeu");
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(5);
		click();
		context.getInput().releaseKey(options -> options.keyShift);
		context.waitTicks(100);
		check("quem perdeu ganha outro", has(ModBlocks.DREAM_PAINTING.asItem()) == 1, has(ModBlocks.DREAM_PAINTING.asItem()) + "");
	}

	private static BlockPos corner(MinecraftServer s, BlockPos b) {
		for (BlockPos pos : BlockPos.betweenClosed(b.offset(-3, 0, 0), b.offset(3, 4, 0))) {
			var state = s.overworld().getBlockState(pos);

			if (state.is(ModBlocks.DREAM_PAINTING) && state.getValue(DreamPaintingBlock.PART) == 8) {
				return pos.immutable();
			}
		}

		throw new IllegalStateException("quadro sumiu");
	}

	/** Ninguém tira o Moldureiro do lugar, e a vila não ganha outra casa quando carrega de novo. */
	private void sturdy() {
		server.runOnServer(s -> {
			MoldureiroEntity framer = framer(s);
			framer.hurtServer(s.overworld(), framer.damageSources().playerAttack(player(s)), 100);
			framer.hurtServer(s.overworld(), framer.damageSources().lava(), 100);
			framer.teleportTo(framer.getX() + 1.5, framer.getY(), framer.getZ() + 1);
		});
		context.waitTicks(60);
		check("ninguém machuca nem empurra o Moldureiro", server.computeOnServer(s -> framer(s).getHealth() == framer(s).getMaxHealth()
				&& framer(s).homePos().equals(framer(s).blockPosition())), "");
		server.runCommand("gamemode spectator @p");
		server.runCommand("tp @p ~3000 200 ~");
		context.waitTicks(200);
		check("longe, ele descarrega", entities(ModEntities.FRAMER) == 0, entities(ModEntities.FRAMER) + "");
		int before = server.computeOnServer(s -> PainterVillage.all(s.overworld()).size());
		server.runCommand("execute as @p at @s run sab moldureiro");
		context.waitTicks(200);
		server.runCommand("tp @p " + door.getX() + " " + (door.getY() + 10) + " " + door.getZ());
		context.waitTicks(200);
		int near = server.computeOnServer(s -> (int) PainterVillage.all(s.overworld()).stream()
				.filter(house -> house.door().distSqr(door) < 200 * 200).count());
		int framers = server.computeOnServer(s -> s.overworld().getEntities(ModEntities.FRAMER,
				e -> e.distanceToSqr(Vec3.atCenterOf(door)) < 60 * 60).size());
		check("a vila continua com uma casa e um Moldureiro", near == 1 && framers == 1, near + " casa(s), " + framers
				+ " Moldureiro(s), " + before + " no mundo");
	}

	private void villages() {
		for (String kind : new String[] { "desert", "savanna", "snowy", "taiga" }) {
			int known = server.computeOnServer(s -> PainterVillage.all(s.overworld()).size());
			BlockPos found = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				var key = ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace("village_" + kind));
				var pair = level.getChunkSource().getGenerator().findNearestMapStructure(level,
						HolderSet.direct(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key)),
						player(s).blockPosition(), 100, false);
				return pair == null ? null : pair.getFirst();
			});

			if (found == null) {
				System.out.println("SABTEST OK    sem vila " + kind + " por perto");
				continue;
			}

			server.runCommand("gamemode spectator @p");
			server.runCommand("tp @p " + found.getX() + " 130 " + found.getZ());
			context.waitTicks(20);
			int y = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING, found.getX(), found.getZ()));
			server.runCommand("tp @p " + found.getX() + " " + (y + 20) + " " + found.getZ());

			if (house(known, kind)) {
				go(8.5, 30, 20, 180, 20);
				context.waitTicks(100);
				look("w-" + kind + "1", 28, 8, 22, 140, 6);
				look("w-" + kind + "2", 8.5, 34, 42, 180, 36);
				look("w-" + kind + "3", -14, 9, -26, -35, 8);
			}
		}

		check("a casa tem as portas certas", server.computeOnServer(s -> s.overworld().getBlockState(door).is(Blocks.SPRUCE_DOOR)), door + "");
	}
}
