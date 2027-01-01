package com.steelandblood.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.BallerinaEntity;

/** As câmeras do filme da Bailarina, um quadro por tick: olho, alvo, lente e se ali houve um corte. */
final class BallerinaFilm {
	private static float[][] intro;
	private static float[][] death;

	private BallerinaFilm() {
	}

	private static void load() {
		try (BufferedReader in = new BufferedReader(new InputStreamReader(
				BallerinaFilm.class.getResourceAsStream("/sab_boss/bailarina_camera.txt"), StandardCharsets.UTF_8))) {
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

				if (name[0].equals("intro")) {
					intro = rows;
				} else {
					death = rows;
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static BossCutscene.Shot shot(BallerinaEntity boss, float partial) {
		if (intro == null) {
			load();
		}

		float[][] rows = boss.inIntro() ? intro : death;
		float time = Math.clamp(boss.animTime(partial), 0, rows.length - 1);
		int i = (int) time;
		float[] a = rows[i];
		float[] b = rows[Math.min(i + 1, rows.length - 1)];
		// num corte, a câmera pula: nada de atravessar a cena
		float r = b[7] > 0 ? 0 : time - i;
		float yaw = boss.getViewYRot(partial) * Mth.DEG_TO_RAD;
		Vec3 eye = at(a, b, 0, r, yaw);
		Vec3 target = at(a, b, 3, r, yaw);
		Vec3 way = target.subtract(eye);
		return new BossCutscene.Shot(boss.home().add(eye), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90,
				(float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG), a[6] + (b[6] - a[6]) * r);
	}

	private static Vec3 at(float[] a, float[] b, int from, float r, float yaw) {
		double x = a[from] + (b[from] - a[from]) * r;
		double y = a[from + 1] + (b[from + 1] - a[from + 1]) * r;
		double z = a[from + 2] + (b[from + 2] - a[from + 2]) * r;
		// o filme olha para +z; aqui a frente é a da Bailarina
		return new Vec3(x * Mth.cos(yaw) - z * Mth.sin(yaw), y, x * Mth.sin(yaw) + z * Mth.cos(yaw));
	}
}
