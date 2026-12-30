package com.steelandblood.entity;

import java.util.EnumSet;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Esqueleto Guarda: 5 blocos, anda devagar, ergue o escudo (defende pela frente; machado abre a guarda)
 * e golpeia com a espada de osso tirando 5 corações.
 */
public class SkeletonGuardEntity extends Monster {
	public static final float DAMAGE = 10;
	public static final int ATTACK_TICKS = 30;
	public static final int HIT_TICK = 18;
	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int GUARD = 2;
	public static final int ATTACK = 3;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(SkeletonGuardEntity.class, EntityDataSerializers.INT);

	private BlockPos home = BlockPos.ZERO;
	private int attackTicks = -1;
	private int cooldown;
	private int shieldDown;
	// cliente
	private int clientAnimStart;

	public SkeletonGuardEntity(EntityType<? extends SkeletonGuardEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	@Override
	protected void tickDeath() {
		Tumble.tick(this, Blocks.BONE_BLOCK.defaultBlockState(), SoundEvents.SKELETON_HURT, 0.6F);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 80)
				.add(Attributes.MOVEMENT_SPEED, 0.17)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 20);
	}

	public void setHome(BlockPos pos) {
		home = pos;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new SwordGoal());
		goalSelector.addGoal(5, new GuardPostGoal());
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, IDLE);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			clientAnimStart = tickCount;
		}
	}

	public int anim() {
		return entityData.get(ANIM);
	}

	public float animTime(float partial) {
		return tickCount - clientAnimStart + partial;
	}

	public boolean isGuarding() {
		return anim() == GUARD && shieldDown <= 0;
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (level().isClientSide() || !isAlive()) {
			return;
		}

		if (cooldown > 0) {
			cooldown--;
		}

		if (shieldDown > 0) {
			shieldDown--;
		}

		int next;
		boolean moving = !getNavigation().isDone();

		if (attackTicks >= 0) {
			attack();
			next = attackTicks >= 0 ? ATTACK : GUARD;
		} else if (getTarget() != null && shieldDown <= 0) {
			next = GUARD;
		} else {
			next = moving ? WALK : IDLE;
		}

		if (next != anim()) {
			entityData.set(ANIM, next);
		}

		if (moving && tickCount % 22 == 0) {
			play(ModEntities.STEP, 0.5F, 1.4F);
		}
	}

	private void attack() {
		LivingEntity target = getTarget();
		attackTicks++;
		getNavigation().stop();

		if (attackTicks < HIT_TICK - 5 && target != null) {
			face(target);
		}

		if (attackTicks == HIT_TICK - 3) {
			play(ModEntities.HAMMER_SWING, 0.8F, 1.5F);
		}

		if (attackTicks == HIT_TICK && target != null && distanceTo(target) <= 4.4 && inFront(target.position(), 75)) {
			target.hurtServer((ServerLevel) level(), damageSources().mobAttack(this), DAMAGE);
		}

		if (attackTicks >= ATTACK_TICKS) {
			attackTicks = -1;
			cooldown = 24;
		}
	}

	private void face(LivingEntity target) {
		float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - getZ(), target.getX() - getX())) - 90;
		setYRot(yaw);
		setYBodyRot(yaw);
		setYHeadRot(yaw);
	}

	private boolean inFront(Vec3 point, double degrees) {
		Vec3 to = point.subtract(position()).multiply(1, 0, 1);

		if (to.lengthSqr() < 1.0E-4) {
			return true;
		}

		Vec3 look = Vec3.directionFromRotation(0, yBodyRot);
		return look.dot(to.normalize()) > Math.cos(Math.toRadians(degrees));
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Vec3 from = source.getSourcePosition();

		if (isGuarding() && from != null && !source.is(DamageTypeTags.BYPASSES_SHIELD) && inFront(from, 60)) {
			if (source.getWeaponItem() != null && source.getWeaponItem().is(ItemTags.AXES)) {
				shieldDown = 100;
				level.playSound(null, getX(), getY(), getZ(), SoundEvents.SHIELD_BREAK, SoundSource.HOSTILE, 1.0F, 0.8F);
			} else {
				level.playSound(null, getX(), getY(), getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0F, 0.8F);
				return false;
			}
		}

		return super.hurtServer(level, source, amount);
	}

	private void play(SoundEvent sound, float volume, float pitch) {
		level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.SKELETON_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.SKELETON_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SKELETON_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 0.6F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("home", BlockPos.CODEC, home);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		home = input.read("home", BlockPos.CODEC).orElse(BlockPos.ZERO);
	}

	/** Persegue devagar e golpeia quando chega perto. */
	private class SwordGoal extends Goal {
		SwordGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return getTarget() != null && getTarget().isAlive();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = getTarget();

			if (target == null || attackTicks >= 0) {
				return;
			}

			getLookControl().setLookAt(target, 30, 30);

			if (distanceTo(target) <= 3.6 && hasLineOfSight(target)) {
				getNavigation().stop();
				face(target);

				if (cooldown <= 0) {
					attackTicks = 0;
				}
			} else if (tickCount % 10 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}
		}
	}

	/** Sem alvo, anda perto do seu posto. */
	private class GuardPostGoal extends Goal {
		GuardPostGoal() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return !home.equals(BlockPos.ZERO) && getTarget() == null && random.nextInt(100) == 0;
		}

		@Override
		public void start() {
			getNavigation().moveTo(home.getX() + random.nextInt(9) - 4 + 0.5, home.getY(),
					home.getZ() + random.nextInt(9) - 4 + 0.5, 0.8);
		}

		@Override
		public boolean canContinueToUse() {
			return !getNavigation().isDone() && getTarget() == null;
		}
	}
}
