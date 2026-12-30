package com.steelandblood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.world.entity.LivingEntity;

import com.steelandblood.entity.Tumble;

/** Deita o corpo de um mob que acabou de morrer. Chamado depois do giro do corpo. */
final class Fall {
	private Fall() {
	}

	/** Ticks desde o golpe final; 0 se está vivo. */
	static float time(LivingEntity mob, float partial) {
		return mob.deathTime > 0 ? mob.deathTime + partial : 0;
	}

	/** Metade da espessura do corpo deitado, para as costas ficarem no chão e não dentro dele. */
	static void apply(PoseStack pose, float time, float thickness) {
		if (time <= 0) {
			return;
		}

		float angle = Tumble.angle(time);
		pose.translate(0, thickness * Math.sin(Math.toRadians(angle)) - Tumble.sink(time) * thickness * 1.6, 0);
		pose.rotateDegrees(Axis.XP, -angle);
	}
}
