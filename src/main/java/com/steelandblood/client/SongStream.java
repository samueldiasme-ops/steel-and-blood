package com.steelandblood.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

import javax.sound.sampled.AudioFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;

import com.steelandblood.SteelAndBlood;

/**
 * Toca a música da luta pulando entre os trechos exatamente na virada do compasso.
 * A do Ferreiro tem 100 BPM: cada compasso dura 2,4 s e o primeiro começa em 0,055 s.
 * A da Cama Andante tem 140 BPM: compassos de 1,7146 s, com o primeiro em 0,232 s.
 */
public final class SongStream implements AudioStream {
	/** Trecho em segundos: início e fim. */
	record Part(double from, double to) {
	}

	/** Os trechos tocam em ordem; depois do último volta para "loop" (-1 = acaba). */
	record Program(String file, Part[] parts, int loop) {
	}

	/** Os três programas da música de um chefe. */
	record Score(Program phaseOne, Program phaseTwo, Program finale, Program phaseThree) {
		Score(Program phaseOne, Program phaseTwo, Program finale) {
			this(phaseOne, phaseTwo, finale, phaseTwo);
		}

		Program of(int state) {
			return state == 1 ? phaseOne : state == 2 ? phaseTwo : state == 4 ? phaseThree : finale;
		}
	}

	private static double bar(int n) {
		return 0.055 + 2.4 * n;
	}

	/** Fase 1: introdução e depois os compassos 8 a 32 em repetição. */
	static final Program PHASE_ONE = new Program("ferreiro_luta", new Part[] {
			new Part(0, bar(8)), new Part(bar(8), bar(32))}, 1);
	/** Fase 2: pula para o refrão final; depois alterna a parte pesada e o refrão. */
	static final Program PHASE_TWO = new Program("ferreiro_luta", new Part[] {
			new Part(bar(52), bar(60)), new Part(bar(36), bar(44)), new Part(bar(52), bar(60))}, 1);
	/** Morte: o final da música. */
	static final Program FINALE = new Program("ferreiro_luta", new Part[] {new Part(bar(60), 1000)}, -1);

	private static double box(double n) {
		return 0.232 + 1.71464 * n;
	}

	static final Score FERREIRO = new Score(PHASE_ONE, PHASE_TWO, FINALE);
	/** A caixinha de música quebrada: os trechos se encontram em compassos quase iguais, por isso a emenda não aparece. */
	static final Score CAMA = new Score(
			new Program("cama_luta", new Part[] {new Part(0, box(12)), new Part(box(12), box(36))}, 1),
			new Program("cama_luta", new Part[] {
					new Part(box(38), box(56)), new Part(box(68), box(76)), new Part(box(40), box(56))}, 1),
			new Program("cama_luta", new Part[] {new Part(box(86), 1000)}, -1));

	/** A valsa da caixinha de música: quatro trechos de 19,2 s, um por momento da luta. */
	static final Score BAILARINA = new Score(waltz(0, 1), waltz(1, 1), new Program("bailarina_luta", new Part[] {new Part(3 * 19.2, 1000)}, -1),
			waltz(2, 1));

	/** A marcha do gigante, a mesma marcha correndo com o soldadinho e a cantiga do fim. */
	static final Score SOLDADO = new Score(new Program("soldado_luta", new Part[] {new Part(0, 20)}, 0),
			new Program("soldado_luta", new Part[] {new Part(20, 40)}, 0), new Program("soldado_luta", new Part[] {new Part(40, 1000)}, -1));

	private static Program waltz(int from, int parts) {
		return new Program("bailarina_luta", new Part[] {new Part(19.2 * from, 19.2 * (from + parts))}, 0);
	}

	/** A música aberta na memória (amostras intercaladas). */
	record Song(short[] samples, int channels, float rate) {
		int frames() {
			return samples.length / channels;
		}
	}

	private static Song cache;
	/** Só a música da última luta fica aberta. */
	private static String cached;

	static synchronized Song song(String file) {
		if (file.equals(cached)) {
			return cache;
		}

		try (InputStream in = Minecraft.getInstance().getResourceManager()
				.open(SteelAndBlood.id("sounds/music/" + file + ".ogg"));
				JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
			AudioFormat format = ogg.getFormat();
			Samples samples = new Samples();

			while (ogg.readChunk(samples::add)) {
				// lê até o fim
			}

			cache = new Song(Arrays.copyOf(samples.data, samples.size), format.getChannels(), format.getSampleRate());
			cached = file;
			return cache;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static final class Samples {
		private short[] data = new short[1 << 20];
		private int size;

		void add(float value) {
			if (size == data.length) {
				data = Arrays.copyOf(data, size * 2);
			}

			data[size++] = (short) Math.clamp((int) (value * 32767), -32768, 32767);
		}
	}

	private final Song song;
	private final Program program;
	private int part;
	private int frame;
	/** Emenda: os primeiros 12 ms do trecho novo se misturam com a sobra do anterior. */
	private int tail;
	private int blend;
	private boolean done;

	SongStream(Song song, Program program) {
		this.song = song;
		this.program = program;
		this.frame = start(0);
	}

	private int start(int index) {
		return frameAt(program.parts()[index].from());
	}

	private int frameAt(double seconds) {
		return (int) Math.min(song.frames(), Math.round(seconds * song.rate()));
	}

	@Override
	public AudioFormat getFormat() {
		return new AudioFormat(song.rate(), 16, song.channels(), true, false);
	}

	@Override
	public ByteBuffer read(int size) {
		ByteBuffer out = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
		int channels = song.channels();
		int fade = (int) (song.rate() * 0.012F);

		while (!done && out.remaining() >= channels * 2) {
			if (frame >= frameAt(program.parts()[part].to())) {
				next();
				continue;
			}

			float mix = blend < fade && tail + blend < song.frames() ? (float) blend / fade : 1;

			for (int c = 0; c < channels; c++) {
				float value = song.samples()[frame * channels + c] * mix;

				if (mix < 1) {
					value += song.samples()[(tail + blend) * channels + c] * (1 - mix);
				}

				out.putShort((short) value);
			}

			frame++;
			blend++;
		}

		out.flip();
		return out;
	}

	private void next() {
		int end = frame;

		if (part + 1 < program.parts().length) {
			part++;
		} else if (program.loop() >= 0) {
			part = program.loop();
		} else {
			done = true;
			return;
		}

		frame = start(part);
		// trechos seguidos não precisam de emenda
		tail = end;
		blend = frame == end ? Integer.MAX_VALUE / 2 : 0;
	}

	@Override
	public void close() {
	}
}
