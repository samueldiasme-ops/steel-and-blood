package com.steelandblood.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Tábua boiando em volta do ralo. O lugar dela sai da hora do mundo, igual no servidor e no cliente. */
public class PlankEntity extends Entity {
	public static final int COUNT = 5;
	public static final double RADIUS = 15.6;
	/** Uma volta em pouco mais de um minuto. */
	private static final double SPEED = 0.0045;
	private static final double HEIGHT = 0.1;

	private static final EntityDataAccessor<BlockPos> ANCHOR =
			SynchedEntityData.defineId(PlankEntity.class, EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<Integer> INDEX =
			SynchedEntityData.defineId(PlankEntity.class, EntityDataSerializers.INT);

	public PlankEntity(EntityType<? extends PlankEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public void moor(BlockPos anchor, int index) {
		entityData.set(ANCHOR, anchor);
		entityData.set(INDEX, index);
		Vec3 at = spot(level().getGameTime());
		snapTo(at.x, at.y, at.z, 0, 0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ANCHOR, BlockPos.ZERO);
		builder.define(INDEX, 0);
	}

	private double angle(double time) {
		return entityData.get(INDEX) * Math.PI * 2 / COUNT + time * SPEED;
	}

	private Vec3 spot(double time) {
		double angle = angle(time);
		return Vec3.atBottomCenterOf(entityData.get(ANCHOR)).add(Math.cos(angle) * RADIUS, -HEIGHT, Math.sin(angle) * RADIUS);
	}

	/** Quanto a tábua anda em um tick. */
	public Vec3 drift() {
		long time = level().getGameTime();
		return spot(time).subtract(spot(time - 1));
	}

	public float turn(float partial) {
		return (float) -Math.toDegrees(angle(level().getGameTime() + (double) partial));
	}

	@Override
	public void tick() {
		if (entityData.get(ANCHOR).equals(BlockPos.ZERO)) {
			return;
		}

		setOldPosAndRot();
		Vec3 at = spot(level().getGameTime());
		setPos(at.x, at.y, at.z);
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return true;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(ANCHOR, input.read("Anchor", BlockPos.CODEC).orElse(BlockPos.ZERO));
		entityData.set(INDEX, input.getIntOr("Index", 0));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.store("Anchor", BlockPos.CODEC, entityData.get(ANCHOR));
		output.putInt("Index", entityData.get(INDEX));
	}
}
