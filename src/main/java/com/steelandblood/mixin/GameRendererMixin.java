package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.GameRenderer;

import com.steelandblood.client.BossCutscene;

/** Sem a mão do jogador na frente da cena. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void sab$hideHand(CallbackInfo info) {
		if (BossCutscene.active()) {
			info.cancel();
		}
	}
}
