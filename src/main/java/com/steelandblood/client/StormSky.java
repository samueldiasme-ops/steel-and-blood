package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.steelandblood.world.PaintedKingdom;
import com.steelandblood.world.Storm;

/** A tempestade do Lago Fundo na tela do jogador: chega aos poucos e vai embora aos poucos. */
public final class StormSky {
	/** Tempo para o céu abrir, em ticks. */
	private static final float LENGTH = 160;
	private static final float THUNDER = 0.96F;

	private static boolean calm;
	/** 1 com a tempestade inteira, 0 com o céu limpo. */
	private static float force = 1;
	/** Quanto deste lugar é do lago. */
	private static float share;
	private static float before;

	private StormSky() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(Storm.Weather.TYPE, (weather, context) -> context.client().execute(() -> {
			calm = weather.calm();

			if (!weather.changing()) {
				force = calm ? 0 : 1;
			}
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			calm = false;
			force = 1;
			share = 0;
			before = 0;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(StormSky::tick);
	}

	private static void tick(Minecraft client) {
		if (client.isPaused()) {
			return;
		}

		force = Math.clamp(force + (calm ? -1 : 1) / LENGTH, 0.0F, 1.0F);
		before = share;
		boolean painted = client.level != null && client.level.dimension() == PaintedKingdom.LEVEL;
		float goal = painted ? Storm.share(client.gameRenderer.mainCamera().position()) : 0;
		share = painted ? Mth.approach(share, goal, 0.05F) : 0;
	}

	private static float share(float partial) {
		return Mth.lerp(Math.clamp(partial, 0.0F, 1.0F), before, share);
	}

	public static float rain(Level level, float natural, float partial) {
		return level.dimension() != PaintedKingdom.LEVEL ? natural : Mth.lerp(share(partial), natural, force);
	}

	public static float thunder(Level level, float natural, float partial) {
		return level.dimension() != PaintedKingdom.LEVEL ? natural : Mth.lerp(share(partial), natural, force * THUNDER);
	}

	/** Chove nesta coluna? No lago manda a tempestade; fora dele, a chuva comum do mundo. */
	public static boolean isDry(Level level, int x, int z, float natural) {
		if (level.dimension() != PaintedKingdom.LEVEL || share <= 0 && before <= 0) {
			return false;
		}

		return Storm.isOver(x, z) ? force <= 0 : natural <= 0;
	}
}
