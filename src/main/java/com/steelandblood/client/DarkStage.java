package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import com.steelandblood.entity.BallerinaEntity;
import com.steelandblood.world.MirrorLake;

/** Na terceira fase da Bailarina, as luzes do mundo se apagam para quem está no lago. */
final class DarkStage {
	private static float share;

	private DarkStage() {
	}

	static void initialize() {
		ClientTickEvents.END_CLIENT_TICK.register(DarkStage::tick);
	}

	private static void tick(Minecraft client) {
		if (client.isPaused()) {
			return;
		}

		boolean on = false;

		if (client.level != null && client.player != null) {
			for (Entity entity : client.level.entitiesForRendering()) {
				if (entity instanceof BallerinaEntity boss && boss.isDark() && client.player.position().distanceTo(boss.home()) < 42) {
					on = true;
				}
			}
		}

		share = client.level == null ? 0 : Mth.approach(share, on ? 1 : 0, on ? 0.34F : 0.05F);
		MirrorLake.setDark(share);
	}
}
