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
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import com.steelandblood.client.MeiCall;
import com.steelandblood.client.RackScreen;
import com.steelandblood.client.SewingScreen;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.TailorEntity;
import com.steelandblood.item.Accessory;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.Atelier;

/** A casa de telhado de cobertor, as duas telas de troca, o espaço de acessório e o sol do deserto. */
public class AtelieClientTest implements FabricClientGameTest {
	private static final BlockPos HOUSE = new BlockPos(260, 66, 617);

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
			house();
			sewing();
			rack();
			slot();
			sun();
			hats();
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

	private static ItemStack hat(MinecraftServer s) {
		return Accessory.get(player(s));
	}

	private int blankets() {
		return server.computeOnServer(s -> Atelier.blankets(player(s)));
	}

	private void cursor(double x, double y) {
		double scale = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
		context.getInput().setCursorPos(x * scale, y * scale);
	}

	private void clickAt(double x, double y) {
		cursor(x, y);
		context.waitTicks(1);
		context.getInput().pressMouse(0);
		context.waitTicks(2);
	}

	private double[] corner() {
		return context.computeOnClient(client -> new double[] { (client.getWindow().getGuiScaledWidth() - 320) / 2,
				(client.getWindow().getGuiScaledHeight() - 180) / 2 });
	}

	private <T> boolean open(Class<T> screen) {
		return context.computeOnClient(client -> screen.isInstance(client.gui.screen()));
	}

	// ---------- partes

