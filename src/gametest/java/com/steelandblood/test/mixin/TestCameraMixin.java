package com.steelandblood.test.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.test.FilmCamera;

/** Nos vídeos dos testes, a câmera fica parada ao lado da luta. */
@Mixin(Camera.class)
abstract class TestCameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void sabtest$film(float partial, CallbackInfo info) {
		if (FilmCamera.at != null) {
			detached = true;
			setRotation(FilmCamera.yaw, FilmCamera.pitch);
			setPosition(FilmCamera.at);
		}
	}
}
