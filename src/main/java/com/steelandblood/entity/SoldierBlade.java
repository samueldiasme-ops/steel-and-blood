package com.steelandblood.entity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.Mth;

/**
 * Por onde a lâmina passa em cada golpe, tirado da própria animação: quatro pontos por tick, cabo e ponta, em blocos, com
 * a frente em +z. O golpe e o rastro usam a mesma conta, então só apanha quem a lâmina alcança de verdade.
 */
public final class SoldierBlade {
	public static final int PER_TICK = 4;
	private static Map<String, float[][]> tracks;

	private SoldierBlade() {
	}

	private static synchronized Map<String, float[][]> tracks() {
		if (tracks == null) {
			Map<String, float[][]> map = new HashMap<>();

			try (BufferedReader in = new BufferedReader(new InputStreamReader(
					SoldierBlade.class.getResourceAsStream("/sab_boss/soldado_lamina.txt"), StandardCharsets.UTF_8))) {
				for (String head = in.readLine(); head != null; head = in.readLine()) {
					String[] name = head.split(" ");
					float[][] rows = new float[Integer.parseInt(name[1])][6];

					for (float[] row : rows) {
						String[] p = in.readLine().split(" ");

						for (int k = 0; k < 6; k++) {
							row[k] = Float.parseFloat(p[k]);
						}
					}

					map.put(name[0], rows);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}

			tracks = map;
		}

		return tracks;
	}

	/** A trilha desta animação, ou nulo se nela a espada não corta. */
	public static float[][] track(SoldierAnim anim) {
		return tracks().get(anim == SoldierAnim.BREAK ? "p_nasce" : (anim.small ? "p_" : "g_") + anim.file);
	}

	private static float angle(float[] row) {
		return (float) (Mth.atan2(row[3], row[5]) * Mth.RAD_TO_DEG);
	}

	/** Neste tick, a lâmina passou por este ângulo (0 = frente dele, 90 = esquerda)? */
	public static boolean crosses(SoldierAnim anim, int tick, float at, float slack) {
		float[][] rows = track(anim);

		for (int i = (tick - 1) * PER_TICK; i < tick * PER_TICK; i++) {
			float a = angle(rows[Math.clamp(i, 0, rows.length - 1)]);
			float step = Mth.wrapDegrees(angle(rows[Math.clamp(i + 1, 0, rows.length - 1)]) - a);
			float to = Mth.wrapDegrees(at - a);
			float low = Math.min(0, step) - slack, high = Math.max(0, step) + slack;

			if (to >= low && to <= high) {
				return true;
			}
		}

		return false;
	}

	/** Até onde a ponta chega, visto de cima. */
	public static double reach(SoldierAnim anim, int tick) {
		float[][] rows = track(anim);
		float[] row = rows[Math.clamp(tick * PER_TICK, 0, rows.length - 1)];
		return Math.hypot(row[3], row[5]);
	}
}
