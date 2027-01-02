package com.steelandblood.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.world.BossAreas;
import com.steelandblood.world.OakShape;
import com.steelandblood.world.PeakSpawner;

/**
 * A Última Maçã: dorme igual a um carvalho comum, com uma maçã dourada pendurada, e acorda quando alguém chega perto.
 * Quando morre, finca as raízes e volta a ser uma árvore de verdade.
 */
public class LastAppleEntity extends AnimatedMob implements Enemy {
	public static final float SWING_DAMAGE = 10;
	public static final float SNOW_DAMAGE = 5;
	/** Dormindo é o primeiro: é assim que ela nasce. */
	public static final int SLEEP = 0;
	public static final int WAKE = 1;
	public static final int IDLE = 2;
	public static final int WALK = 3;
	public static final int SWING = 4;
	public static final int SHAKE = 5;
	public static final int ROOT = 6;
	public static final int DEATH = 7;
	/** Chegou a esta distância do tronco, ela acorda. */
	public static final double NEAR = 4.5;
	public static final int WAKE_TICKS = 30;
	public static final int SWING_HIT = 16;
	private static final int SWING_TICKS = 34;
	public static final double SWING_REACH = 4.4;
	/** A neve cai em três levas, só embaixo da copa. */
	public static final int SNOWS = 18;
	public static final int SNOW_EVERY = 12;
	public static final double SNOW_RADIUS = 3;
	private static final int SHAKE_TICKS = 54;
	private static final int ROOT_TICKS = 30;
	private static final int DEATH_ALIGNS = 24;
	public static final int APPLE_FALLS = 38;
	public static final int DEATH_TICKS = 60;
	/** Onde a maçã pende: para a frente, para o lado e a altura. */
	public static final Vec3 APPLE = new Vec3(1.55, 2.5, 1.7);

