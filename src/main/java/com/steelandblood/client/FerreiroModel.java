package com.steelandblood.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;

import com.steelandblood.entity.BossAnim;

/**
 * Modelo do Ferreiro: a mesma geometria das animações aprovadas, quadro a quadro.
 * Cada face guarda 9 números: canto, vetor da largura e vetor da altura, em blocos.
 */
final class FerreiroModel {
	final int quads;
	/** Por face: u0, v0, u1, v1. */
	final float[] uv;
	/** Por face: 0 não brilha, 1 brilha inteira, 2 tem detalhes que brilham. */
	final byte[] glow;
	private final short[][][] frames = new short[BossAnim.values().length][][];
	private final float scale;
	private final float[][] yaw = new float[BossAnim.values().length][];
	private final float[] fps = new float[BossAnim.values().length];

	private static FerreiroModel instance;

	static FerreiroModel get() {
		if (instance == null) {
			instance = new FerreiroModel();
		}

		return instance;
	}

	private FerreiroModel() {
		try (InputStream raw = FerreiroModel.class.getResourceAsStream("/sab_boss/ferreiro_model.bin.gz");
				DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
			in.readInt(); // marca do arquivo
			quads = in.readInt();
			scale = 1 / in.readFloat();
			uv = new float[quads * 4];
			glow = new byte[quads];

			for (int i = 0; i < quads; i++) {
				for (int j = 0; j < 4; j++) {
					uv[i * 4 + j] = in.readFloat();
				}

				glow[i] = in.readByte();
			}

			int count = in.readInt();
			byte[] bytes = new byte[quads * 9 * 2];

			for (int a = 0; a < count; a++) {
				int anim = BossAnim.byName(in.readUTF()).ordinal();
				int length = in.readInt();
				fps[anim] = in.readFloat();
				in.readByte();
				frames[anim] = new short[length][];
				yaw[anim] = new float[length];
				short[] current = new short[quads * 9];

				for (int f = 0; f < length; f++) {
					yaw[anim][f] = in.readFloat();
					in.readFully(bytes);

					for (int i = 0; i < current.length; i++) {
						// cada quadro guarda a diferença para o anterior
						current[i] += (short) ((bytes[i * 2] << 8) | (bytes[i * 2 + 1] & 0xFF));
					}

					frames[anim][f] = current.clone();
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Escreve em out a pose da animação no instante dado e devolve o giro extra do corpo, em graus. */
	float pose(BossAnim anim, float ticks, float[] out) {
		short[][] list = frames[anim.ordinal()];
		float position = Math.max(0, ticks) / 20 * fps[anim.ordinal()];
		int first = (int) position;
		float blend = position - first;
		int second = first + 1;

		if (anim.loop) {
			first %= list.length;
			second %= list.length;
		} else {
			first = Math.min(first, list.length - 1);
			second = Math.min(second, list.length - 1);
		}

		for (int i = 0; i < out.length; i++) {
			out[i] = (list[first][i] + (list[second][i] - list[first][i]) * blend) * scale;
		}

		float[] turn = yaw[anim.ordinal()];
		return turn[first] + (turn[second] - turn[first]) * (anim.loop ? 0 : blend);
	}
}