	private void house() {
		server.runCommand("gamemode spectator @p");
		tp(HOUSE.getX() + 25, 78, HOUSE.getZ() + 30, 138, 20);
		context.waitTicks(240);
		photo("a1-casa");
		tp(HOUSE.getX() - 12, 74, HOUSE.getZ() + 24, -140, 14);
		context.waitTicks(60);
		photo("a2-casa-esquerda");
		int count = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.TAILOR, t -> true).size());
		check("os três moram na casa", count == 3, "achados " + count);
		tp(HOUSE.getX() + 8.5, 68.5, HOUSE.getZ() + 9.6, 180, 16);
		context.waitTicks(40);
		photo("a3-por-dentro");
		tp(HOUSE.getX() + 8, 67.2, HOUSE.getZ() + 7.2, 98, 4);
		context.waitTicks(20);
		photo("a4-carretel");
		tp(HOUSE.getX() + 8.6, 67.2, HOUSE.getZ() + 7.2, -104, 0);
		context.waitTicks(20);
		photo("a5-cabideiro");
		tp(HOUSE.getX() + 9.6, 67, HOUSE.getZ() + 8, -152, 4);
		context.waitTicks(20);
		photo("a6-dona-linha");

		// mundo antigo: a casa aparece no lugar da mata
		server.runOnServer(s -> {
			var level = player(s).level();
			level.getEntities(ModEntities.TAILOR, t -> true).forEach(net.minecraft.world.entity.Entity::discard);
			BlockPos.betweenClosed(HOUSE.offset(1, 0, 1), HOUSE.offset(15, 4, 10)).forEach(pos ->
					level.setBlock(pos, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2));
			com.steelandblood.world.MapPatch.forget(level);
		});
		int left = 1;

		for (int i = 0; i < 40 && left > 0; i++) {
			context.waitTicks(20);
			left = server.computeOnServer(s -> com.steelandblood.world.MapPatch.pending(player(s).level()));
		}

		context.waitTicks(60);
		int again = server.computeOnServer(s -> player(s).level().getEntities(ModEntities.TAILOR, t -> true).size());
		check("mundo antigo ganha a casa e os três", left == 0 && again == 3 && server.computeOnServer(s -> player(s).level()
				.getBlockState(HOUSE.offset(8, 1, 6)).isAir()), left + " pendentes e " + again);
	}

	private void talk(double x, double z, float yaw) {
		tp(HOUSE.getX() + x, HOUSE.getY(), HOUSE.getZ() + z, yaw, 6);
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(12);
	}

	private void sewing() {
		server.runCommand("gamemode survival @p");
		server.runCommand("clear @p");
		talk(9.6, 6.6, -150);
		photo("b0-dona-linha-fala");
		talk(4.4, 6.5, 90);
		check("o Carretel abre a mesa de costura", open(SewingScreen.class), "tela");
		context.waitTicks(20);
		photo("b1-mesa-sem-cobertor");
		double[] c = corner();
		clickAt(c[0] + 20 + 3 * 33 + 15, c[1] + 135);
		double[] at = context.computeOnClient(client -> ((SewingScreen) client.gui.screen()).scissors(0));
		cursor(at[0] + 4, at[1]);
		context.getInput().holdMouse(0);
		cut(6);
		context.getInput().releaseMouse(0);
		check("sem cobertor a tesoura não corta", context.computeOnClient(client -> ((SewingScreen) client.gui.screen()).progress()) == 0, "corte");
		server.runCommand("give @p sab:patchwork_blanket 1");
		context.waitTicks(6);
		cursor(at[0] + 4, at[1]);
		context.getInput().holdMouse(0);
		context.waitTicks(1);
		cut(20);
		photo("b2-cortando");
		// fora da linha ela para, sem perder o que já foi cortado
		float before = context.computeOnClient(client -> ((SewingScreen) client.gui.screen()).progress());
		cursor(c[0] + 90, c[1] + 70);
		context.waitTicks(3);
		context.getInput().releaseMouse(0);
		photo("b3-saiu-da-linha");
		float after = context.computeOnClient(client -> ((SewingScreen) client.gui.screen()).progress());
		check("sair da linha só para a tesoura", before > 0.1F && Math.abs(before - after) < 0.01F && blankets() == 1, before + " e " + after);
		at = context.computeOnClient(client -> ((SewingScreen) client.gui.screen()).scissors(0));
		cursor(at[0] + 2, at[1]);
		context.getInput().holdMouse(0);
		context.waitTicks(1);
		cut(120);
		check("cortou tudo", context.computeOnClient(client -> ((SewingScreen) client.gui.screen()).isSewing()), "costura");
		context.getInput().releaseMouse(0);
		context.waitTicks(20);
		photo("b4-costurando");
		context.waitTicks(40);
		photo("b5-pronto");
		check("ganhou o boné de hélice, já na cabeça", server.computeOnServer(s -> hat(s).is(ModItems.HATS.get(8))), "acessório");
		check("custou um cobertor", blankets() == 0, "sobraram " + blankets());
		context.setScreen(() -> null);
		context.waitTicks(4);
	}

	/** Leva o mouse pela linha, um pedaço por vez. */
	private void cut(int steps) {
		for (int i = 0; i < steps; i++) {
			if (context.computeOnClient(client -> !(client.gui.screen() instanceof SewingScreen sewing) || sewing.isSewing())) {
				return;
			}

			double[] at = context.computeOnClient(client -> ((SewingScreen) client.gui.screen()).scissors(9));
			cursor(at[0], at[1]);
			context.waitTicks(1);
		}
	}

	private void rack() {
		server.runCommand("give @p sab:patchwork_blanket 1");
		talk(10.8, 8.4, -98);
		check("o Cabideiro abre a tela dele", open(RackScreen.class), "tela");
		context.waitTicks(20);
		photo("c1-cabideiro");
		double[] c = corner();
		clickAt(c[0] + 297, c[1] + 79);
		context.waitTicks(3);
		photo("c2-girando");
		context.waitTicks(16);
		context.getInput().scroll(-1);
		context.waitTicks(20);
		check("a seta e a rodinha giram", context.computeOnClient(client -> ((RackScreen) client.gui.screen()).chosen()) == ModItems.HATS.get(2), "chapéu");
		photo("c3-guarda-sol");
		clickAt(c[0] + 216, c[1] + 164);
		context.waitTicks(10);
		photo("c4-trocou");
		context.waitTicks(20);
		check("com a cabeça ocupada, o chapéu vai para a bolsa", server.computeOnServer(s -> hat(s).is(ModItems.HATS.get(8))
				&& player(s).getInventory().contains(new ItemStack(ModItems.HATS.get(2)))) && blankets() == 0, "bolsa");
		context.setScreen(() -> null);
		context.waitTicks(4);
	}

	private void slot() {
		server.runCommand("item replace entity @p armor.head with sab:jade_helmet");
		server.runCommand("item replace entity @p armor.chest with sab:jade_chestplate");
		server.runCommand("item replace entity @p armor.legs with sab:jade_leggings");
		server.runCommand("item replace entity @p armor.feet with sab:jade_boots");
		tp(HOUSE.getX() + 8.5, HOUSE.getY(), HOUSE.getZ() + 18, 0, 0);
		context.waitTicks(20);
		int armor = server.computeOnServer(s -> player(s).getArmorValue());
		check("a armadura continua inteira com o boné", armor == server.computeOnServer(s -> player(s).getArmorValue()) && armor >= 18, "defesa " + armor);
		outside(true);
		context.waitTicks(6);
		photo("d1-armadura-e-bone");
		outside(false);
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		double[] at = context.computeOnClient(client -> new double[] { (client.getWindow().getGuiScaledWidth() - 176) / 2 + 85,
				(client.getWindow().getGuiScaledHeight() - 166) / 2 + 16 });
		cursor(at[0], at[1]);
		context.waitTicks(4);
		photo("d2-inventario");
		context.getInput().pressMouse(0);
		context.waitTicks(6);
		check("o clique tira o boné", server.computeOnServer(s -> hat(s).isEmpty() && player(s).inventoryMenu.getCarried().is(ModItems.HATS.get(8))), "mouse");
		photo("d3-sem-bone");
		context.getInput().pressMouse(0);
		context.waitTicks(6);
		check("e outro clique põe de volta", server.computeOnServer(s -> hat(s).is(ModItems.HATS.get(8)) && player(s).inventoryMenu.getCarried().isEmpty()), "mouse");
		context.setScreen(() -> null);
		context.waitTicks(4);
		server.runCommand("clear @p");
		hold(ModItems.HATS.get(0), false);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(6);
		check("usar o chapéu na mão troca pelo que está na cabeça", server.computeOnServer(s -> hat(s).is(ModItems.HATS.get(0))
				&& player(s).getMainHandItem().is(ModItems.HATS.get(8))), "mão");
		server.runCommand("kill @p");
		context.waitTicks(20);
		context.runOnClient(client -> client.player.respawn());
		context.waitTicks(40);
		check("quem morre não perde o chapéu", server.computeOnServer(s -> hat(s).is(ModItems.HATS.get(0))), "depois de morrer");
	}

	private void sun() {
		server.runOnServer(s -> Accessory.set(player(s), ItemStack.EMPTY));
		server.runCommand("clear @p");
		tp(300, 68, 645, 90, 0);
		context.waitTicks(60);
		check("longe do deserto ninguém avisa", !context.computeOnClient(client -> MeiCall.active()), "chamada");
		restore();
		tp(256, 68, 650, 90, 4);
		context.waitTicks(45);
		check("perto da areia o Moldureiro avisa", context.computeOnClient(client -> MeiCall.active()), "chamada");
		check("e antes da areia ainda não queima", health() == 20, "vida " + health());
		context.waitTicks(90);
		photo("e1-aviso");
		tp(200, 74, 690, 90, -4);
		context.waitTicks(60);
		restore();
		context.waitTicks(100);
		float lost = 20 - health();
		check("o sol tira 1 por segundo", lost >= 4 && lost <= 6, "tirou " + lost + " em 5 s");
		photo("e2-queimando");
		server.runOnServer(s -> Accessory.set(player(s), new ItemStack(ModItems.HATS.get(0))));
		restore();
		context.waitTicks(80);
		check("de chapéu não queima", health() == 20, "vida " + health());
		server.runOnServer(s -> {
			Accessory.set(player(s), ItemStack.EMPTY);
			player(s).level().setBlock(player(s).blockPosition().above(4), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 3);
		});
		context.waitTicks(2);
		restore();
		context.waitTicks(80);
		check("na sombra não queima", health() == 20, "vida " + health());
	}

	private void hats() {
		server.runCommand("gamemode creative @p");
		server.runCommand("item replace entity @p armor.head with sab:knight_helmet");
		tp(HOUSE.getX() + 8.5, HOUSE.getY(), HOUSE.getZ() + 18, 20, 0);
		context.runOnClient(client -> client.options.fov().set(40));
		context.waitTicks(80);
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));

		for (int i = 0; i < 10; i++) {
			int which = i;
			server.runOnServer(s -> Accessory.set(player(s), new ItemStack(ModItems.HATS.get(which))));
			context.waitTicks(5);
			photo("f" + i + "-na-cabeca");
		}

		context.runOnClient(client -> {
			client.options.setCameraType(CameraType.FIRST_PERSON);
			client.options.fov().set(70);
		});
		context.getInput().pressKey(options -> options.keyInventory);
		context.waitTicks(10);
		photo("g1-criativo");
		context.setScreen(() -> null);
	}
}
