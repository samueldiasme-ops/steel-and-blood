package com.steelandblood.entity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import net.minecraft.world.phys.AABB;

/** Onde fica a cabeça de um chefe em cada quadro (para o dano na cabeça). */
final class HeadTrack {
	private final float[][][] frames;
	private final float[] fps;
	private final boolean[] loop;

	HeadTrack(String resource, List<String> names) {
		frames = new float[names.size()][][];
		fps = new float[names.size()];
		loop = new boolean[names.size()];

		try (InputStream raw = HeadTrack.class.getResourceAsStream(resource);
				BufferedReader in = new BufferedReader(new InputStreamReader(raw, StandardCharsets.UTF_8))) {
			String line;

			while ((line = in.readLine()) != null) {
				String[] header = line.split(" ");
				int anim = names.indexOf(header[0]);
				frames[anim] = new float[Integer.parseInt(header[1])][6];
				fps[anim] = Float.parseFloat(header[2]);
				loop[anim] = header[3].equals("1");

				for (float[] frame : frames[anim]) {
					String[] values = in.readLine().split(" ");

					for (int i = 0; i < 6; i++) {
						frame[i] = Float.parseFloat(values[i]);
					}
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Caixa da cabeça em blocos, com o chefe olhando para +z; nula quando ela está escondida. */
	AABB box(int anim, int ticks) {
		float[][] list = frames[anim];
		int index = (int) (ticks / 20.0F * fps[anim]);
		float[] f = list[loop[anim] ? index % list.length : Math.min(index, list.length - 1)];
		return f[3] - f[0] < 0.2F ? null : new AABB(f[0], f[1], f[2], f[3], f[4], f[5]).inflate(0.08);
	}
}
