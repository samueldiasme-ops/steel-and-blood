package com.steelandblood.client;

import net.minecraft.client.Minecraft;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.steelandblood.world.EndlessNight;
import com.steelandblood.world.Morning;

/** Faz o sol nascer aos poucos na Noite sem Fim, na tela do jogador. */
final class Sunrise {
	/** Tempo do amanhecer, em ticks. */
	private static final float LENGTH = 160;

	private static boolean up;
	private static float progress;

	private Sunrise() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(Morning.Sun.TYPE, (sun, context) -> context.client().execute(() -> {
			up = sun.up();

			if (!sun.rising()) {
				progress = up ? 1 : 0;
				show();
			}
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			up = false;
			progress = 0;
			show();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(Sunrise::tick);
	}

	private static void tick(Minecraft client) {
		float goal = up ? 1 : 0;

		if (progress != goal && !client.isPaused()) {
			progress = Math.clamp(progress + (up ? 1 : -1) / LENGTH, 0.0F, 1.0F);
			show();
		}
	}

	private static void show() {
		EndlessNight.setDawn(progress * progress * (3 - 2 * progress));
	}
}
