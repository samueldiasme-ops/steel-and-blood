package com.steelandblood.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.SoldierAnim;
import com.steelandblood.entity.SoldierEntity;

/** As câmeras das cenas do Soldado, um quadro por tick, contadas a partir dos pés do gigante olhando para o sul. */
final class SoldierFilm {
	private static Map<String, float[][]> films;

	private SoldierFilm() {
	}

	private static Map<String, float[][]> films() {
		if (films == null) {
			Map<String, float[][]> map = new HashMap<>();

			try (BufferedReader in = new BufferedReader(new InputStreamReader(
					SoldierFilm.class.getResourceAsStream("/sab_boss/soldado_camera.txt"), StandardCharsets.UTF_8))) {
				for (String head = in.readLine(); head != null; head = in.readLine()) {
					String[] name = head.split(" ");
					float[][] rows = new float[Integer.parseInt(name[1])][];

					for (int i = 0; i < rows.length; i++) {
						String[] p = in.readLine().split(" ");
						rows[i] = new float[p.length];

						for (int k = 0; k < p.length; k++) {
							rows[i][k] = Float.parseFloat(p[k]);
						}
					}

					map.put(name[0], rows);
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}

			films = map;
		}

		return films;
	}

	static BossCutscene.Shot shot(SoldierEntity boss, float partial) {
		SoldierAnim anim = boss.anim();
		float[][] rows = films().get(anim.file);

		if (rows == null) {
			return null;
		}

		float time = Math.clamp(boss.animTime(partial), 0, rows.length - 1);
		int i = (int) time;
		float[] a = rows[i];
		float[] b = rows[Math.min(i + 1, rows.length - 1)];
		// num corte, a câmera pula: nada de atravessar a cena
		float r = b[7] > 0 ? 0 : time - i;
		Vec3 origin = anim.small ? boss.husk() : boss.pathAt(0);
		Vec3 eye = at(a, b, 0, r), way = at(a, b, 3, r).subtract(eye);
		return new BossCutscene.Shot(origin.add(eye), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90,
				(float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG), a[6] + (b[6] - a[6]) * r);
	}

	private static Vec3 at(float[] a, float[] b, int from, float r) {
		return new Vec3(a[from] + (b[from] - a[from]) * r, a[from + 1] + (b[from + 1] - a[from + 1]) * r, a[from + 2] + (b[from + 2] - a[from + 2]) * r);
	}
}
