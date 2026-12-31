package com.steelandblood.entity;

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

import com.steelandblood.world.Cogs;

/** A máquina do portão do Ferreiro: painel, pinos, corrente e grade. Fica no meio do vão, na face da parede. */
public class CogMachineEntity extends Entity {
	private static final EntityDataAccessor<Integer> BITS = SynchedEntityData.defineId(CogMachineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(CogMachineEntity.class, EntityDataSerializers.BOOLEAN);
	/** Peça errada no pino: conta * 64 + pino * 8 + tipo. */
	private static final EntityDataAccessor<Integer> JAM = SynchedEntityData.defineId(CogMachineEntity.class, EntityDataSerializers.INT);
	private static final int LONG_AGO = -10000;

	private int shown;
	private final int[] fittedAt = { LONG_AGO, LONG_AGO, LONG_AGO, LONG_AGO };
	private int openedAt = LONG_AGO;
	private int jammedAt = LONG_AGO;

	public CogMachineEntity(EntityType<? extends CogMachineEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(BITS, 0);
		builder.define(OPEN, false);
		builder.define(JAM, 0);
	}

	/** Quem acabou de chegar vê tudo no lugar, sem repetir a animação. */
	private int moment() {
		return tickCount < 3 ? LONG_AGO : tickCount;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (BITS.equals(key)) {
			for (int kind = 0; kind < Cogs.COUNT; kind++) {
				if (((shown ^ bits()) >> kind & 1) != 0) {
					fittedAt[kind] = moment();
				}
			}

			shown = bits();
		} else if (OPEN.equals(key)) {
			openedAt = moment();
		} else if (JAM.equals(key)) {
			jammedAt = moment();
		}
	}

	public void show(int bits, boolean open) {
		entityData.set(BITS, bits);
		entityData.set(OPEN, open);
	}

	public void jam(int pin, int kind) {
		entityData.set(JAM, (entityData.get(JAM) / 64 + 1) * 64 + pin * 8 + kind);
	}

	public int bits() {
		return entityData.get(BITS);
	}

	public boolean isOpen() {
		return entityData.get(OPEN);
	}

	public int jamPin() {
		return entityData.get(JAM) / 8 % 8;
	}

	public int jamCog() {
		return entityData.get(JAM) % 8;
	}

	public float sinceFit(int kind, float partial) {
		return tickCount - fittedAt[kind] + partial;
	}

	public float sinceOpen(float partial) {
		return tickCount - openedAt + partial;
	}

	public float sinceJam(float partial) {
		return tickCount - jammedAt + partial;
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
