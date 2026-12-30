package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;

import com.steelandblood.client.StormSky;

/** A chuva do Lago Fundo cai só no lago. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
	private void sab$dry(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> info) {
		float natural = ((LevelRainAccessor) this).sab$naturalRain();

		if (StormSky.isDry((ClientLevel) (Object) this, pos.getX(), pos.getZ(), natural)) {
			info.setReturnValue(Biome.Precipitation.NONE);
		}
	}
}
