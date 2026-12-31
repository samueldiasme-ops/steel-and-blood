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
	public static final int WARNING = 15;
	/** A poça que arrasta persegue até aqui; depois para, e dá tempo de sair correndo. */
	private static final int LOCK = 8;
	/** Quando ela começa e termina de puxar, depois de agarrar. */
	private static final int PULL_FROM = 4;
	private static final int PULL_TO = 22;
	private static final int HOLD = 27;
	private static final double REACH = 1.45;

	private static final EntityDataAccessor<Boolean> GRAB =
			SynchedEntityData.defineId(ShadowHandsEntity.class, EntityDataSerializers.BOOLEAN);

	private WalkingBedEntity boss;
	/** Quem ela persegue para arrastar; nulo na poça comum. */
	private ServerPlayer prey;
	private Vec3 caughtAt = Vec3.ZERO;
	/** Quem caiu da torre de brinquedos: as mãos só o levam de volta, sem o chefe. */
	private ServerPlayer captive;

	public ShadowHandsEntity(EntityType<? extends ShadowHandsEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	void setBoss(WalkingBedEntity boss) {
		this.boss = boss;
	}

	public void setCaptive(ServerPlayer player) {
		captive = player;
	}

	void chase(ServerPlayer player) {
		prey = player;
	}

	public boolean isDragging() {
		return prey != null;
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

		if (captive != null && tickCount < WARNING && captive.isAlive() && captive.level() == level) {
			setPos(captive.getX(), getY(), captive.getZ());
		}

		if (tickCount < WARNING) {
			level.sendParticles(ParticleTypes.WITCH, getX(), getY() + 0.1, getZ(), 2, 0.6, 0.02, 0.6, 0);
		} else if (tickCount == WARNING) {
			burst(level);
		}

		if (prey != null) {
			dragTick(level);
		}

		if (tickCount == WARNING + HOLD || captive == null && (boss == null || boss.isRemoved())) {
			ejectPassengers();
		}

		if (tickCount > WARNING + (isGrabbing() ? HOLD + 6 : 14)) {
			discard();
		}
	}

	private void dragTick(ServerLevel level) {
		if (boss == null || boss.isRemoved()) {
			return;
		}

		if (tickCount <= LOCK && prey.isAlive() && prey.level() == level) {
			setPos(prey.getX(), prey.getY(), prey.getZ());
		}

		// um rastro de sombra liga a cama à presa
		if (tickCount % 2 == 0 && tickCount < WARNING + PULL_TO) {
			Vec3 way = position().subtract(boss.position());

			for (double d = 2; d < way.length(); d += 1.2) {
				Vec3 at = boss.position().add(way.scale(d / way.length()));
				level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y + 0.12, at.z, 1, 0.12, 0.02, 0.12, 0);
			}
		}

		if (!isGrabbing()) {
			return;
		}

		float r = Math.clamp((tickCount - WARNING - PULL_FROM) / (float) (PULL_TO - PULL_FROM), 0.0F, 1.0F);

		if (r > 0) {
			Vec3 at = caughtAt.lerp(boss.doorstep(caughtAt), r * r * (3 - 2 * r));
			setPos(at.x, at.y, at.z);
		}

		if (tickCount == WARNING + PULL_TO) {
			ejectPassengers();
			boss.delivered();
		}
	}

	private void burst(ServerLevel level) {
		caughtAt = position();

		level.playSound(null, getX(), getY(), getZ(), ModEntities.BED_HAND, SoundSource.HOSTILE, 1.6F,
				0.9F + random.nextFloat() * 0.2F);
		level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.3, getZ(), 14, 0.5, 0.2, 0.5, 0.05);

		if (captive != null && captive.isAlive() && captive.level() == level) {
			entityData.set(GRAB, true);
			captive.startRiding(this, true, false);
		}

		if (boss == null) {
			return;
		}

		for (ServerPlayer player : boss.fighters(level)) {
			Vec3 offset = player.position().subtract(position());

			if (offset.horizontalDistance() > REACH || Math.abs(offset.y) > 1.4 || player.isPassenger()) {
				continue;
			}

			// quem estiver junto na mesma poça é agarrado também
			if (boss.damage(level, player, WalkingBedEntity.HAND_DAMAGE) && player.isAlive()) {
				entityData.set(GRAB, true);
				player.startRiding(this, true, false);
			}
		}
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().size() < 4;
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		float time = tickCount - WARNING;
		float up = Math.clamp(time / 4, 0.0F, 1.0F) * Math.clamp((HOLD + 4 - time) / 4, 0.0F, 1.0F);
		double side = getPassengers().size() < 2 ? 0 : (getPassengers().indexOf(passenger) - (getPassengers().size() - 1) / 2.0) * 0.7;
		move.accept(passenger, getX() + side, getY() + 1.9 * up, getZ());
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
