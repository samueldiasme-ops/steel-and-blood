package com.steelandblood.entity;

import java.util.List;

import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** A bola de praia da fortaleza, que o jogador devolve com um golpe, e o ouriço, que não dá para rebater. */
public class BeachBallEntity extends Entity {
	/** Metade do tamanho: a posição da entidade é a parte de baixo da bola. */
	public static final double RADIUS = 1.1;
	static final int TO_PLAYER = 0;
	static final int TO_PADDLE = 1;
	static final int TO_TOWER = 2;
	public static final double BLAST = 2.6;
	public static final double SPIKES = 3.2;
	/** Tempo a mais que a bola espera no chão antes de estourar. */
	private static final int LINGER = 4;

	private static final EntityDataAccessor<Boolean> SPIKY =
			SynchedEntityData.defineId(BeachBallEntity.class, EntityDataSerializers.BOOLEAN);

	private CastleEntity castle;
	private Vec3 from = Vec3.ZERO;
	private Vec3 to = Vec3.ZERO;
	private int flight = 1;
	private int age;
	private double arc;
	private int state;
	private int tower;

	public BeachBallEntity(EntityType<? extends BeachBallEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
	}

	void setup(CastleEntity castle, boolean spiky) {
		this.castle = castle;
		entityData.set(SPIKY, spiky);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SPIKY, false);
	}

	public boolean isSpiky() {
		return entityData.get(SPIKY);
	}

	/** Vindo na direção do jogador: é a hora de bater. */
	public boolean isComing() {
		return state == TO_PLAYER;
	}

	public int ticksLeft() {
		return flight - age;
	}

	Vec3 center() {
		return position().add(0, RADIUS, 0);
	}

	void fly(Vec3 target, int ticks, double arc, int state) {
		from = center();
		to = target;
		flight = ticks;
		age = 0;
		this.arc = arc;
		this.state = state;
	}

	/** Contra um jogador: mira onde ele está agora. */
	void serve(ServerLevel level, ServerPlayer target, int ticks) {
		Vec3 feet = target.position();
		Vec3 ground = new Vec3(feet.x, Math.min(feet.y, castle.home().y + 1.2), feet.z);
		Vec3 back = position().subtract(ground).multiply(1, 0, 1).normalize();
		fly(isSpiky() ? ground.add(0, 0.6, 0) : ground.add(back.scale(0.6)).add(0, 1.15, 0), ticks, isSpiky() ? 5 : 2.2, TO_PLAYER);
		level.playSound(null, getX(), getY(), getZ(), ModEntities.CASTLE_BALL_FLY, SoundSource.HOSTILE, 1.6F, Math.min(1.8F, 26F / ticks));
	}

	void strikeCastle(Vec3 target, int ticks, int tower) {
		this.tower = tower;
		fly(target, ticks, 1.6, TO_TOWER);
	}

	@Override
	public void tick() {
		super.tick();

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		if (castle == null || castle.isRemoved()) {
			discard();
			return;
		}

		age++;
		double r = Math.min(1, age / (double) flight);
		Vec3 at = from.lerp(to, r).add(0, 4 * arc * r * (1 - r), 0);
		setPos(at.x, at.y - RADIUS, at.z);
		level.sendParticles(isSpiky() ? ParticleTypes.WITCH : ParticleTypes.WAX_ON, at.x, at.y, at.z, 2, 0.4, 0.4, 0.4, 0);

		if (age < flight) {
			return;
		}

		switch (state) {
			case TO_PLAYER -> {
				if (isSpiky() || age >= flight + LINGER) {
					blow(level);
				}
			}
			case TO_TOWER -> {
				castle.struck(level, tower);
				discard();
			}
			default -> {
				if (age > flight + 10) {
					discard(); // a pá não veio buscar
				}
			}
		}
	}

	private void blow(ServerLevel level) {
		boolean spiky = isSpiky();
		double radius = spiky ? SPIKES : BLAST;
		level.playSound(null, getX(), getY(), getZ(), spiky ? ModEntities.CASTLE_URCHIN : ModEntities.CASTLE_ZERO, SoundSource.HOSTILE, 3.0F,
				spiky ? 1.0F : 0.6F);
		level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), spiky ? 4 : 1, 0.8, 0.3, 0.8, 0);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, (spiky ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("purple_concrete")) : Blocks.SAND).defaultBlockState()),
				getX(), getY() + 0.3, getZ(), 90, 1.4, 0.4, 1.4, 0.3);

		if (spiky) {
			for (int i = 0; i < 24; i++) {
				double angle = i * Math.PI / 12;
				level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.3, getZ(), 0, Math.cos(angle), 0.25, Math.sin(angle), 1.6);
			}
		}

		for (ServerPlayer player : List.copyOf(level.players())) {
			Vec3 way = player.position().add(0, 0.9, 0).subtract(center());

			if (player.isAlive() && !player.isSpectator() && !player.isCreative() && way.horizontalDistance() <= radius && Math.abs(way.y) < 2.6) {
				castle.hurt(level, player, spiky ? CastleEntity.URCHIN_DAMAGE : CastleEntity.BALL_DAMAGE);
				Vec3 push = way.multiply(1, 0, 1).normalize();
				player.setDeltaMovement(push.x * 0.7, 0.45, push.z * 0.7);
				player.syncVelocity = true;
			}
		}

		castle.missed();
		discard();
	}

	@Override
	public boolean isPickable() {
		return true;
	}

	@Override
	public float getPickRadius() {
		return 0.6F;
	}

	/** Espada, flecha ou soco: qualquer golpe de um jogador conta como tacada. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (castle == null || state != TO_PLAYER || !(source.getEntity() instanceof ServerPlayer player)) {
			return false;
		}

		if (isSpiky()) {
			blow(level);
			return true;
		}

		castle.returned(level, this, player);
		return true;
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
