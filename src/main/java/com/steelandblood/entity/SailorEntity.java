package com.steelandblood.entity;

import java.util.List;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.BossAreas;

/** Marujo da Garrafa: caranguejo que mora numa garrafa. Belisca, atira a rolha e se fecha quando apanha. */
public class SailorEntity extends AnimatedMob implements Enemy {
	public static final float PINCH_DAMAGE = 2;
	public static final float CORK_DAMAGE = 2;
	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int PINCH = 2;
	public static final int SHOOT = 3;
	public static final int CLOSE = 4;
	public static final int SHUT = 5;
	public static final int OPEN = 6;
	public static final List<String> FILES = List.of("idle", "walk", "pinch", "shoot", "close", "shut", "open");
	private static final int SHUT_TICKS = 45;

	private int cooldown = 30;
	private int shell;
	private Vec3 wander;

	public SailorEntity(EntityType<? extends SailorEntity> type, Level level) {
		super(type, level);
		xpReward = 6;
	}

	@Override
	protected void tickDeath() {
		Tumble.tick(this, Blocks.GREEN_STAINED_GLASS.defaultBlockState(), SoundEvents.GLASS_BREAK, 1.1F);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 22)
				.add(Attributes.MOVEMENT_SPEED, 0.27)
				.add(Attributes.ARMOR, 4)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 18);
	}

	@Override
	protected void registerGoals() {
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public void play(int anim) {
		if (animId() != anim) {
			start(anim);
		}
	}

	/** Fechado na garrafa, nada machuca. */
	public boolean isShut() {
		return animId() == SHUT || animId() == CLOSE && animTicks > 4;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		animTicks++;
		cooldown = Math.max(0, cooldown - 1);
		shell = Math.max(0, shell - 1);
		LivingEntity target = getTarget();

		if (target != null && (!target.isAlive() || BossAreas.contains(level, target.blockPosition()))) {
			setTarget(null);
			target = null;
		}

		if (tickCount % 20 == 0 && !hasCustomName() && BossAreas.contains(level, blockPosition())) {
			discard();
			return;
		}

		switch (animId()) {
			case PINCH -> {
				stand(target);

				if (animTicks == 7 && target != null && distanceTo(target) < 2.6) {
					target.hurtServer(level, damageSources().mobAttack(this), PINCH_DAMAGE);
					sound(ModEntities.SAILOR_PINCH, 1.0F, 1.0F);
				}

				finish(16, 24, IDLE);
			}
			case SHOOT -> {
				stand(target);

				if (animTicks == 10 && target != null) {
					sound(ModEntities.SAILOR_CORK, 1.4F, 1.0F);
					LakeShotEntity.shoot(level, this, LakeShotEntity.CORK, position().add(0, 2, 0), target.position(), 8, CORK_DAMAGE);
				}

				finish(28, 70, IDLE);
			}
			case CLOSE -> {
				stand(null);
				finish(8, 0, SHUT);
			}
			case SHUT -> {
				stand(null);
				finish(SHUT_TICKS, 0, OPEN);
			}
			case OPEN -> finish(8, 6, IDLE);
			default -> roam(target);
		}
	}

	private void stand(LivingEntity target) {
		getNavigation().stop();

		if (target != null) {
			face(target.position(), 20);
		}
	}

	private void finish(int length, int pause, int next) {
		if (animTicks >= length) {
			cooldown = Math.max(cooldown, pause);
			start(next);
		}
	}

	private void roam(LivingEntity target) {
		if (animId() == WALK && animTicks % 5 == 0) {
			sound(ModEntities.SAILOR_STEP, 0.35F, 0.9F + random.nextFloat() * 0.3F);
		}

		if (target == null) {
			if (wander == null || tickCount % 90 == 0) {
				wander = random.nextInt(3) == 0 ? position()
						: position().add(random.nextDouble() * 12 - 6, 0, random.nextDouble() * 12 - 6);
				getNavigation().moveTo(wander.x, wander.y, wander.z, 0.6);
			}

			play(getNavigation().isDone() ? IDLE : WALK);
			return;
		}

		double distance = distanceTo(target);

		if (cooldown == 0 && distance < 2.1) {
			start(PINCH);
			return;
		}

		if (cooldown == 0 && distance > 3.5 && distance < 12 && random.nextInt(12) == 0 && hasLineOfSight(target)) {
			start(SHOOT);
			return;
		}

		if (distance > 1.7) {
			if (tickCount % 6 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}

			play(WALK);
		} else {
			stand(target);
			play(IDLE);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isShut() && source.getEntity() != null) {
			sound(ModEntities.SAILOR_CLINK, 1.0F, 0.9F + random.nextFloat() * 0.2F);
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.2, getZ(), 6, 0.3, 0.4, 0.3, 0.1);
			return false;
		}

		boolean hurt = super.hurtServer(level, source, amount);

		if (hurt && isAlive() && shell == 0 && source.getEntity() != null && random.nextInt(100) < 45) {
			hide();
		}

		return hurt;
	}

	/** Recolhe as patas para dentro da garrafa. */
	public void hide() {
		shell = 200;
		getNavigation().stop();
		start(CLOSE);
		sound(ModEntities.SAILOR_CLOSE, 1.0F, 1.0F);
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.SAILOR_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.SAILOR_DEATH;
	}
}
