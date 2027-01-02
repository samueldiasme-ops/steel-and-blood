package com.steelandblood.entity;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.joml.Vector3f;
import org.joml.Vector3fc;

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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** O risco que a Bailarina deixa no gelo: acende, pisca e estoura em lascas. Também serve só de aviso, sem estourar. */
public class IceLineEntity extends Entity {
	public static final int SPIKES = 26;
	public static final double WIDE = 1.05;

	private static final EntityDataAccessor<Vector3fc> TO =
			SynchedEntityData.defineId(IceLineEntity.class, EntityDataSerializers.VECTOR3);
	/** Ticks até estourar. */
	private static final EntityDataAccessor<Integer> ARM =
			SynchedEntityData.defineId(IceLineEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BURSTS =
			SynchedEntityData.defineId(IceLineEntity.class, EntityDataSerializers.BOOLEAN);

	private BallerinaEntity boss;
	private float damage;
	private final Set<UUID> hit = new HashSet<>();

	public IceLineEntity(EntityType<? extends IceLineEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	static IceLineEntity draw(ServerLevel level, BallerinaEntity boss, Vec3 from, Vec3 to, int arm, float damage) {
		IceLineEntity line = ModEntities.ICE_LINE.create(level, EntitySpawnReason.MOB_SUMMONED);
		line.boss = boss;
		line.damage = damage;
		line.entityData.set(TO, to.subtract(from).toVector3f());
		line.entityData.set(ARM, arm);
		line.entityData.set(BURSTS, damage > 0);
		line.snapTo(from.x, from.y, from.z, 0, 0);
		level.addFreshEntity(line);
		return line;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(TO, new Vector3f());
		builder.define(ARM, 20);
		builder.define(BURSTS, false);
	}

	/** Fim do risco, a partir do começo. */
	public Vec3 way() {
		return new Vec3(entityData.get(TO));
	}

	public int arm() {
		return entityData.get(ARM);
	}

	public boolean bursts() {
		return entityData.get(BURSTS);
	}

	/** Distância de um ponto até o risco, no chão. */
	public static double distance(Vec3 point, Vec3 from, Vec3 to) {
		double dx = to.x - from.x, dz = to.z - from.z;
		double length = dx * dx + dz * dz;
		double t = length < 1.0E-6 ? 0 : Math.clamp(((point.x - from.x) * dx + (point.z - from.z) * dz) / length, 0, 1);
		return Math.hypot(point.x - from.x - dx * t, point.z - from.z - dz * t);
	}

	@Override
	public void tick() {
		super.tick();

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		int age = tickCount - arm();

		if (boss == null || boss.isRemoved() || boss.isDeadOrDying() || age > (bursts() ? SPIKES : 0)) {
			discard();
			return;
		}

		if (!bursts() || age < 0) {
			return;
		}

		Vec3 end = position().add(way());

		if (age == 0) {
			Vec3 middle = position().add(way().scale(0.5));
			level.playSound(null, middle.x, middle.y, middle.z, ModEntities.BALLERINA_BURST, SoundSource.HOSTILE, 2.6F,
					0.9F + random.nextFloat() * 0.2F);

			for (int i = 0; i <= 14; i++) {
				Vec3 at = position().lerp(end, i / 14.0);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()), at.x, at.y + 0.5, at.z, 9, 0.4,
						0.6, 0.4, 0.2);
			}
		}

		if (age <= SPIKES - 8) {
			for (ServerPlayer player : boss.fighters(level)) {
				if (player.getY() < getY() + 2.1 && distance(player.position(), position(), end) < WIDE && hit.add(player.getUUID())) {
					boss.hurt(level, player, damage);
				}
			}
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
