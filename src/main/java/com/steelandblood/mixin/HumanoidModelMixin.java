package com.steelandblood.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.steelandblood.client.CogLayer;

/** O corpo (e a armadura) de quem carrega uma engrenagem se dobra com o peso. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void sab$weight(HumanoidRenderState state, CallbackInfo info) {
		CogLayer.bend((HumanoidModel<?>) (Object) this, state);
	}
}