	private static final ResourceKey<DamageType> ARM = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("ultima_maca"));
	private static final ResourceKey<DamageType> SNOW = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("neve_da_copa"));
	private static final EntityDimensions TRUNK = EntityDimensions.scalable(1.0F, 3.0F).withEyeHeight(2.4F);

	private int cooldown;
	private int alone;
	private Vec3 from;
	private float fromYaw;
	private DamageSource killer;
	private boolean plants;

	public LastAppleEntity(EntityType<? extends LastAppleEntity> type, Level level) {
		super(type, level);
		xpReward = 20;
		refreshDimensions();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 90)
				.add(Attributes.MOVEMENT_SPEED, 0.17)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 18);
	}

	@Override
	protected void registerGoals() {
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	public boolean isAsleep() {
		return animId() == SLEEP;
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		return isAsleep() ? TRUNK : super.getDefaultDimensions(pose);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		refreshDimensions();
	}

	@Override
	protected void start(int id) {
		super.start(id);
		refreshDimensions();
	}

	public void play(int anim) {
		if (animId() != anim) {
			start(anim);
		}
	}

	/** Dormindo, o tronco é duro como o de qualquer árvore. */
	@Override
	public boolean canBeCollidedWith(Entity other) {
		return isAsleep() && isAlive();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	/** Uma árvore não some na frente de quem está olhando. */
	@Override
	public boolean removeWhenFarAway(double distance) {
		return distance > 110 * 110;
	}

	/** De que lado a copa está: 0 a 3, um quarto de volta cada. */
	public int quarter() {
		return Math.round(getYRot() / 90) & 3;
	}

	// ---------- um tique por vez

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		animTicks++;
		cooldown = Math.max(0, cooldown - 1);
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
			case SLEEP -> sleepTick(level);
			case WAKE -> wakeTick(level, target);
			case SWING -> swingTick(level, target);
			case SHAKE -> shakeTick(level);
			case ROOT -> rootTick(level);
			default -> roam(level, target);
		}
	}

	private void finish(int length, int pause) {
		if (animTicks >= length) {
			cooldown = Math.max(cooldown, pause);
			start(IDLE);
		}
	}

	private static boolean isPrey(ServerPlayer player) {
		return player.isAlive() && !player.isSpectator() && !player.isCreative();
	}

	private void leaves(ServerLevel level, double high, int count, double spread) {
		debris(level, position().add(0, high, 0), Blocks.OAK_LEAVES.defaultBlockState(), count, spread);
	}

	private void snow(ServerLevel level, double high, int count, double spread) {
		level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + high, getZ(), count, spread, 0.2, spread, 0.02);
		debris(level, position().add(0, high, 0), Blocks.SNOW_BLOCK.defaultBlockState(), count / 2, spread);
	}

	// ---------- dormindo

	private void sleepTick(ServerLevel level) {
		getNavigation().stop();
		setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
		setTarget(null);

		if (animTicks == 1) {
			// no meio do bloco e virada para um dos quatro lados, como qualquer árvore
			Vec3 middle = Vec3.atBottomCenterOf(blockPosition());
			snapTo(middle.x, getY(), middle.z, quarter() * 90, 0);
		}

		turnTo(quarter() * 90);

		if (animTicks % 170 == 60) {
			sound(ModEntities.LAST_APPLE_LEAVES, 0.5F, 0.9F + random.nextFloat() * 0.2F);
		}

		if (animTicks < 10) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			Vec3 way = player.position().subtract(position());

			if (isPrey(player) && way.horizontalDistance() < NEAR && Math.abs(way.y) < 5) {
				setTarget(player);
				wake();
				return;
			}
		}
	}

	public void wake() {
		alone = 0;
		start(WAKE);
		sound(ModEntities.LAST_APPLE_WAKE, 1.6F, 1);
	}

	private void wakeTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (animTicks == 2) {
			snow(level, 3.2, 40, 1.4);
			leaves(level, 3, 20, 1.3);
		}

		if (animTicks > 10 && animTicks < 24) {
			debris(level, position(), level.getBlockState(blockPosition().below()), 6, 0.6);
		}

		if (animTicks > 14 && target != null) {
			face(target.position(), 12);
		}

		finish(WAKE_TICKS, 8);
	}

	// ---------- voltar a dormir

	private void settle(int ticks, int length) {
		if (ticks <= 1 || from == null) {
			from = position();
			fromYaw = getYRot();
		}

		float done = Math.clamp(ticks / (float) length, 0.0F, 1.0F);
		done = done * done * (3 - 2 * done);
		Vec3 middle = Vec3.atBottomCenterOf(blockPosition());
		setDeltaMovement(0, 0, 0);
		setPos(Mth.lerp(done, from.x, middle.x), getY(), Mth.lerp(done, from.z, middle.z));
		turnTo(fromYaw + Mth.wrapDegrees(Math.round(fromYaw / 90) * 90 - fromYaw) * done);
	}

	private void rootTick(ServerLevel level) {
		getNavigation().stop();
		settle(animTicks, ROOT_TICKS / 2);

		if (animTicks > 12 && animTicks < 24) {
			debris(level, position(), level.getBlockState(blockPosition().below()), 5, 0.6);
		}

		if (animTicks >= ROOT_TICKS) {
			from = null;
			start(SLEEP);
		}
	}

	// ---------- perseguir

	private void roam(ServerLevel level, LivingEntity target) {
		if (animId() == WALK && animTicks % 14 == 6) {
			sound(ModEntities.LAST_APPLE_STEP, 0.9F, 0.92F + random.nextFloat() * 0.16F);
			snow(level, 2.9, 5, 1.3);
		}

		if (target == null) {
			getNavigation().stop();
			play(IDLE);

			if (++alone > 80 && onGround()) {
				from = null;
				start(ROOT);
				sound(ModEntities.LAST_APPLE_ROOT, 1.2F, 1);
			}

			return;
		}

		alone = 0;
		double distance = target.position().subtract(position()).horizontalDistance();

		if (cooldown == 0 && distance < SNOW_RADIUS - 0.3 && random.nextInt(5) < 2) {
			shake();
			return;
		}

		if (cooldown == 0 && distance < SWING_REACH - 0.9 && Math.abs(target.getY() - getY()) < 3) {
			swing();
			return;
		}

		if (distance > 2) {
			if (tickCount % 6 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1);
			}

			play(WALK);
		} else {
			getNavigation().stop();
			face(target.position(), 8);
			play(IDLE);
		}
	}

	// ---------- braçada

	public void swing() {
		getNavigation().stop();
		start(SWING);
		sound(ModEntities.LAST_APPLE_ARM, 1.3F, 1);
	}

	private void swingTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null && animTicks < SWING_HIT - 5) {
			face(target.position(), 9);
		}

		if (animTicks == SWING_HIT) {
			Vec3 front = ahead(1, 0).subtract(position()).normalize();
			boolean any = false;

			for (ServerPlayer player : level.players()) {
				Vec3 way = player.position().subtract(position());
				Vec3 flat = way.multiply(1, 0, 1);

				if (isPrey(player) && flat.length() < SWING_REACH && way.y > -1.5 && way.y < 2.6
						&& (flat.length() < 0.9 || flat.normalize().dot(front) > 0.25) && damage(level, player, ARM, SWING_DAMAGE)) {
					launch(player, 1.15, 0.42);
					any = true;
				}
			}

			if (any) {
				sound(ModEntities.LAST_APPLE_HIT, 1.3F, 1);
			}

			Vec3 hand = ahead(2.4, 0);
			debris(level, hand.add(0, 1.4, 0), Blocks.OAK_LEAVES.defaultBlockState(), 14, 0.5);
		}

		finish(SWING_TICKS, 24);
	}

	// ---------- neve da copa

	public void shake() {
		getNavigation().stop();
		start(SHAKE);
		sound(ModEntities.LAST_APPLE_SHAKE, 1.4F, 1);
	}

	private void shakeTick(ServerLevel level) {
		getNavigation().stop();

		if (animTicks < SNOWS && animTicks % 3 == 0) {
			snow(level, 2.9, 8, 1.4);
		}

		int since = animTicks - SNOWS;

		if (since >= 0 && since % SNOW_EVERY == 0 && since / SNOW_EVERY < 3) {
			sound(ModEntities.LAST_APPLE_SNOW, 1.3F, 0.95F + random.nextFloat() * 0.1F);
			debris(level, position(), Blocks.SNOW_BLOCK.defaultBlockState(), 50, 1.5);

			for (ServerPlayer player : level.players()) {
				Vec3 way = player.position().subtract(position());

				if (isPrey(player) && way.horizontalDistance() < SNOW_RADIUS && way.y > -1.5 && way.y < 3 && damage(level, player, SNOW, SNOW_DAMAGE)) {
					player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1));
					player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() - 10, player.getTicksFrozen() + 50));
				}
			}
		}

		finish(SHAKE_TICKS, 34);
	}

	// ---------- apanhar e morrer

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean hurt = super.hurtServer(level, source, amount);

		if (!hurt || !isAlive()) {
			return hurt;
		}

		debris(level, position().add(0, 1.2, 0), Blocks.OAK_LOG.defaultBlockState(), 14, 0.35);

		if (isAsleep() || animId() == ROOT) {
			if (source.getEntity() instanceof LivingEntity attacker) {
				setTarget(attacker);
			}

			if (isAsleep()) {
				wake();
			} else {
				start(IDLE);
			}
		}

		return hurt;
	}

	/** Tudo cai junto com a maçã, e não na hora do golpe. */
	@Override
	protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
		killer = source;
	}

	@Override
	public ItemEntity spawnAtLocation(ServerLevel level, ItemStack stack, Vec3 offset) {
		return super.spawnAtLocation(level, stack, isDeadOrDying() ? ahead(APPLE.z, APPLE.x).subtract(position()).add(0, APPLE.y - 0.3, 0) : offset);
	}

	/** Fecha os olhos, finca as raízes, a maçã cai e sobra uma árvore de verdade. */
	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		settle(deathTime, DEATH_ALIGNS);

		if (deathTime == 1) {
			plants = level.getGameRules().get(GameRules.MOB_GRIEFING) && OakShape.fits(level, blockPosition(), quarter());
		}

		if (deathTime == 26) {
			sound(ModEntities.LAST_APPLE_ROOT, 1.3F, 0.9F);
		}

		if (deathTime > 26 && deathTime < 40) {
			debris(level, position(), level.getBlockState(blockPosition().below()), 6, 0.6);
		}

		if (deathTime == APPLE_FALLS) {
			if (killer != null) {
				super.dropAllDeathLoot(level, killer);
				killer = null;
			}

			sound(ModEntities.LAST_APPLE_FALLS, 1, 1);
			PeakSpawner.rest(level);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			remove(RemovalReason.KILLED);

			if (plants && OakShape.fits(level, blockPosition(), quarter())) {
				OakShape.plant(level, blockPosition(), quarter());
			} else {
				// sem lugar para uma árvore, ela se desmancha
				debris(level, position().add(0, 1, 0), Blocks.OAK_LOG.defaultBlockState(), 60, 0.5);
				leaves(level, 3.4, 160, 1.5);
				leaves(level, 4.6, 80, 1);
			}
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return animId() == IDLE || animId() == WALK ? ModEntities.LAST_APPLE_IDLE : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 140;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.LAST_APPLE_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.LAST_APPLE_DEATH;
	}
}
