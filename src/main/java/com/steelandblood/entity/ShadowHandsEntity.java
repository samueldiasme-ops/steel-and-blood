package com.steelandblood.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Mãos da Cama Andante: a poça avisa, as mãos saem e seguram quem ficou em cima. */
public class ShadowHandsEntity extends Entity {
	/** A poça avisa por quase 1 segundo antes de as mãos saírem. */
	public static final int WARNING = 19;
	private static final int HOLD = 27;
	private static final double REACH = 1.45;

	private static final EntityDataAccessor<Boolean> GRAB =
			SynchedEntityData.defineId(ShadowHandsEntity.class, EntityDataSerializers.BOOLEAN);

	private WalkingBedEntity boss;

	public ShadowHandsEntity(EntityType<? extends ShadowHandsEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	void setBoss(WalkingBedEntity boss) {
		this.boss = boss;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(GRAB, false);
	}

	public boolean isGrabbing() {
		return entityData.get(GRAB);
	}

	@Override
	public void tick() {
		super.tick();

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		if (tickCount < WARNING) {
			level.sendParticles(ParticleTypes.WITCH, getX(), getY() + 0.1, getZ(), 2, 0.6, 0.02, 0.6, 0);
		} else if (tickCount == WARNING) {
			burst(level);
		}

		if (tickCount == WARNING + HOLD || boss == null || boss.isRemoved()) {
			ejectPassengers();
		}

		if (tickCount > WARNING + (isGrabbing() ? HOLD + 6 : 14)) {
			discard();
		}
	}

	private void burst(ServerLevel level) {
		level.playSound(null, getX(), getY(), getZ(), ModEntities.BED_HAND, SoundSource.HOSTILE, 1.6F,
				0.9F + random.nextFloat() * 0.2F);
		level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.3, getZ(), 14, 0.5, 0.2, 0.5, 0.05);

		if (boss == null) {
			return;
		}

		for (ServerPlayer player : boss.fighters(level)) {
			Vec3 offset = player.position().subtract(position());

			if (offset.horizontalDistance() > REACH || Math.abs(offset.y) > 1.4 || player.isPassenger()) {
				continue;
			}

			if (boss.damage(level, player, WalkingBedEntity.HAND_DAMAGE) && !isGrabbing() && player.isAlive()) {
				entityData.set(GRAB, true);
				player.startRiding(this, true, false);
			}
		}
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		float time = tickCount - WARNING;
		float up = Math.clamp(time / 4, 0.0F, 1.0F) * Math.clamp((HOLD + 4 - time) / 4, 0.0F, 1.0F);
		move.accept(passenger, getX(), getY() + 1.9 * up, getZ());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(net.minecraft.world.entity.LivingEntity passenger) {
		return position().add(0, 0.1, 0);
	}

	/** Não fica no mundo salvo (com noSave no tipo, o jogo não deixa o jogador ficar preso nela). */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
