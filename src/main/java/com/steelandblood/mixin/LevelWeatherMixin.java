package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.Level;

import com.steelandblood.client.StormSky;

/** Na tela do jogador, o tempo do Lago Fundo é outro. */
@Mixin(Level.class)
abstract class LevelWeatherMixin {
	@Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
	private void sab$rain(float partial, CallbackInfoReturnable<Float> info) {
		Level level = (Level) (Object) this;

		if (level.isClientSide()) {
			info.setReturnValue(StormSky.rain(level, info.getReturnValue(), partial));
		}
	}

	@Inject(method = "getThunderLevel", at = @At("RETURN"), cancellable = true)
	private void sab$thunder(float partial, CallbackInfoReturnable<Float> info) {
		Level level = (Level) (Object) this;

		if (level.isClientSide()) {
			info.setReturnValue(StormSky.thunder(level, info.getReturnValue(), partial));
		}
	}
}
