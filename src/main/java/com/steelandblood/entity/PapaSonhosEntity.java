package com.steelandblood.entity;

import java.util.List;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.BossAreas;
import com.steelandblood.world.Morning;

/**
 * Papa-Sonhos, o mob da Noite sem Fim: atrai com a lua acesa, apaga a lua, aparece atrás do jogador
 * e arranha duas vezes. Tem medo de tocha. Um em cada 50 nasce dourado. Depois que amanhece, fica amigo.
 */
public class PapaSonhosEntity extends Monster {
	public static final float SCRATCH_DAMAGE = 2;
	/** Chance de nascer dourado: 2%. */
	public static final int GOLDEN_ONE_IN = 50;

	public static final float GOLDEN_APPLE_CHANCE = 0.2F;

	public static final int FLOAT = 0;
	public static final int GLIDE = 1;
	public static final int DARK = 2;
	public static final int SLASH = 3;
	public static final int COVER = 4;
	public static final List<String> FILES = List.of("float", "glide", "dark", "slash", "cover");

	/** Depois de apagar a lua, o corpo some e só os olhos aparecem. */
	public static final int VANISH = 9;
	private static final int DARK_TICKS = 34;
	private static final int SLASH_TICKS = 44;
	private static final int FLEE_TICKS = 100;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(PapaSonhosEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> GOLDEN =
			SynchedEntityData.defineId(PapaSonhosEntity.class, EntityDataSerializers.BOOLEAN);

	private int ticks;
	private int cooldown = 40;
	private int flee;
	// cliente
	private int clientAnimStart;

	public PapaSonhosEntity(EntityType<? extends PapaSonhosEntity> type, Level level) {
		super(type, level);
		xpReward = 12;
	}

	@Override
	protected void tickDeath() {
		Tumble.tick(this, Blocks.PURPLE_WOOL.defaultBlockState(), SoundEvents.WOOL_FALL, 0.6F);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 40)
				.add(Attributes.MOVEMENT_SPEED, 0.24)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.4)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 24);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, FLOAT);
		builder.define(GOLDEN, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			clientAnimStart = tickCount;
		}
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
			SpawnGroupData group) {
		setGolden(random.nextInt(GOLDEN_ONE_IN) == 0);
		return super.finalizeSpawn(level, difficulty, reason, group);
	}

	public int anim() {
		return entityData.get(ANIM);
	}

	public float animTime(float partial) {
		return (level().isClientSide() ? tickCount - clientAnimStart : ticks) + partial;
	}

	public boolean isGolden() {
		return entityData.get(GOLDEN);
	}

	public void setGolden(boolean value) {
		entityData.set(GOLDEN, value);
	}

	/** Sumiu no escuro: só os olhos aparecem. */
	public boolean isVanished(float partial) {
		return anim() == DARK && animTime(partial) >= VANISH;
	}

	private void play(int anim) {
		if (anim() != anim) {
			entityData.set(ANIM, anim);
			ticks = 0;
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (level().isClientSide()) {
			if (isGolden() && random.nextInt(3) == 0 && !isVanished(0)) {
				level().addParticle(ParticleTypes.WAX_ON, getRandomX(0.8), getRandomY(), getRandomZ(0.8), 0, 0.3, 0);
			}

			return;
		}

		if (!isAlive() || !(level() instanceof ServerLevel level)) {
			return;
		}

		ticks++;
		cooldown = Math.max(0, cooldown - 1);

		// a área do chefe é só do chefe: ele não persegue ninguém lá dentro
		if (getTarget() != null && BossAreas.contains(level, getTarget().blockPosition())) {
			setTarget(null);
		}

		if (tickCount % 20 == 0 && !hasCustomName() && BossAreas.contains(level, blockPosition())) {
			discard();
			return;
		}

		if (Morning.isPeaceful(level)) {
			friendlyTick(level);
			return;
		}

		LivingEntity target = getTarget();

		switch (anim()) {
			case DARK -> darkTick(level, target);
			case SLASH -> slashTick(level, target);
			case COVER -> {
				getNavigation().stop();

				if (ticks >= 16) {
					flee = FLEE_TICKS;
					play(GLIDE);
				}
			}
			default -> roam(level, target);
		}
	}

	/** De manhã ele não ataca ninguém: chega perto, cantarola e solta corações. Se apanhar, só foge. */
	private void friendlyTick(ServerLevel level) {
		setTarget(null);

		if (flee > 0) {
			flee--;
			play(GLIDE);
			return;
		}

		Player friend = level.getNearestPlayer(this, 10);

		if (friend == null || friend.isSpectator()) {
			play(getNavigation().isDone() ? FLOAT : GLIDE);
			return;
		}

		double distance = distanceTo(friend);
		getLookControl().setLookAt(friend, 30, 30);

		if (distance > 4) {
			if (tickCount % 20 == 0) {
				getNavigation().moveTo(friend, 0.8);
			}
		} else {
			getNavigation().stop();

			if (random.nextInt(70) == 0) {
				level.sendParticles(ParticleTypes.HEART, getX(), getY() + 2.6, getZ(), 1, 0.3, 0.2, 0.3, 0);
			}
		}

		play(getNavigation().isDone() ? FLOAT : GLIDE);
	}

	@Override
	public void setTarget(LivingEntity target) {
		super.setTarget(level() instanceof ServerLevel level && Morning.isPeaceful(level) ? null : target);
	}

	private void roam(ServerLevel level, LivingEntity target) {
		Vec3 light = tickCount % 5 == 0 || flee > 0 ? lightNear(level) : null;

		if (flee > 0) {
			flee--;

			if (getNavigation().isDone() || flee % 20 == 0) {
				Vec3 from = light != null ? light : target != null ? target.position() : position().add(getLookAngle());
				Vec3 away = position().subtract(from).multiply(1, 0, 1);
				away = away.lengthSqr() < 0.01 ? getLookAngle() : away.normalize();
				Vec3 goal = position().add(away.scale(12));
				getNavigation().moveTo(goal.x, goal.y, goal.z, 1.5);
			}

			play(GLIDE);
			return;
		}

		if (light != null) {
			scare(light);
			return;
		}

		if (target == null) {
			play(getNavigation().isDone() ? FLOAT : GLIDE);
			return;
		}

		double distance = distanceTo(target);
		getLookControl().setLookAt(target, 30, 30);

		// a lua acesa atrai; quando o jogador chega perto, ela apaga
		if (cooldown == 0 && distance < 9 && hasLineOfSight(target)) {
			getNavigation().stop();
			play(DARK);
			sound(ModEntities.PAPA_DARK, 1.2F, 1.0F);
			return;
		}

		if (distance > 7) {
			if (tickCount % 10 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}

			play(GLIDE);
		} else {
			getNavigation().stop();
			play(FLOAT);
		}
	}

	private void scare(Vec3 light) {
		getNavigation().stop();
		face(light);
		play(COVER);
		sound(ModEntities.PAPA_SCARED, 1.2F, 1.0F);
	}

	private void darkTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null) {
			face(target.position());
		}

		if (ticks < DARK_TICKS) {
			return;
		}

		if (target == null || !target.isAlive() || distanceTo(target) > 22) {
			cooldown = 60;
			play(FLOAT);
			return;
		}

		behind(level, target);
		face(target.position());
		play(SLASH);
		sound(ModEntities.PAPA_APPEAR, 1.2F, 1.0F);
		level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.6, getZ(), 14, 0.4, 0.9, 0.4, 0.02);
	}

	/** Reaparece atrás do jogador; se não couber ali, tenta dos lados. */
	private void behind(ServerLevel level, LivingEntity target) {
		for (int turn : new int[] { 0, 35, -35, 70, -70, 110, -110 }) {
			Vec3 back = Vec3.directionFromRotation(0, target.getYRot() + 180 + turn).scale(2.5);

			for (int dy : new int[] { 0, 1, -1, 2, -2 }) {
				Vec3 at = target.position().add(back.x, dy, back.z);
				BlockPos ground = BlockPos.containing(at.x, at.y - 0.1, at.z);

				if (level.getBlockState(ground).isSolid()
						&& level.noCollision(this, getDimensions(getPose()).makeBoundingBox(at))) {
					teleportTo(at.x, at.y, at.z);
					return;
				}
			}
		}
	}

	private void slashTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null && ticks < 28) {
			face(target.position());
		}

		// o primeiro arranhão empurra: ele avança para o segundo alcançar
		if (target != null && ticks > 22 && ticks < 33 && distanceTo(target) > 2.3) {
			Vec3 step = target.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.26);
			setDeltaMovement(step.x, getDeltaMovement().y, step.z);
		}

		if (ticks == 18 || ticks == 30) {
			sound(ModEntities.PAPA_SCRATCH, 1.0F, ticks == 18 ? 1.0F : 1.15F);
		}

		if ((ticks == 21 || ticks == 33) && target != null && distanceTo(target) <= 3.7) {
			target.hurtServer(level, damageSources().mobAttack(this), SCRATCH_DAMAGE);
		}

		if (ticks >= SLASH_TICKS) {
			cooldown = 70;
			play(FLOAT);
		}
	}

	private static boolean isLight(ItemStack stack) {
		return stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH) || stack.is(Items.COPPER_TORCH)
				|| stack.is(Items.LANTERN) || stack.is(Items.SOUL_LANTERN);
	}

	private static boolean isLight(BlockState state) {
		return state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH) || state.is(Blocks.SOUL_TORCH)
				|| state.is(Blocks.SOUL_WALL_TORCH) || state.is(Blocks.COPPER_TORCH) || state.is(Blocks.COPPER_WALL_TORCH)
				|| state.is(Blocks.LANTERN) || state.is(Blocks.SOUL_LANTERN) || state.is(Blocks.CAMPFIRE);
	}

	/** Tocha acesa por perto, no chão ou na mão de alguém. */
	private Vec3 lightNear(ServerLevel level) {
		for (Player player : level.players()) {
			if (!player.isSpectator() && distanceTo(player) < 6
					&& (isLight(player.getMainHandItem()) || isLight(player.getOffhandItem()))) {
				return player.position();
			}
		}

		for (BlockPos pos : BlockPos.betweenClosed(blockPosition().offset(-5, -2, -5), blockPosition().offset(5, 4, 5))) {
			if (isLight(level.getBlockState(pos))) {
				return Vec3.atCenterOf(pos);
			}
		}

		return null;
	}

	private void face(Vec3 point) {
		float yaw = (float) (Mth.atan2(point.z - getZ(), point.x - getX()) * Mth.RAD_TO_DEG) - 90;
		setYRot(yaw);
		setYBodyRot(yaw);
		setYHeadRot(yaw);
	}

	private void sound(SoundEvent event, float volume, float pitch) {
		level().playSound(null, getX(), getY() + 1.6, getZ(), event, SoundSource.HOSTILE, volume, isGolden() ? pitch * 1.25F : pitch);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isVanished(0) && source.getEntity() != null) {
			return false; // no escuro não há o que acertar
		}

		boolean hurt = super.hurtServer(level, source, amount);

		if (hurt && isAlive() && Morning.isPeaceful(level) && source.getEntity() != null) {
			flee = FLEE_TICKS;
			Vec3 away = position().subtract(source.getEntity().position()).multiply(1, 0, 1).normalize().scale(12);
			getNavigation().moveTo(getX() + away.x, getY(), getZ() + away.z, 1.5);
			sound(ModEntities.PAPA_SCARED, 1.2F, 1.0F);
		}

		return hurt;
	}

	/** O dourado, além das lágrimas, tem 20% de chance de soltar uma maçã dourada. */
	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
		super.dropCustomDeathLoot(level, source, byPlayer);

		if (isGolden() && random.nextFloat() < GOLDEN_APPLE_CHANCE) {
			spawnAtLocation(level, new ItemStack(Items.GOLDEN_APPLE));
		}
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false; // ele flutua
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == FLOAT || anim() == GLIDE ? ModEntities.PAPA_LULLABY : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 180;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.PAPA_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.PAPA_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return isGolden() ? 1.25F : 0.95F + random.nextFloat() * 0.1F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Golden", isGolden());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setGolden(input.getBooleanOr("Golden", false));
	}
}
