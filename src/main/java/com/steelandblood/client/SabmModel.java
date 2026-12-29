package com.steelandblood.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.zip.GZIPInputStream;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Cada face: canto, largura e altura (9 números, em blocos). */
final class SabmModel {
	int quads;
	float[] uv;
	byte[] glow;
	private final float[][][] frames;
	private final float[] fps;
	private final boolean[] loop;

	SabmModel(String resource, List<String> names) {
		frames = new float[names.size()][][];
		fps = new float[names.size()];
		loop = new boolean[names.size()];

		try (InputStream raw = SabmModel.class.getResourceAsStream(resource);
				DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
			in.readInt();
			quads = in.readInt();
			float scale = 1 / in.readFloat();
			uv = new float[quads * 4];
			glow = new byte[quads];
			for (int i = 0; i < quads; i++) {
				for (int j = 0; j < 4; j++) {
					uv[i * 4 + j] = in.readFloat();
				}
				glow[i] = in.readByte();
			}
			byte[] bytes = new byte[quads * 18];
			for (int a = in.readInt(); a > 0; a--) {
				int anim = names.indexOf(in.readUTF());
				int length = in.readInt();
				fps[anim] = in.readFloat();
				loop[anim] = in.readByte() != 0;
				frames[anim] = new float[length][quads * 9];
				short[] current = new short[quads * 9];
				for (int f = 0; f < length; f++) {
					in.readFloat();
					in.readFully(bytes);
					for (int i = 0; i < current.length; i++) {
						current[i] += (short) ((bytes[i * 2] << 8) | (bytes[i * 2 + 1] & 0xFF));
						frames[anim][f][i] = current[i] * scale;
					}
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	void pose(int anim, float ticks, float[] out) {
		float[][] list = frames[anim];
		float position = Math.max(0, ticks) / 20 * fps[anim];
		int first = (int) position;
		float blend = position - first;
		int second = first + 1;
		if (loop[anim]) {
			first %= list.length;
			second %= list.length;
		} else {
			first = Math.min(first, list.length - 1);
			second = Math.min(second, list.length - 1);
		}
		for (int i = 0; i < out.length; i++) {
			out[i] = list[first][i] + (list[second][i] - list[first][i]) * blend;
		}
	}

	void emit(float[] p, PoseStack.Pose pose, VertexConsumer consumer, int light,
			int overlay, boolean glowPass) {
		for (int q = 0; q < quads; q++) {
			if (glowPass && glow[q] == 0) {
				continue;
			}
			int i = q * 9;
			float ux = p[i + 3], uy = p[i + 4], uz = p[i + 5];
			float vx = p[i + 6], vy = p[i + 7], vz = p[i + 8];
			float nx = vy * uz - vz * uy, ny = vz * ux - vx * uz, nz = vx * uy - vy * ux;
			float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (length < 1.0E-7F) {
				continue;
			}
			nx /= length;
			ny /= length;
			nz /= length;
			float out = glowPass ? 0.002F : 0;
			float x = p[i] + nx * out, y = p[i + 1] + ny * out, z = p[i + 2] + nz * out;
			float u0 = uv[q * 4], v0 = uv[q * 4 + 1], u1 = uv[q * 4 + 2], v1 = uv[q * 4 + 3];
			vertex(consumer, pose, x, y, z, u0, v0, nx, ny, nz, light, overlay);
			vertex(consumer, pose, x + vx, y + vy, z + vz, u0, v1, nx, ny, nz, light, overlay);
			vertex(consumer, pose, x + ux + vx, y + uy + vy, z + uz + vz, u1, v1, nx, ny, nz, light, overlay);
			vertex(consumer, pose, x + ux, y + uy, z + uz, u1, v0, nx, ny, nz, light, overlay);
		}
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u,
			float v, float nx, float ny, float nz, int light, int overlay) {
		consumer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light)
				.setNormal(pose, nx, ny, nz);
	}
}
