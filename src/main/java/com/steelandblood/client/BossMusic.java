package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.BallerinaEntity;
import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.SoldierEntity;
import com.steelandblood.entity.WalkingBedEntity;

/** Decide qual parte da música tocar, olhando o estado do chefe. */
public final class BossMusic {
	private static BossSong playing;
	private static int state;
	private static SongStream.Score score;
	private static SongStream.Score wantedScore;

	private BossMusic() {
	}

	/** 0 parada, 1 fase 1, 2 fase 2, 3 final, 4 fase 3. */
	public static int state() {
		return state;
	}

	/** Para os testes: duração da música aberta pelo jogo, em segundos. */
	public static double checkSong(boolean bed) {
		SongStream.Score score = bed ? SongStream.CAMA : SongStream.FERREIRO;
		SongStream.Song song = SongStream.song(score.phaseOne().file());

		for (SongStream.Program program : new SongStream.Program[] {score.phaseOne(), score.phaseTwo()}) {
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

		if (wanted != state || wanted != 0 && wantedScore != score) {
			// o final toca até acabar, mesmo depois que o corpo some
			boolean keep = state == 3 && wanted == 0 && client.player.isAlive();

			if (!keep && playing != null) {
				playing.fadeOut();
				playing = null;
			}

			if (wanted != 0) {
				score = wantedScore;
				playing = new BossSong(score.of(wanted));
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
			int song = entity instanceof FerreiroEntity boss ? boss.song() : entity instanceof WalkingBedEntity bed ? bed.song()
					: entity instanceof BallerinaEntity dancer ? dancer.song() : entity instanceof SoldierEntity soldier ? soldier.song() : 0;

			if (song > 0) {
				Vec3 home = Vec3.atBottomCenterOf(entity instanceof FerreiroEntity boss ? boss.anchor()
						: entity instanceof BallerinaEntity dancer ? dancer.anchor() : entity instanceof SoldierEntity soldier ? soldier.anchor() : ((WalkingBedEntity) entity).anchor());
				double distance = client.player.position().distanceTo(home);

				if (distance < nearest) {
					nearest = distance;
					wanted = song;
					wantedScore = entity instanceof FerreiroEntity ? SongStream.FERREIRO
							: entity instanceof BallerinaEntity ? SongStream.BAILARINA : entity instanceof SoldierEntity ? SongStream.SOLDADO : SongStream.CAMA;
				}
			}
		}

		return wanted;
	}
}
