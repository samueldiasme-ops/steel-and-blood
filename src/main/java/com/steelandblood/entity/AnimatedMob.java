package com.steelandblood.entity;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Base das criaturas do Lago Fundo: uma animação por vez, contada igual no servidor e no cliente. */
public abstract class AnimatedMob extends PathfinderMob {
	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(AnimatedMob.class, EntityDataSerializers.INT);

	protected int animTicks;
	/** Sobra de tempo, para as animações que andam mais rápido do que foram desenhadas. */
	protected float beats;
	private int clientAnimStart;
	private int current;
	private int previous;
	private float previousTime;

	protected AnimatedMob(EntityType<? extends AnimatedMob> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			previous = current;
			previousTime = (tickCount - clientAnimStart) * pace();
			current = animId();
			clientAnimStart = tickCount;
		}
	}

	public int animId() {
		return entityData.get(ANIM) & 0xFF;
	}

	/** Animação de antes, para o desenho emendar uma na outra. */
	public int previousAnim() {
		return previous;
	}

	public float previousTime() {
		return previousTime;
	}

	public float animTime(float partial) {
		return level().isClientSide() ? (tickCount - clientAnimStart + partial) * pace() : animTicks + partial;
	}

	/** Ticks de animação por tick do jogo, agora. */
	protected float pace() {
		return 1;
	}

	/** Tamanho em relação ao modelo desenhado. */
	protected float size() {
		return 1;
	}

	/** O contador faz o cliente perceber quando a mesma animação recomeça. */
	protected void start(int id) {
		entityData.set(ANIM, ((entityData.get(ANIM) >> 8) + 1 << 8) | id);
		animTicks = 0;
		beats = 0;
	}

	protected void turnTo(float yaw) {
		setYRot(yaw);
		yBodyRot = yaw;
		yHeadRot = yaw;
	}

	protected float yawTo(Vec3 target) {
		return (float) (Mth.atan2(target.z - getZ(), target.x - getX()) * Mth.RAD_TO_DEG) - 90;
	}

	protected void face(Vec3 target, float step) {
		turnTo(Mth.approachDegrees(getYRot(), yawTo(target), step));
	}

	/** Ponto na altura dos pés, à frente e ao lado, nas medidas do modelo. */
	public Vec3 ahead(double forward, double side) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		forward *= size();
		side *= size();
		return position().add(-Mth.sin(yaw) * forward + Mth.cos(yaw) * side, 0,
				Mth.cos(yaw) * forward + Mth.sin(yaw) * side);
	}

	protected void sound(SoundEvent event, float volume, float pitch) {
		soundAt(position(), event, volume, pitch);
	}

	protected void soundAt(Vec3 at, SoundEvent event, float volume, float pitch) {
		level().playSound(null, at.x, at.y, at.z, event, SoundSource.HOSTILE, volume, pitch);
	}

	protected static void debris(ServerLevel level, Vec3 at, BlockState state, int count, double spread) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y + 0.3, at.z, count, spread, 0.3,
				spread, 0.2);
	}

	protected static void splash(ServerLevel level, Vec3 at, int count, double spread) {
		level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.1, at.z, count, spread, 0.2, spread, 0.3);
		level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, count / 8, spread * 0.8, 0.1, spread * 0.8, 0.06);
	}

	protected boolean damage(ServerLevel level, ServerPlayer player, ResourceKey<DamageType> type, float amount) {
		return player.hurtServer(level, new DamageSource(level.registryAccess()
				.lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), this), amount);
	}

	protected void launch(ServerPlayer player, double speed, double up) {
		Vec3 away = player.position().subtract(position()).multiply(1, 0, 1);
		away = away.lengthSqr() < 0.01 ? ahead(1, 0).subtract(position()).normalize() : away.normalize();
		player.setDeltaMovement(away.x * speed, up, away.z * speed);
		player.syncVelocity = true;
	}

	protected void scatter(ServerLevel level, ItemStack stack, int pieces, double height) {
		scatter(level, stack, pieces, height, 0.12);
	}

	/** Quanto maior a força, mais longe os itens caem. */
	protected void scatter(ServerLevel level, ItemStack stack, int pieces, double height, double force) {
		for (int i = 0; i < pieces; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = force + random.nextDouble() * 0.14;
			ItemEntity item = new ItemEntity(level, getX(), getY() + height, getZ(), stack.copy(), Math.cos(angle) * speed, 0.38,
					Math.sin(angle) * speed);
			item.setDefaultPickUpDelay();
			item.setGlowingTag(true);
			level.addFreshEntity(item);
		}
	}
}
