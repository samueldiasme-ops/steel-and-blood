package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.player.LocalPlayer;

import com.steelandblood.client.BossCutscene;

/** O jogador fica parado enquanto assiste. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
	@Inject(method = "isControlledCamera", at = @At("HEAD"), cancellable = true)
	private void sab$watch(CallbackInfoReturnable<Boolean> info) {
		if (BossCutscene.active()) {
			info.setReturnValue(false);
		}
	}

	/** Com as duas engrenagens maiores nas costas não dá para correr. */
	@Inject(method = "isSprintingPossible", at = @At("HEAD"), cancellable = true)
	private void sab$heavy(boolean flying, CallbackInfoReturnable<Boolean> info) {
		if (com.steelandblood.world.Cogs.carried((LocalPlayer) (Object) this) >= com.steelandblood.world.Cogs.COPPER) {
			info.setReturnValue(false);
		}
	}
}
