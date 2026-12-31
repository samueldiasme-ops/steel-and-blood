package com.steelandblood.client;

import net.minecraft.client.Minecraft;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.steelandblood.world.DesertSun;

/** O sol parado das Areias Vazias volta a andar aos poucos, na tela do jogador. */
final class NoonSky {
	private static final float LENGTH = 200;

	private static boolean calm;
	private static float progress;

	private NoonSky() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(DesertSun.Noon.TYPE, (noon, context) -> context.client().execute(() -> {
			calm = noon.calm();

			if (!noon.changing()) {
				progress = calm ? 1 : 0;
				show();
			}
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			calm = false;
			progress = 0;
			show();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(NoonSky::tick);
	}

	private static void tick(Minecraft client) {
		if (progress != (calm ? 1 : 0) && !client.isPaused()) {
			progress = Math.clamp(progress + (calm ? 1 : -1) / LENGTH, 0.0F, 1.0F);
			show();
		}
	}

	private static void show() {
		DesertSun.setLeaving(progress * progress * (3 - 2 * progress));
	}
}
