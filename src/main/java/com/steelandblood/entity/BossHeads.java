package com.steelandblood.entity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import net.minecraft.world.phys.AABB;

/** Onde fica a cabeça do Ferreiro em cada quadro de cada animação (para o dano na cabeça). */
final class BossHeads {
	private static final float[][][] FRAMES = new float[BossAnim.values().length][][];
	private static final float[] FPS = new float[BossAnim.values().length];

	static {
		try (InputStream raw = BossHeads.class.getResourceAsStream("/sab_boss/ferreiro_head.txt");
				BufferedReader in = new BufferedReader(new InputStreamReader(raw, StandardCharsets.UTF_8))) {
			String line;

			while ((line = in.readLine()) != null) {
				String[] header = line.split(" ");
				int anim = BossAnim.byName(header[0]).ordinal();
				FRAMES[anim] = new float[Integer.parseInt(header[1])][7];
				FPS[anim] = Float.parseFloat(header[2]);

				for (float[] frame : FRAMES[anim]) {
					String[] values = in.readLine().split(" ");

					for (int i = 0; i < 7; i++) {
						frame[i] = Float.parseFloat(values[i]);
					}
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Quadro atual: [giro do corpo, x, y, z mínimos, x, y, z máximos] em blocos, olhando para +z. */
	private static float[] frame(BossAnim anim, int ticks) {
		float[][] frames = FRAMES[anim.ordinal()];
		int index = (int) (ticks / 20.0F * FPS[anim.ordinal()]);
		return frames[anim.loop ? index % frames.length : Math.min(index, frames.length - 1)];
	}

	static AABB box(BossAnim anim, int ticks) {
		float[] f = frame(anim, ticks);
		return new AABB(f[1], f[2], f[3], f[4], f[5], f[6]).inflate(0.08);
	}

	static float yaw(BossAnim anim, int ticks) {
		return frame(anim, ticks)[0];
	}

	private BossHeads() {
	}
}
