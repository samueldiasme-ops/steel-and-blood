package com.steelandblood.entity;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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

/**
 * Marujo da Garrafa: caranguejo que mora numa garrafa com um navio dentro. Belisca, atira a rolha, se fecha
 * quando apanha e sai rolando; depois de rolar fica tonto.
 */
public class SailorEntity extends AnimatedMob implements Enemy {
	public static final float PINCH_DAMAGE = 2;
	public static final float CORK_DAMAGE = 2;
	public static final float ROLL_DAMAGE = 4;
	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int NOTICE = 2;
	public static final int PINCH = 3;
	public static final int SHOOT = 4;
	public static final int CLOSE = 5;
	public static final int SHUT = 6;
	public static final int OPEN = 7;
	public static final int ROLL = 8;
	public static final int DIZZY = 9;
	public static final int DEATH = 10;
	public static final List<String> FILES =
			List.of("idle", "walk", "notice", "pinch", "shoot", "close", "shut", "open", "roll", "dizzy", "death");
	private static final int SHUT_TICKS = 45;
	/** Tomba até o tique 9, rola por 20. */
	private static final int TIPPED = 9;
	private static final int ROLL_TICKS = 29;
	/** Combina com o giro da animação: 45 graus por tique. */
	private static final double ROLL_SPEED = 0.41;
	/** Na morte: a rolha salta, a garrafa estoura, e ele some. */
	private static final int POPPED = 12;
	public static final int SHATTERED = 29;
	public static final int DEATH_TICKS = 88;

	private int cooldown = 20;
	private int shell;
	private int shots;
	private int unseen = 200;
	private boolean angry;
	private boolean slammed;
	private Vec3 wander;

	public SailorEntity(EntityType<? extends SailorEntity> type, Level level) {
		super(type, level);
		xpReward = 6;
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
		return animId() == SHUT || animId() == ROLL || animId() == CLOSE && animTicks > 4;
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
			case NOTICE -> {
				stand(target);
				finish(26, 8, IDLE);
			}
			case PINCH -> {
				stand(target);

				if (animTicks == 7 && target != null && distanceTo(target) < 2.6) {
					target.hurtServer(level, damageSources().mobAttack(this), PINCH_DAMAGE);
					sound(ModEntities.SAILOR_PINCH, 1.0F, 1.0F);
				}

				finish(16, 24, IDLE);
			}
			case SHOOT -> shootTick(level, target);
			case CLOSE -> {
				stand(target);
				finish(8, 0, SHUT);
			}
			case SHUT -> {
				stand(angry ? target : null);

				if (angry && target != null && animTicks >= 14) {
					roll();
				} else if (animTicks >= SHUT_TICKS) {
					sound(ModEntities.SAILOR_OPEN, 1.0F, 1.0F);
					start(OPEN);
				}
			}
			case OPEN -> finish(8, 6, IDLE);
			case ROLL -> rollTick(level, target);
			case DIZZY -> {
				stand(null);
				finish(40, 20, IDLE);
			}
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
		if (animId() == WALK && animTicks % 4 == 0) {
			sound(ModEntities.SAILOR_STEP, 0.35F, 0.9F + random.nextFloat() * 0.3F);
		}

		if (target == null) {
			unseen++;

			if (wander == null || tickCount % 90 == 0) {
				wander = random.nextInt(3) == 0 ? position()
						: position().add(random.nextDouble() * 12 - 6, 0, random.nextDouble() * 12 - 6);
				getNavigation().moveTo(wander.x, wander.y, wander.z, 0.6);
			}

			play(getNavigation().isDone() ? IDLE : WALK);
			return;
		}

		double distance = distanceTo(target);

		if (unseen > 160 && distance > 3) {
			// viu alguém depois de um tempo sozinho: bate continência antes de atacar
			unseen = 0;
			start(NOTICE);
			sound(ModEntities.SAILOR_SALUTE, 1.2F, 1.0F);
			return;
		}

		unseen = 0;

		if (cooldown == 0 && distance < 2.1) {
			start(PINCH);
			sound(ModEntities.SAILOR_AIM, 0.9F, 1.0F);
			return;
		}

		if (cooldown == 0 && distance > 3.5 && distance < 12 && random.nextInt(9) == 0 && hasLineOfSight(target)) {
			// uma rolha, depois uma rolada
			if (shots > 0 && distance < 8.5) {
				hide();
				angry = true;
			} else {
				shoot();
			}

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

	/** Sacode a garrafa e mira o gargalo. */
	public void shoot() {
		shots++;
		getNavigation().stop();
		start(SHOOT);
		sound(ModEntities.SAILOR_SHAKE, 1.1F, 1.0F);
	}

	private void shootTick(ServerLevel level, LivingEntity target) {
		stand(target);

		if (animTicks == 10 && target != null) {
			sound(ModEntities.SAILOR_CORK, 1.4F, 1.0F);
			Vec3 neck = ahead(1.2, 0).add(0, 1.7, 0);
			level.sendParticles(ParticleTypes.SPLASH, neck.x, neck.y, neck.z, 16, 0.15, 0.15, 0.15, 0.2);
			LakeShotEntity.shoot(level, this, LakeShotEntity.CORK, neck, target.position(), 8, CORK_DAMAGE);
		}

		if (animTicks == 25) {
			sound(ModEntities.SAILOR_PLUG, 0.9F, 1.0F);
		}

		finish(32, 45, IDLE);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isShut() && source.getEntity() != null) {
			sound(ModEntities.SAILOR_CLINK, 1.0F, 0.9F + random.nextFloat() * 0.2F);
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.2, getZ(), 6, 0.3, 0.4, 0.3, 0.1);
			return false;
		}

		boolean hurt = super.hurtServer(level, source, amount);

		if (hurt && isAlive() && shell == 0 && animId() != DIZZY && source.getEntity() != null && random.nextInt(100) < 45) {
			hide();
			angry = random.nextInt(100) < 65;
		}

		return hurt;
	}

