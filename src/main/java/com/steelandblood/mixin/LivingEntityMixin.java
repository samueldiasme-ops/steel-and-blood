package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import com.steelandblood.item.PatchworkBlanketItem;

/** Debaixo do Cobertor de Retalhos, nenhum monstro escolhe o jogador como alvo. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Inject(method = "canBeSeenAsEnemy", at = @At("HEAD"), cancellable = true)
	private void sab$underBlanket(CallbackInfoReturnable<Boolean> info) {
		if ((Object) this instanceof Player player && PatchworkBlanketItem.isHiding(player)) {
			info.setReturnValue(false);
		}
	}
}
