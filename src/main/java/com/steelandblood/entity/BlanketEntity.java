package com.steelandblood.entity;

import java.util.HashMap;
import java.util.Map;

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

/** O Cobertor de Retalhos em uso: cai em cima do jogador, anda com ele e sai voando no fim. */
public class BlanketEntity extends Entity {
	/** O cobertor leva estes ticks para cair e para sair. */
	public static final int FALL = 7;
	public static final int LIFT = 8;

	private static final EntityDataAccessor<Integer> OWNER =
			SynchedEntityData.defineId(BlanketEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> LIFTING =
			SynchedEntityData.defineId(BlanketEntity.class, EntityDataSerializers.BOOLEAN);

	/** No cliente: quem está debaixo de um cobertor e quando ele foi visto pela última vez. */
	private static final Map<Integer, BlanketEntity> SEEN = new HashMap<>();

	private ServerPlayer owner;
	/** Tick em que o cobertor começou a sair, ou -1. */
	private int liftStart = -1;

	public BlanketEntity(EntityType<? extends BlanketEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public void cover(ServerPlayer player) {
		owner = player;
		entityData.set(OWNER, player.getId());
		snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
	}

	/** Acabou o esconderijo: o cobertor sai voando. */
	public void lift() {
		if (!entityData.get(LIFTING)) {
			entityData.set(LIFTING, true);
			level().playSound(null, getX(), getY(), getZ(), ModEntities.BED_BLANKET, SoundSource.PLAYERS, 1.0F, 1.3F);
		}
	}

	public int ownerId() {
		return entityData.get(OWNER);
	}

	/** 0 enquanto cobre; de 0 a 1 quando está saindo. */
	public float liftProgress(float partial) {
		return liftStart < 0 ? 0 : Math.min(1, (tickCount - liftStart + partial) / LIFT);
	}

	/** O cobertor que cobre esta entidade, para o cliente; nulo se não houver. */
	public static BlanketEntity over(Entity entity) {
		BlanketEntity blanket = SEEN.get(entity.getId());

		if (blanket == null) {
			return null;
		}

		if (blanket.isRemoved() || blanket.level() != entity.level()) {
			SEEN.remove(entity.getId());
			return null;
		}

		return blanket;
	}

	/** Já caiu por cima e ainda não saiu? */
	public boolean isCovering() {
		return tickCount >= FALL - 1 && liftStart < 0;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(OWNER, 0);
		builder.define(LIFTING, false);
	}

	@Override
	public void tick() {
		super.tick();

		if (entityData.get(LIFTING) && liftStart < 0) {
			liftStart = tickCount;
		}

		if (level().isClientSide()) {
			SEEN.put(ownerId(), this);
			return;
		}

		if (owner == null || owner.isRemoved() || !owner.isAlive() || owner.level() != level()) {
			discard();
			return;
		}

		setPos(owner.getX(), owner.getY(), owner.getZ());

		if (liftStart >= 0 && tickCount - liftStart >= LIFT) {
			((ServerLevel) level()).sendParticles(ParticleTypes.POOF, getX(), getY() + 2.6, getZ(), 10, 0.4, 0.2, 0.4, 0.02);
			discard();
		}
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
