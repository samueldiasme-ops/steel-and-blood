package com.steelandblood.test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Fotos das propostas de casa do Moldureiro. */
public class MoldureiroClientTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestServerContext server;
	private BlockPos base;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.options.renderDistance().set(10);
			client.options.hideGui = true;
			client.options.fov().set(60);
		});
		context.waitTicks(40);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			context.waitTicks(60);
			base = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).blockPosition());
			server.runCommand("gamemode spectator @p");
			server.runCommand("gamerule advance_time false");
			server.runCommand("effect give @p minecraft:night_vision infinite 0 true");
			build("a", 0);
			build("b", 60);
			build("c", 120);
			server.runCommand("time set 2500");
			context.waitTicks(80);
			look("m-a1", 0, 17.5, 6, 22, 150, 2);
			look("m-a2", 0, -9, 9, 21, -145, 8);
			look("m-a3", 0, 5.8, 1.2, 6.9, 180, 4);
			look("m-a4", 0, 1.6, 1.8, 1.8, -52, 12);
			look("m-b1", 60, 8.5, 4.5, 23, 180, -2);
			look("m-b2", 60, 25, 8, 17, 143, 8);
			look("m-c1", 120, 13, 4.5, 17, 153, 2);
			look("m-c2", 120, -8, 6, 15, -140, 8);
			server.runCommand("time set 13500");
			server.runCommand("effect clear @p");
			context.waitTicks(30);
			look("m-a5-noite", 0, 17.5, 4, 20, 150, -4);
			look("m-b3-noite", 60, 8.5, 4.5, 23, 180, -2);
			look("m-c3-noite", 120, 13, 4.5, 17, 153, 2);
		}

		System.out.println("SABTEST FIM falhas=0");
	}

	private void look(String name, int offset, double x, double y, double z, float yaw, float pitch) {
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", base.getX() + offset + x,
				base.getY() + y, base.getZ() + z, yaw, pitch));
		context.waitTicks(40);
		context.takeScreenshot(name);
	}

	private void build(String name, int offset) {
		server.runCommand(String.format(Locale.ROOT, "tp @p %d %d %d", base.getX() + offset, base.getY() + 20, base.getZ()));
		context.waitTicks(40);
		List<String> lines;

		try (var in = new BufferedReader(new InputStreamReader(
				MoldureiroClientTest.class.getResourceAsStream("/moldureiro/" + name + ".txt"), StandardCharsets.UTF_8))) {
			lines = in.lines().toList();
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}

		server.runOnServer(s -> {
			var source = s.createCommandSourceStack().withSuppressedOutput();

			for (String line : lines) {
				String[] p = line.split(" ");
				boolean extra = p[0].equals("!");
				int k = !extra ? 0 : p[1].equals("bicho") ? 3 : 2;
				String at = (base.getX() + offset + Integer.parseInt(p[k])) + " " + (base.getY() + Integer.parseInt(p[k + 1])) + " "
						+ (base.getZ() + Integer.parseInt(p[k + 2]));
				String command = !extra ? "setblock " + at + " " + p[3]
						: p[1].equals("desenho") ? "setblock " + at + " sab:boss_drawing[facing=" + p[5] + ",boss=" + p[6] + "]"
						: p[1].equals("bicho") ? "summon minecraft:" + p[2] + " " + at + " {NoAI:1b,Rotation:[270f,0f]}"
						: "summon minecraft:painting " + at + " {facing:0b,variant:\"sab:reino_giz\"}";
				s.getCommands().performPrefixedCommand(source, command);
			}
		});
		context.waitTicks(20);
	}
}
