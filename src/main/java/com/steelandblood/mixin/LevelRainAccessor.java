package com.steelandblood.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.Level;

/** A chuva de verdade do mundo, sem a tempestade do lago. */
@Mixin(Level.class)
public interface LevelRainAccessor {
	@Accessor("rainLevel")
	float sab$naturalRain();
}
