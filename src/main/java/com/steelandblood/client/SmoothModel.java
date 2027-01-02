package com.steelandblood.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.zip.GZIPInputStream;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Modelo por peças com superfície lisa: cada canto tem a própria normal, então a luz desliza pelo corpo em vez de
 * mostrar as faces. As animações são iguais às do {@link PartModel}.
 */
final class SmoothModel {
	/** Cantos (4 por face): posição, normal e textura. */
	private record Piece(float[] at, float[] normal, float[] uv, boolean[] glow) {
	}

	private final Piece[] pieces;
	private final int[] slots;
	private final short[][][] frames;
	private final float[] fps;
	private final boolean[] loop;
	private final float turnScale;
	private final float moveScale;

	SmoothModel(String resource, List<String> names) {
		frames = new short[names.size()][][];
		fps = new float[names.size()];
		loop = new boolean[names.size()];

		try (InputStream raw = SmoothModel.class.getResourceAsStream(resource);
				DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
			in.readInt(); // marca do arquivo
			float block = in.readFloat();
			pieces = new Piece[in.readInt()];

			for (int p = 0; p < pieces.length; p++) {
				int faces = in.readUnsignedShort();
				Piece piece = new Piece(new float[faces * 12], new float[faces * 12], new float[faces * 8], new boolean[faces]);

				for (int f = 0; f < faces; f++) {
					for (int i = 0; i < 12; i++) {
						piece.at[f * 12 + i] = in.readFloat();
					}

					for (int i = 0; i < 12; i++) {
						piece.normal[f * 12 + i] = in.readByte() / 127F;
					}

					for (int i = 0; i < 8; i++) {
						piece.uv[f * 8 + i] = in.readFloat();
					}

					piece.glow[f] = in.readByte() != 0;
				}

				pieces[p] = piece;
			}

			slots = new int[in.readInt()];

			for (int i = 0; i < slots.length; i++) {
				slots[i] = in.readUnsignedShort();
			}

			byte[] bytes = new byte[slots.length * 24];

			for (int a = in.readInt(); a > 0; a--) {
				String name = in.readUTF();
				int anim = names.indexOf(name);

				if (anim < 0) {
					throw new IllegalStateException("animação desconhecida: " + name);
				}

				frames[anim] = new short[in.readInt()][];
				fps[anim] = in.readFloat();
				loop[anim] = in.readByte() != 0;
				short[] current = new short[slots.length * 12];

				for (int f = 0; f < frames[anim].length; f++) {
					in.readFully(bytes);

					for (int i = 0; i < current.length; i++) {
						current[i] += (short) ((bytes[i * 2] << 8) | (bytes[i * 2 + 1] & 0xFF));
					}

					frames[anim][f] = current.clone();
				}
			}

			turnScale = 1 / in.readFloat() / block;
			moveScale = 1 / in.readFloat() / block;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static boolean hidden(short[] frame, int at) {
		for (int i = 0; i < 9; i++) {
			if (frame[at + i] != 0) {
				return false;
			}
		}

		return true;
	}

	/** Onde cada peça está no instante dado: 12 números por lugar, já em blocos. */
	float[] pose(int anim, float ticks) {
		short[][] list = frames[anim];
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

		short[] a = list[first];
		short[] b = list[second];
		float[] out = new float[slots.length * 12];

		for (int s = 0; s < slots.length; s++) {
			int at = s * 12;
			// peça que aparece ou some troca de uma vez, sem crescer do nada
			float r = hidden(a, at) || hidden(b, at) ? blend < 0.5F ? 0 : 1 : blend;

			for (int i = 0; i < 12; i++) {
				out[at + i] = (a[at + i] + (b[at + i] - a[at + i]) * r) * (i < 9 ? turnScale : moveScale);
			}
		}

		return out;
	}

	/** Mistura duas poses; peça que só existe em uma delas não é esticada até o nada. */
	static void blend(float[] parts, float[] old, float share) {
		for (int s = 0; s < parts.length; s += 12) {
			if (isZero(parts, s) || isZero(old, s)) {
				continue;
			}

			for (int i = 0; i < 12; i++) {
				parts[s + i] += (old[s + i] - parts[s + i]) * share;
			}
		}
	}

	private static boolean isZero(float[] m, int k) {
		return m[k] == 0 && m[k + 1] == 0 && m[k + 2] == 0 && m[k + 3] == 0 && m[k + 4] == 0;
	}

	void emit(float[] m, PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, boolean glowPass, int color, boolean mirrored) {
		for (int s = 0; s < slots.length; s++) {
			if (!isZero(m, s * 12)) {
				piece(slots[s], m, s * 12, pose, consumer, light, overlay, glowPass, color, mirrored);
			}
		}
	}

	/** Uma peça solta, com a matriz (três colunas) e a posição a partir de "k". */
	void piece(int index, float[] m, int k, PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, boolean glowPass, int color,
			boolean mirrored) {
		Piece piece = pieces[index];
		float a = m[k], b = m[k + 1], c = m[k + 2], d = m[k + 3], e = m[k + 4], f = m[k + 5], g = m[k + 6], h = m[k + 7], i = m[k + 8];
		// as normais giram pela matriz dos cofatores, senão peça esticada pega a luz torta
		float na = e * i - f * h, nb = f * g - d * i, nc = d * h - e * g;
		float nd = h * c - i * b, ne = i * a - g * c, nf = g * b - h * a;
		float ng = b * f - c * e, nh = c * d - a * f, ni = a * e - b * d;
		float out = glowPass ? 0.004F : 0;

		for (int q = 0; q < piece.glow.length; q++) {
			if (glowPass && !piece.glow[q]) {
				continue;
			}

			for (int corner = 0; corner < 4; corner++) {
				int v = mirrored ? (4 - corner) & 3 : corner;
				int p = q * 12 + v * 3;
				float x = piece.at[p], y = piece.at[p + 1], z = piece.at[p + 2];
				float u = piece.normal[p], w = piece.normal[p + 1], t = piece.normal[p + 2];
				float nx = na * u + nd * w + ng * t, ny = nb * u + ne * w + nh * t, nz = nc * u + nf * w + ni * t;
				float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
				length = length < 1.0E-12F ? 1 : length;
				nx /= length;
				ny /= length;
				nz /= length;
				consumer.addVertex(pose, a * x + d * y + g * z + m[k + 9] + nx * out, b * x + e * y + h * z + m[k + 10] + ny * out,
						c * x + f * y + i * z + m[k + 11] + nz * out).setColor(color).setUv(piece.uv[q * 8 + v * 2], piece.uv[q * 8 + v * 2 + 1])
						.setOverlay(overlay).setLight(light);

				if (glowPass) {
					consumer.setNormal(pose, 0, 1, 0); // o que brilha não tem lado escuro
				} else {
					consumer.setNormal(pose, nx, ny, nz);
				}
			}
		}
	}
}
