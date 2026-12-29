package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.FerreiroEntity;

/** Decide qual parte da música tocar, olhando o estado do chefe. */
public final class BossMusic {
	private static BossSong playing;
	private static int state;

	private BossMusic() {
	}

	/** 0 parada, 1 fase 1, 2 fase 2, 3 final. */
	public static int state() {
		return state;
	}

	/** Para os testes: duração da música aberta pelo jogo, em segundos. */
	public static double checkSong() {
		SongStream.Song song = SongStream.song();

		for (SongStream.Program program : new SongStream.Program[] {SongStream.PHASE_ONE, SongStream.PHASE_TWO}) {
			SongStream stream = new SongStream(song, program);

			// 4 minutos seguidos: os dois laços precisam continuar entregando som
			for (int second = 0; second < 240; second++) {
				if (!stream.read((int) song.rate() * song.channels() * 2).hasRemaining()) {
					throw new IllegalStateException("a música parou aos " + second + " s");
				}
			}
		}

		return song.frames() / (double) song.rate();
	}

	public static void tick(Minecraft client) {
		if (client.level == null || client.player == null) {
			if (playing != null) {
				client.getSoundManager().stop(playing);
				playing = null;
			}

			state = 0;
			return;
		}

		int wanted = client.player.isAlive() ? wanted(client) : 0;

		if (wanted != state) {
			// o final toca até acabar, mesmo depois que o corpo some
			boolean keep = state == 3 && wanted == 0 && client.player.isAlive();

			if (!keep && playing != null) {
				playing.fadeOut();
				playing = null;
			}

			if (wanted != 0) {
				playing = new BossSong(wanted == 1 ? SongStream.PHASE_ONE
						: wanted == 2 ? SongStream.PHASE_TWO : SongStream.FINALE);
				client.getSoundManager().play(playing);
			}

			state = wanted;
		}

		// a música normal do Minecraft fica quieta durante a luta
		if (state != 0) {
			client.getMusicManager().stopPlaying();
		}
	}

	private static int wanted(Minecraft client) {
		int wanted = 0;
		double nearest = 48;

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof FerreiroEntity boss && boss.song() > 0) {
				double distance = client.player.position().distanceTo(Vec3.atBottomCenterOf(boss.anchor()));

				if (distance < nearest) {
					nearest = distance;
					wanted = boss.song();
				}
			}
		}

		return wanted;
	}
}
