package com.steelandblood.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.Cogs;

/** Engrenagem no apoio da sala dela ou caída no chão. Não é salva: {@link Cogs} a refaz no lugar certo. */
public class CogEntity extends Entity {
	/** Quanto dura o voo de quando ela cai das costas ou é cuspida. */
	public static final int FLIGHT = 13;
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(CogEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> HOME = SynchedEntityData.defineId(CogEntity.class, EntityDataSerializers.BOOLEAN);
	/** De onde ela vem voando, em oitavos de bloco; 0 é parada. */
	private static final EntityDataAccessor<Integer> TOSS = SynchedEntityData.defineId(CogEntity.class, EntityDataSerializers.INT);

	public CogEntity(EntityType<? extends CogEntity> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(KIND, 0);
		builder.define(HOME, true);
		builder.define(TOSS, 0);
	}

	public void setup(int kind, boolean home, Vec3 from) {
		entityData.set(KIND, kind);
		entityData.set(HOME, home);
		entityData.set(TOSS, from == Vec3.ZERO ? 0 : pack(from.x) << 16 | pack(from.y) << 8 | pack(from.z));
	}

	private static int pack(double value) {
		return Mth.clamp((int) Math.round(value * 8) + 128, 1, 255);
	}

	public int kind() {
		return entityData.get(KIND);
	}

	public boolean isHome() {
		return entityData.get(HOME);
	}

	/** Distância até o lugar final neste instante do voo. */
	public Vec3 flight(float partial) {
		int toss = entityData.get(TOSS);
		float r = (tickCount + partial) / FLIGHT;

		if (toss == 0 || r >= 1) {
			return Vec3.ZERO;
		}

		Vec3 from = new Vec3((toss >> 16 & 255) - 128, (toss >> 8 & 255) - 128, (toss & 255) - 128).scale(1 / 8.0);
		// sobe um pouco e cai cada vez mais rápido
		return new Vec3(from.x * (1 - r), from.y * (1 - r * r) + 1.2 * r * (1 - r), from.z * (1 - r));
	}

	@Override
	public void tick() {
		super.tick();

		if (level() instanceof ServerLevel level) {
			if (tickCount == FLIGHT && entityData.get(TOSS) != 0) {
				level.playSound(null, getX(), getY(), getZ(), ModEntities.COG_DROP, SoundSource.BLOCKS, 1.0F, 1.45F - kind() * 0.25F);
			}

			// um tique-taque baixinho, para dar para achar de ouvido
			if (tickCount % 100 == 60) {
				level.playSound(null, getX(), getY(), getZ(), ModEntities.COG_TICK, SoundSource.BLOCKS, 1.3F, 1.2F - kind() * 0.12F);
			}
		} else if (random.nextInt(9) == 0) {
			level().addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, getX() + random.nextGaussian() * 0.4, getY() + 0.3 + random.nextDouble() * 1.3,
					getZ() + random.nextGaussian() * 0.4, 0, 0.015, 0);
		}
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public InteractionResult interact(Player who, InteractionHand hand, Vec3 at) {
		if (hand == InteractionHand.MAIN_HAND && who instanceof ServerPlayer player) {
			Cogs.take(player, this);
		}

		return InteractionResult.SUCCESS;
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
