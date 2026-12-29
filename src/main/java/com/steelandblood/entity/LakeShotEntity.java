package com.steelandblood.entity;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Tiro em arco com lugar marcado: a tinta do Polvo, que vira poça, e a rolha do Marujo. */
public class LakeShotEntity extends Entity {
	public static final int INK = 0;
	public static final int CORK = 1;
	public static final float POOL = 1.35F;
	private static final int POOL_TICKS = 150;

	private static final EntityDataAccessor<Integer> KIND =
			SynchedEntityData.defineId(LakeShotEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FLIGHT =
			SynchedEntityData.defineId(LakeShotEntity.class, EntityDataSerializers.INT);
	/** De onde saiu, relativo ao lugar onde cai (a entidade já fica no lugar da queda). */
	private static final EntityDataAccessor<Vector3fc> FROM =
			SynchedEntityData.defineId(LakeShotEntity.class, EntityDataSerializers.VECTOR3);

	private LivingEntity owner;
	private float damage;

	public LakeShotEntity(EntityType<? extends LakeShotEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	static void shoot(ServerLevel level, LivingEntity owner, int kind, Vec3 from, Vec3 to, int flight, float damage) {
		LakeShotEntity shot = ModEntities.LAKE_SHOT.create(level, EntitySpawnReason.MOB_SUMMONED);
		shot.owner = owner;
		shot.damage = damage;
		shot.entityData.set(KIND, kind);
		shot.entityData.set(FLIGHT, flight);
		shot.entityData.set(FROM, from.subtract(to).toVector3f());
		shot.snapTo(to.x, to.y, to.z, 0, 0);
		level.addFreshEntity(shot);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(KIND, INK);
		builder.define(FLIGHT, 15);
		builder.define(FROM, new Vector3f());
	}

	public int kind() {
		return entityData.get(KIND);
	}

	/** 0 ao sair, 1 ao cair. */
	public float flight(float partial) {
		return (tickCount + partial) / entityData.get(FLIGHT);
	}

	/** Onde a bola está, relativo ao lugar da queda. */
	public Vec3 offset(float partial) {
		float r = Math.min(1, flight(partial));
		double arc = (kind() == INK ? 3.4 : 0.9) * 4 * r * (1 - r);
		return new Vec3(entityData.get(FROM)).scale(1 - r).add(0, arc, 0);
	}

	/** Tamanho da poça de tinta: cresce ao cair e seca no fim. */
	public float pool(float partial) {
		float age = tickCount + partial - entityData.get(FLIGHT);
		return POOL * Math.clamp(Math.min(age / 5, (POOL_TICKS - age) / 12), 0.0F, 1.0F);
	}

	@Override
	public void tick() {
		super.tick();
		int age = tickCount - entityData.get(FLIGHT);

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		if (age == 0) {
			land(level);
		}

		if (kind() == CORK ? age > 1 : age >= POOL_TICKS) {
			discard();
			return;
		}

		if (kind() == INK && age > 4 && age % 5 == 0) {
			for (ServerPlayer player : level.players()) {
				if (touches(player, POOL)) {
					player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1, false, true));
				}
			}

			level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.1, getZ(), 1, 0.7, 0.02, 0.7, 0);
		}
	}

	private boolean touches(ServerPlayer player, double radius) {
		Vec3 offset = player.position().subtract(position());
		return player.isAlive() && !player.isSpectator() && !player.isCreative()
				&& offset.horizontalDistance() <= radius + 0.3 && offset.y < 0.9 && offset.y > -1.9;
	}

	private void land(ServerLevel level) {
		if (kind() == INK) {
			level.playSound(null, getX(), getY(), getZ(), ModEntities.OCTO_SPLAT, SoundSource.HOSTILE, 1.2F,
					0.9F + random.nextFloat() * 0.2F);
			level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.3, getZ(), 18, 0.5, 0.2, 0.5, 0.08);
		} else {
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.8, getZ(), 6, 0.2, 0.2, 0.2, 0.1);
		}

		if (owner == null) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			if (touches(player, kind() == INK ? POOL : 0.7)) {
				DamageSource source = kind() == INK
						? new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
								.getOrThrow(OctopusEntity.ATTACK), owner)
						: damageSources().mobAttack(owner);
				player.hurtServer(level, source, damage);
			}
		}
	}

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
