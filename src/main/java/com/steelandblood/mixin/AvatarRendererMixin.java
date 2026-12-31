package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import com.steelandblood.client.HatLayer;
import com.steelandblood.item.Accessory;

/** Leva o acessório do jogador para o desenho dele. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
			at = @At("TAIL"))
	private void sab$hat(Avatar avatar, AvatarRenderState state, float partial, CallbackInfo info) {
		HatLayer.wear(state, avatar instanceof Player player ? Accessory.get(player) : ItemStack.EMPTY);
		com.steelandblood.client.CogLayer.carry(state, avatar instanceof Player player ? player : null);
	}
}
