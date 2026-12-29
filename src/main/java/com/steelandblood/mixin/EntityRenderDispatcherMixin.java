package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import com.steelandblood.entity.BlanketEntity;
import com.steelandblood.entity.WalkingBedEntity;

/** Quem está na boca da Cama Andante ou debaixo do cobertor não aparece por fora (nem a armadura). */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void sab$swallowed(Entity entity, Frustum frustum, double x, double y, double z, float partial,
			CallbackInfoReturnable<Boolean> info) {
		BlanketEntity blanket = entity instanceof Player ? BlanketEntity.over(entity) : null;

		if (entity.getVehicle() instanceof WalkingBedEntity || blanket != null && blanket.isCovering()) {
			info.setReturnValue(false);
		}
	}
}
