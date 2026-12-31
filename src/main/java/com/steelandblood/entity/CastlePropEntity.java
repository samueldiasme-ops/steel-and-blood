package com.steelandblood.entity;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** O que o castelo deixa pela arena: o balde que prende, as torres que caem do céu e o castelinho do fim. */
public class CastlePropEntity extends Entity {
	public static final int BUCKET = 0;
	public static final int TOWER = 1;
	public static final int MINI = 2;
	public static final int BALL = 3;
	public static final int URCHIN = 4;
	/** Nomes no arquivo de modelos, na mesma ordem. */
	public static final List<String> FILES = List.of("balde", "torre", "mini", "bola", "ourico");
	public static final int BUCKET_HITS = 3;
	public static final double TOWER_RADIUS = 2.1;
	private static final int BUCKET_TICKS = 90;
	private static final int TOWER_TICKS = 90;

	private static final EntityDataAccessor<Integer> KIND =
			SynchedEntityData.defineId(CastlePropEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FLIGHT =
			SynchedEntityData.defineId(CastlePropEntity.class, EntityDataSerializers.INT);
	/** De onde saiu, relativo ao lugar onde cai (a entidade já fica no lugar da queda). */
	private static final EntityDataAccessor<Vector3fc> FROM =
			SynchedEntityData.defineId(CastlePropEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Integer> HITS =
			SynchedEntityData.defineId(CastlePropEntity.class, EntityDataSerializers.INT);

	private CastleEntity castle;
	private float damage;
	private UUID held;
	private int struckAt = -100;

	public CastlePropEntity(EntityType<? extends CastlePropEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	static CastlePropEntity launch(ServerLevel level, CastleEntity castle, int kind, Vec3 from, Vec3 to, int flight, float damage) {
		CastlePropEntity prop = ModEntities.CASTLE_PROP.create(level, EntitySpawnReason.MOB_SUMMONED);
		prop.castle = castle;
		prop.damage = damage;
		prop.entityData.set(KIND, kind);
		prop.entityData.set(FLIGHT, flight);
		prop.entityData.set(FROM, from.subtract(to).toVector3f());
		prop.snapTo(to.x, to.y, to.z, castle.getYRot(), 0);
		level.addFreshEntity(prop);
		return prop;
	}

	/** O castelinho que sobra quando a fortaleza cai. */
	static void mini(ServerLevel level, Vec3 at, float yaw) {
		CastlePropEntity prop = ModEntities.CASTLE_PROP.create(level, EntitySpawnReason.MOB_SUMMONED);
		prop.entityData.set(KIND, MINI);
		prop.entityData.set(FLIGHT, 0);
		prop.snapTo(at.x, at.y, at.z, yaw, 0);
		level.addFreshEntity(prop);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(KIND, BUCKET);
		builder.define(FLIGHT, 12);
		builder.define(FROM, new Vector3f());
		builder.define(HITS, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (HITS.equals(key)) {
			struckAt = tickCount;
		}
	}

	public int kind() {
		return entityData.get(KIND);
	}

	public int hits() {
		return entityData.get(HITS);
	}

	/** Balanço do balde quando alguém bate por dentro. */
	public float rattle(float partial) {
		float since = tickCount - struckAt + partial;
		return hits() == 0 || since > 5 ? 0 : (1 - since / 5) * (hits() % 2 == 0 ? -12 : 12);
	}

	public float flight(float partial) {
		int ticks = entityData.get(FLIGHT);
		return ticks == 0 ? 1 : (tickCount + partial) / ticks;
	}

	/** Onde o objeto está, relativo ao lugar da queda. */
	public Vec3 offset(float partial) {
		float r = Math.min(1, flight(partial));

		if (kind() == TOWER) {
			// sobe quase reto, atravessa lá no alto e despenca
			double across = Math.min(1, r * 1.25);
			double high = r < 0.8 ? 11 * Math.sin(Math.PI * r / 1.6) : 11 * Math.sin(Math.PI / 2) * (1 - (r - 0.8) / 0.2);
			Vec3 from = new Vec3(entityData.get(FROM));
			return new Vec3(from.x * (1 - across), (r < 0.8 ? from.y : from.y * (1 - (r - 0.8) / 0.2)) + high, from.z * (1 - across));
		}

		return new Vec3(entityData.get(FROM)).scale(1 - r).add(0, 4 * 3 * r * (1 - r), 0);
	}

	/** Ticks desde que caiu. */
	public float landed(float partial) {
		return tickCount + partial - entityData.get(FLIGHT);
	}

	public boolean isHolding() {
		return held != null && !isRemoved();
	}

	@Override
	public void tick() {
		super.tick();

		if (!(level() instanceof ServerLevel level) || kind() == MINI) {
			return;
		}

		int age = tickCount - entityData.get(FLIGHT);

		if (age == 0) {
			land(level);
		}

		if (kind() == TOWER ? age >= TOWER_TICKS : age >= BUCKET_TICKS || age > 8 && held == null) {
			if (kind() == BUCKET) {
				shatter(level);
			} else {
				discard();
			}

			return;
		}

		if (held != null) {
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(held);

			if (player == null || !player.isAlive() || player.level() != level) {
				shatter(level);
			} else if (player.position().subtract(position()).horizontalDistance() > 0.25) {
				player.teleportTo(level, getX(), getY(), getZ(), Set.of(), player.getYRot(), player.getXRot(), true);
			}
		}
	}

	private void land(ServerLevel level) {
		level.playSound(null, getX(), getY(), getZ(), kind() == TOWER ? ModEntities.CASTLE_TOWER_LAND : ModEntities.CASTLE_BUCKET,
				SoundSource.HOSTILE, 2.2F, 0.9F + random.nextFloat() * 0.2F);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), getX(), getY() + 0.2, getZ(), 70,
				1.0, 0.2, 1.0, 0.2);

		if (castle == null) {
			return;
		}

		for (ServerPlayer player : castle.fighters(level)) {
			double distance = player.position().subtract(position()).horizontalDistance();

			if (kind() == TOWER) {
				if (distance <= TOWER_RADIUS && player.getY() < getY() + 2.5) {
					castle.crush(level, player, damage);
				}
			} else if (held == null && distance <= 1.7 && player.getY() < getY() + 2) {
				held = player.getUUID();
				player.stopRiding();
				player.teleportTo(level, getX(), getY(), getZ(), Set.of(), player.getYRot(), player.getXRot(), true);
				player.sendOverlayMessage(Component.translatable("message.sab.bucket"));
				castle.sound(ModEntities.CASTLE_MOCK, 2.4F, 1.0F);
			}
		}
	}

	void shatter(ServerLevel level) {
		if (isRemoved()) {
			return;
		}

		level.playSound(null, getX(), getY(), getZ(), ModEntities.CASTLE_BUCKET_BREAK, SoundSource.HOSTILE, 2.0F, 1.0F);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("red_concrete")).defaultBlockState()), getX(), getY() + 1, getZ(),
				110, 0.7, 0.7, 0.7, 0.25);
		held = null;
		discard();
	}

	@Override
	public boolean isPickable() {
		return kind() == BUCKET && tickCount > entityData.get(FLIGHT);
	}

	/** Quem está preso (ou um amigo do lado de fora) quebra o balde em três golpes. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (kind() != BUCKET || !(source.getEntity() instanceof ServerPlayer) || tickCount <= entityData.get(FLIGHT)
				|| tickCount - lastHit < 6) {
			return false;
		}

		lastHit = tickCount;
		entityData.set(HITS, hits() + 1);
		level.playSound(null, getX(), getY(), getZ(), ModEntities.CASTLE_BUCKET_HIT, SoundSource.HOSTILE, 1.8F, 0.9F + hits() * 0.12F);

		if (hits() >= BUCKET_HITS) {
			shatter(level);
		}

		return true;
	}

	private int lastHit = -100;

	@Override
	public boolean shouldBeSaved() {
		return kind() == MINI && super.shouldBeSaved();
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		entityData.set(KIND, input.getIntOr("Kind", MINI));
		entityData.set(FLIGHT, 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("Kind", kind());
	}
}
