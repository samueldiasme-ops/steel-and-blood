package com.steelandblood.entity;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Um raio que aparece por um instante entre dois pontos. Só desenho: o dano é de quem o soltou. */
public class SparkEntity extends Entity {
	public static final int LIFE = 7;

	private static final EntityDataAccessor<Vector3fc> END =
			SynchedEntityData.defineId(SparkEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Float> WIDTH =
			SynchedEntityData.defineId(SparkEntity.class, EntityDataSerializers.FLOAT);

	public SparkEntity(EntityType<? extends SparkEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public static void draw(ServerLevel level, Vec3 from, Vec3 to, float width) {
		SparkEntity spark = ModEntities.SPARK.create(level, EntitySpawnReason.TRIGGERED);
		spark.snapTo(from.x, from.y, from.z, 0, 0);
		Vec3 way = to.subtract(from);
		spark.entityData.set(END, new Vector3f((float) way.x, (float) way.y, (float) way.z));
		spark.entityData.set(WIDTH, width);
		level.addFreshEntity(spark);
	}

	/** Onde termina, contando de onde começa. */
	public Vec3 end() {
		Vector3fc end = entityData.get(END);
		return new Vec3(end.x(), end.y(), end.z());
	}

	public float width() {
		return entityData.get(WIDTH);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(END, new Vector3f());
		builder.define(WIDTH, 0.1F);
	}

	@Override
	public void tick() {
		super.tick();

		if (!level().isClientSide() && tickCount > LIFE) {
			discard();
		}
	}

	/** O raio nasce no alto: o tamanho da entidade não diz até onde ele se vê. */
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 96 * 96;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
