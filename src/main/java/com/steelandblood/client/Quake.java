package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import com.steelandblood.entity.SoldierEntity;

/** As pancadas do Soldado tremem a câmera de quem está no pátio: quanto mais perto, mais forte. */
public final class Quake {
	private static float power;
	private static float before;
	private static int ticks;

	private Quake() {
	}

	static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(Quake::tick);
	}

	private static void tick(Minecraft client) {
		if (client.isPaused()) {
			return;
		}

		before = power;
		power = 0;
		ticks++;

		if (client.level == null || client.player == null || BossCutscene.active()) {
			return;
		}

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof SoldierEntity boss && boss.sinceQuake(0) < 14) {
				double near = Math.max(0, 1 - boss.quakeAt().distanceTo(client.player.position()) / 34);
				float left = 1 - boss.sinceQuake(0) / 14;
				power = Math.max(power, (float) (boss.quakePower() * near * left * left));
			}
		}
	}

	/** Inclinação e deslocamento da câmera neste instante. */
	public static Vec3 shake(float partial) {
		float now = before + (power - before) * partial;

		if (now < 0.01F) {
			return Vec3.ZERO;
		}

		double t = ticks + partial;
		return new Vec3(Math.sin(t * 2.9) * now * 0.9, Math.sin(t * 3.7 + 1) * now * 1.5, Math.sin(t * 2.3 + 2) * now * 0.13);
	}
}
