package com.steelandblood.entity;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A queda dos mobs comuns: perdem o equilíbrio, tombam, quicam no chão e só então somem. */
public final class Tumble {
	/** Do golpe final até sumir. */
	public static final int TICKS = 34;
	/** O corpo bate no chão. */
	public static final int HIT = 13;

	private Tumble() {
	}

	/** Bloco que dá a cor da poeira. */
	static BlockState dust(String block) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(block)).defaultBlockState();
	}

	/** Troca do tickDeath comum; vale no servidor e no cliente. */
	static void tick(LivingEntity mob, BlockState dust, SoundEvent thud, float pitch) {
		mob.deathTime++;

		if (!(mob.level() instanceof ServerLevel level)) {
			return;
		}

		if (mob.deathTime == HIT) {
			float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
			double back = mob.getBbHeight() * 0.5;
			double x = mob.getX() + Mth.sin(yaw) * back;
			double z = mob.getZ() - Mth.cos(yaw) * back;
			double spread = mob.getBbHeight() * 0.22;
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, dust), x, mob.getY() + 0.2, z, 26, spread, 0.1, spread, 0.1);
			level.sendParticles(ParticleTypes.CLOUD, x, mob.getY() + 0.1, z, 6, spread, 0.05, spread, 0.02);
			level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), thud, SoundSource.HOSTILE, 1.0F, pitch);
		}

		if (mob.deathTime >= TICKS && !mob.isRemoved()) {
			level.broadcastEntityEvent(mob, EntityEvent.POOF);
			mob.remove(Entity.RemovalReason.KILLED);
		}
	}

	/** Quanto o corpo já tombou, em graus: acelera, bate, quica e assenta. */
	public static float angle(float time) {
		if (time <= 0) {
			return 0;
		}

		if (time < HIT) {
			// primeiro cambaleia para a frente, depois cai de costas
			float r = time / HIT;
			return -9 * Mth.sin(Math.min(1, r / 0.38F) * Mth.PI) * (r < 0.38F ? 1 : 0) + 90 * r * r * r;
		}

		float r = Math.min(1, (time - HIT) / 7);
		return 90 - 13 * Mth.sin(r * Mth.PI) * (1 - r * 0.4F);
	}

	/** Afunda no fim, logo antes de virar fumaça. */
	public static float sink(float time) {
		float r = Math.clamp((time - TICKS + 7) / 7, 0.0F, 1.0F);
		return r * r;
	}
}
