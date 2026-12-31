package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

import com.steelandblood.client.MusicVolume;

/** As músicas do mod seguem a barra delas, e não a barra de música do Minecraft. */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
	@Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("HEAD"), cancellable = true)
	private void sab$song(SoundInstance sound, CallbackInfoReturnable<Float> info) {
		if (sound instanceof MusicVolume.Song) {
			info.setReturnValue(MusicVolume.of(sound.getVolume()));
		}
	}
}
