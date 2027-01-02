package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.client.BossCutscene;

/** Nas cenas do chefe, a câmera segue o roteiro em vez dos olhos do jogador. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void sab$film(float partial, CallbackInfo info) {
		BossCutscene.Shot shot = BossCutscene.shot(partial);

		if (shot != null) {
			detached = true;
			setRotation(shot.yaw(), shot.pitch());
			setPosition(shot.position());
		}
	}

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void sab$lens(float partial, CallbackInfoReturnable<Float> info) {
		if (BossCutscene.active()) {
			info.setReturnValue(BossCutscene.lens(partial));
		}
	}
}
