package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.Level;

import com.steelandblood.world.DesertSun;
import com.steelandblood.world.EndlessNight;

/** O relógio do dia entra por cima dos biomas; a Noite sem Fim precisa entrar por cima do relógio. */
@Mixin(EnvironmentAttributeSystem.Builder.class)
abstract class SkyLayersMixin {
	@Inject(method = "addDefaultLayers", at = @At("RETURN"))
	private void sab$endlessNight(Level level, CallbackInfoReturnable<EnvironmentAttributeSystem.Builder> info) {
		EndlessNight.addTo((EnvironmentAttributeSystem.Builder) (Object) this, level);
		DesertSun.addTo((EnvironmentAttributeSystem.Builder) (Object) this, level);
		com.steelandblood.world.MirrorLake.addTo((EnvironmentAttributeSystem.Builder) (Object) this, level);
	}
}