	/** Recolhe as patas para dentro da garrafa. */
	public void hide() {
		shell = 200;
		angry = false;
		getNavigation().stop();
		start(CLOSE);
		sound(ModEntities.SAILOR_CLOSE, 1.0F, 1.0F);
	}

	/** Tomba e sai rolando para cima do alvo. */
	public void roll() {
		shots = 0;
		angry = false;
		slammed = false;
		getNavigation().stop();
		start(ROLL);
		sound(ModEntities.SAILOR_ROLL, 1.3F, 1.0F);
	}

	private void rollTick(ServerLevel level, LivingEntity target) {
		if (animTicks <= TIPPED) {
			// mira até um instante antes de sair; depois segue reto
			if (target != null && animTicks < TIPPED - 1) {
				face(target.position(), 30);
			}

			setDeltaMovement(0, getDeltaMovement().y, 0);
			return;
		}

		Vec3 way = ahead(1, 0).subtract(position()).normalize();

		if (animTicks > TIPPED + 2 && horizontalCollision || animTicks >= ROLL_TICKS
				|| BossAreas.contains(level, BlockPos.containing(position().add(way)))) {
			if (animTicks < ROLL_TICKS) {
				sound(ModEntities.SAILOR_CLINK, 1.4F, 0.7F);
			}

			setDeltaMovement(0, getDeltaMovement().y, 0);
			start(DIZZY);
			sound(ModEntities.SAILOR_DIZZY, 1.0F, 1.0F);
			return;
		}

		setDeltaMovement(way.x * ROLL_SPEED, getDeltaMovement().y, way.z * ROLL_SPEED);

		if (animTicks % 3 == 0 && onGround()) {
			debris(level, position().add(0, -0.2, 0), level.getBlockState(blockPosition().below()), 5, 0.3);
		}

		for (ServerPlayer player : level.players()) {
			if (!slammed && player.isAlive() && !player.isSpectator()
					&& player.getBoundingBox().intersects(getBoundingBox().inflate(0.15, -0.3, 0.15))
					&& player.hurtServer(level, damageSources().mobAttack(this), ROLL_DAMAGE)) {
				slammed = true;
				launch(player, 0.65, 0.38);
				sound(ModEntities.SAILOR_SLAM, 1.3F, 1.0F);
			}
		}
	}

	/** A garrafa racha e estoura; o navio vai embora navegando, e o caranguejo fica sem casa. */
	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		setDeltaMovement(0, getDeltaMovement().y, 0);

		if (deathTime >= POPPED && deathTime < SHATTERED && deathTime % 2 == 0) {
			level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 2.2, getZ(), 14, 0.12, 0.2, 0.12, 0.3);
			level.sendParticles(ParticleTypes.FALLING_WATER, getX(), getY() + 2.5, getZ(), 4, 0.35, 0.2, 0.35, 0);
		}

		if (deathTime == SHATTERED) {
			debris(level, position().add(0, 1, 0), Tumble.dust("green_stained_glass"), 40, 0.4);
			splash(level, position(), 50, 0.7);
		}

		if (deathTime > SHATTERED + 6 && deathTime < 74 && deathTime % 5 == 0) {
			level.sendParticles(ParticleTypes.BUBBLE_POP, getX(), getY() + 1 + (deathTime - SHATTERED) * 0.07, getZ(), 4, 0.4, 0.2, 0.4, 0.02);
		}

		if (deathTime == 60) {
			debris(level, position().add(0, -0.2, 0), level.getBlockState(blockPosition().below()), 14, 0.5);
		}

		if (deathTime > 78 && deathTime < 86) {
			level.sendParticles(ParticleTypes.BUBBLE_POP, getX(), getY() + 0.2, getZ(), 10, 0.5, 0.1, 0.5, 0.03);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return animId() == IDLE || animId() == WALK ? ModEntities.SAILOR_IDLE : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 180;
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
