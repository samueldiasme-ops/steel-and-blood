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
 * Modelo por peças: a forma de cada peça é guardada uma vez, e cada quadro diz só onde ela está
 * (matriz 3x3 e posição). Peça com matriz zerada está escondida naquele quadro.
 */
final class PartModel {
	private record Piece(int group, float[] shape, float[] uv, boolean[] glow) {
	}

	private final Piece[] pieces;
	/** Peça usada em cada lugar. */
	private final int[] slots;
	private final short[][][] frames;
	private final float[] fps;
	private final boolean[] loop;
	private final float turnScale;
	private final float moveScale;

	PartModel(String resource, List<String> names) {
		frames = new short[names.size()][][];
		fps = new float[names.size()];
		loop = new boolean[names.size()];

		try (InputStream raw = PartModel.class.getResourceAsStream(resource);
				DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
			in.readInt(); // marca do arquivo
			float block = in.readFloat();
			pieces = new Piece[in.readInt()];

			for (int p = 0; p < pieces.length; p++) {
				int group = in.readUnsignedByte();
				int faces = in.readUnsignedShort();
				Piece piece = new Piece(group, new float[faces * 9], new float[faces * 4], new boolean[faces]);

				for (int f = 0; f < faces; f++) {
					for (int i = 0; i < 9; i++) {
						piece.shape[f * 9 + i] = in.readFloat();
					}

					for (int i = 0; i < 4; i++) {
						piece.uv[f * 4 + i] = in.readFloat();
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
						// cada quadro guarda a diferença para o anterior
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
			boolean fromNothing = hidden(a, at);
			boolean toNothing = hidden(b, at);
			// peça que aparece ou some troca de uma vez, sem crescer do nada
			float r = fromNothing || toNothing ? blend < 0.5F ? 0 : 1 : blend;

			for (int i = 0; i < 12; i++) {
				out[at + i] = (a[at + i] + (b[at + i] - a[at + i]) * r) * (i < 9 ? turnScale : moveScale);
			}
		}

		return out;
	}

	/** Desenha as peças dos grupos pedidos (um bit por grupo). */
	void emit(float[] m, int groups, PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, boolean glowPass) {
		emit(m, groups, pose, consumer, light, overlay, glowPass, -1);
	}

	/** O mesmo, com as peças pintadas por cima (chefe virando carvão). */
	void emit(float[] m, int groups, PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, boolean glowPass,
			int color) {
		for (int s = 0; s < slots.length; s++) {
			Piece piece = pieces[slots[s]];
			int k = s * 12;

			if ((groups >> piece.group & 1) == 0 || m[k] == 0 && m[k + 1] == 0 && m[k + 2] == 0 && m[k + 3] == 0) {
				continue;
			}

			for (int f = 0; f < piece.glow.length; f++) {
				if (!glowPass || piece.glow[f]) {
					face(piece, f, m, k, pose, consumer, light, overlay, glowPass ? 0.003F : 0, color);
				}
			}
		}
	}

	private static void face(Piece piece, int f, float[] m, int k, PoseStack.Pose pose, VertexConsumer consumer, int light,
			int overlay, float out, int color) {
		float[] q = piece.shape;
		int i = f * 9;
		float ox = q[i], oy = q[i + 1], oz = q[i + 2], ax = q[i + 3], ay = q[i + 4], az = q[i + 5];
		float bx = q[i + 6], by = q[i + 7], bz = q[i + 8];
		// as colunas da matriz vêm uma depois da outra
		float x = m[k] * ox + m[k + 3] * oy + m[k + 6] * oz + m[k + 9];
		float y = m[k + 1] * ox + m[k + 4] * oy + m[k + 7] * oz + m[k + 10];
		float z = m[k + 2] * ox + m[k + 5] * oy + m[k + 8] * oz + m[k + 11];
		float ux = m[k] * ax + m[k + 3] * ay + m[k + 6] * az;
		float uy = m[k + 1] * ax + m[k + 4] * ay + m[k + 7] * az;
		float uz = m[k + 2] * ax + m[k + 5] * ay + m[k + 8] * az;
		float vx = m[k] * bx + m[k + 3] * by + m[k + 6] * bz;
		float vy = m[k + 1] * bx + m[k + 4] * by + m[k + 7] * bz;
		float vz = m[k + 2] * bx + m[k + 5] * by + m[k + 8] * bz;
		// normal para fora: v × u
		float nx = vy * uz - vz * uy, ny = vz * ux - vx * uz, nz = vx * uy - vy * ux;
		float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

		if (length < 1.0E-7F) {
			return;
		}

		nx /= length;
		ny /= length;
		nz /= length;
		x += nx * out;
		y += ny * out;
		z += nz * out;
		// o que brilha não tem lado escuro
		if (out > 0) {
			nx = 0;
			ny = 1;
			nz = 0;
		}

		float u0 = piece.uv[f * 4], v0 = piece.uv[f * 4 + 1], u1 = piece.uv[f * 4 + 2], v1 = piece.uv[f * 4 + 3];
		vertex(consumer, pose, x, y, z, u0, v0, nx, ny, nz, light, overlay, color);
		vertex(consumer, pose, x + vx, y + vy, z + vz, u0, v1, nx, ny, nz, light, overlay, color);
		vertex(consumer, pose, x + ux + vx, y + uy + vy, z + uz + vz, u1, v1, nx, ny, nz, light, overlay, color);
		vertex(consumer, pose, x + ux, y + uy, z + uz, u1, v0, nx, ny, nz, light, overlay, color);
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
			float nx, float ny, float nz, int light, int overlay, int color) {
		consumer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light)
				.setNormal(pose, nx, ny, nz);
	}
}
