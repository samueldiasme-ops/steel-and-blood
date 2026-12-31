package com.steelandblood.client;

import java.util.concurrent.CompletableFuture;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;

import com.steelandblood.entity.ModEntities;

/** Um "disco" tocando um programa da música; sai suave quando outro entra. */
final class BossSong extends AbstractTickableSoundInstance implements FabricSoundInstance, MusicVolume.Song {
	/** Um pouco abaixo do máximo, para os golpes continuarem audíveis. */
	private static final float LEVEL = 0.6F;

	private final SongStream.Program program;
	private int leaving = -1;
	/** Abaixa enquanto o Metre Mei fala. */
	private float duck = 1;

	BossSong(SongStream.Program program) {
		super(ModEntities.MUSIC, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
		this.program = program;
		this.volume = LEVEL;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
	}

	/** Começa a sair em "ticks" ticks. */
	void fadeOut() {
		if (leaving < 0) {
			leaving = 12;
		}
	}

	@Override
	public void tick() {
		duck += ((MeiCall.active() ? 0.3F : 1) - duck) * 0.15F;
		volume = LEVEL * duck;

		if (leaving >= 0) {
			volume = LEVEL * duck * leaving / 12.0F;

			if (leaving-- == 0) {
				stop();
			}
		}
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier id, boolean repeat) {
		return CompletableFuture.supplyAsync(() -> new SongStream(SongStream.song(program.file()), program));
	}
}
