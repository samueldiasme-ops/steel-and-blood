package com.steelandblood.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.DuckBath;

/** O patinho gigante. Quem decide para onde ele vai é {@link DuckBath}; quem o pilota senta no chapéu dele. */
public class DuckEntity extends Entity {
	/** O modelo tem 15 blocos; no jogo, 12. */
	public static final float SCALE = 0.8F;
	/** Quanto dele fica debaixo da água. */
	public static final double DRAFT = 0.5;
	private static final int SEATS = 3;

	private static final EntityDataAccessor<Integer> QUACK = SynchedEntityData.defineId(DuckEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> PECK = SynchedEntityData.defineId(DuckEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> FLAPS = SynchedEntityData.defineId(DuckEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HIDDEN = SynchedEntityData.defineId(DuckEntity.class, EntityDataSerializers.BOOLEAN);

	public DuckEntity(EntityType<? extends DuckEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(QUACK, -1000);
		builder.define(PECK, -1000);
		builder.define(FLAPS, false);
		builder.define(HIDDEN, false);
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	@Override
	public void tick() {
		setOldPosAndRot();

		if (level().isClientSide()) {
			getInterpolation().interpolate();
		}
	}

	public void place(Vec3 at, float yaw, float pitch) {
		setPos(at.x, at.y, at.z);
		setYRot(yaw);
		setXRot(pitch);
	}

	public void quack(ServerLevel level, float pitch) {
		entityData.set(QUACK, (int) level.getGameTime());
		level.playSound(null, getX(), getY() + 5, getZ(), ModEntities.BATH_QUACK, net.minecraft.sounds.SoundSource.NEUTRAL, 2.2F, pitch);
	}

	public void peck() {
		entityData.set(PECK, (int) level().getGameTime());
	}

	public void flap(boolean flaps) {
		entityData.set(FLAPS, flaps);
	}

	public void hide(boolean hidden) {
		entityData.set(HIDDEN, hidden);
	}

	public boolean isHidden() {
		return entityData.get(HIDDEN);
	}

	public boolean flaps() {
		return entityData.get(FLAPS);
	}

	public float sinceQuack(float partial) {
		return level().getGameTime() - entityData.get(QUACK) + partial;
	}

	public float sincePeck(float partial) {
		return level().getGameTime() - entityData.get(PECK) + partial;
	}

	/** Um ponto do pato, contado do meio dele: direita, altura e frente. */
	private Vec3 spot(double right, double up, double ahead) {
		double yaw = Math.toRadians(getYRot());
		double pitch = Math.toRadians(getXRot());
		double front = ahead * Math.cos(pitch) + up * Math.sin(pitch);
		double high = up * Math.cos(pitch) - ahead * Math.sin(pitch);
		return position().add(-Mth.sin((float) yaw) * front - Mth.cos((float) yaw) * right, high, Mth.cos((float) yaw) * front - Mth.sin((float) yaw) * right);
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().size() < SEATS && !isHidden();
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		int seat = getPassengers().indexOf(passenger);
		// o piloto senta no chapéu; os outros, nas costas
		Vec3 at = seat <= 0 ? spot(0, 7.5, 2.3) : spot(0, 4.35, -0.6 - seat * 1.1);
		move.accept(passenger, at.x, at.y - 0.55, at.z);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return DuckBath.ashore(this, passenger);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
		if (player.isSecondaryUseActive() || player.isPassenger() || isHidden()) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer rider && hand == InteractionHand.MAIN_HAND) {
			DuckBath.board(rider, this);
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved() && !isHidden();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// apertar o patinho faz quá
		if (source.getEntity() instanceof ServerPlayer && sinceQuack(0) > 12) {
			quack(level, 1.1F + random.nextFloat() * 0.2F);
		}

		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
