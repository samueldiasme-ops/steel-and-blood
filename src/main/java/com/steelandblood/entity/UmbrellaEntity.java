package com.steelandblood.entity;

import java.util.List;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.world.BossAreas;

/** Guarda-Chuva-Viva: flutua com a própria chuva e marca o chão um segundo antes de jogar um raio ali. */
public class UmbrellaEntity extends AnimatedMob implements Enemy {
	public static final float BOLT_DAMAGE = 5;
	public static final double BOLT_RADIUS = 1.15;
	public static final int FLOAT = 0;
	public static final int ZAP = 1;
	public static final List<String> FILES = List.of("float", "zap");
	/** Do aviso até o raio: 1 segundo. */
	public static final int WARNING = 20;
	private static final int ZAP_TICKS = 28;

	private static final ResourceKey<DamageType> BOLT =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("raio_vivo"));
	private static final EntityDataAccessor<Vector3fc> MARK =
			SynchedEntityData.defineId(UmbrellaEntity.class, EntityDataSerializers.VECTOR3);

	private int cooldown = 50;
	private Vec3 wander;

	public UmbrellaEntity(EntityType<? extends UmbrellaEntity> type, Level level) {
		super(type, level);
		xpReward = 8;
		setNoGravity(true);
	}

	@Override
	protected void tickDeath() {
		// sem vida, ela despenca do ar
		if (!level().isClientSide() && !onGround()) {
			move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, -Math.min(0.9, 0.05 * (deathTime + 1)), 0));
		}

		Tumble.tick(this, Tumble.dust("pink_wool"), ModEntities.BED_BLANKET, 0.9F);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 24)
				.add(Attributes.MOVEMENT_SPEED, 0.2)
				.add(Attributes.FOLLOW_RANGE, 24);
	}

	@Override
	protected void registerGoals() {
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(MARK, new Vector3f());
	}

	/** Onde o raio vai cair. */
	public Vec3 mark() {
		return new Vec3(entityData.get(MARK));
	}

	@Override
	public void travel(Vec3 input) {
		move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
		setDeltaMovement(getDeltaMovement().scale(0.86));
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (level().isClientSide()) {
			for (int i = 0; i < 2 && isAlive(); i++) {
				level().addParticle(ParticleTypes.FALLING_WATER, getRandomX(1.3), getY() + 0.5 + random.nextDouble() * 0.6,
						getRandomZ(1.3), 0, 0, 0);
			}
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		animTicks++;
		cooldown = Math.max(0, cooldown - 1);
		LivingEntity target = getTarget();

		if (target != null && (!target.isAlive() || BossAreas.contains(level, target.blockPosition()))) {
			setTarget(null);
			target = null;
		}

		if (tickCount % 20 == 0 && !hasCustomName() && BossAreas.contains(level, blockPosition())) {
			discard();
			return;
		}

		if (animId() == ZAP) {
			zapTick(level, target);
			return;
		}

		hover(level, target);

		if (target != null && cooldown == 0 && distanceTo(target) < 13 && hasLineOfSight(target)) {
			begin(target);
		}
	}

	private void hover(ServerLevel level, LivingEntity target) {
		Vec3 goal;

		if (target != null) {
			Vec3 away = position().subtract(target.position()).multiply(1, 0, 1);
			away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
			goal = target.position().add(away.scale(6));
			face(target.position(), 8);
		} else {
			if (wander == null || tickCount % 120 == 0) {
				wander = position().add(random.nextDouble() * 16 - 8, 0, random.nextDouble() * 16 - 8);
			}

			goal = wander;
			face(goal, 4);
		}

		int ground = Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ()),
				target != null ? target.getBlockY() - 3 : level.getMinY());
		double height = ground + 2.1 + Math.sin(tickCount * 0.08) * 0.3;
		Vec3 way = new Vec3(goal.x - getX(), Math.clamp(height - getY(), -1.0, 1.0) * 1.6, goal.z - getZ());
		double flat = way.horizontalDistance();
		double speed = flat < 0.8 ? 0 : 0.028;
		setDeltaMovement(getDeltaMovement().add(flat < 0.1 ? 0 : way.x / flat * speed, way.y * 0.03,
				flat < 0.1 ? 0 : way.z / flat * speed));
	}

	/** Marca o chão embaixo do alvo e começa a contagem. */
	public void begin(LivingEntity target) {
		entityData.set(MARK, target.position().toVector3f());
		start(ZAP);
		soundAt(position(), ModEntities.UMBRELLA_WARN, 1.4F, 1.0F);
	}

	private void zapTick(ServerLevel level, LivingEntity target) {
		if (target != null) {
			face(target.position(), 10);
		}

		if (animTicks == WARNING) {
			Vec3 at = mark();
			soundAt(at, ModEntities.UMBRELLA_BOLT, 2.2F, 0.95F + random.nextFloat() * 0.1F);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.3, at.z, 30, 0.5, 0.3, 0.5, 0.3);

			for (ServerPlayer player : level.players()) {
				Vec3 offset = player.position().subtract(at);

				if (player.isAlive() && !player.isSpectator() && offset.horizontalDistance() <= BOLT_RADIUS + 0.3
						&& offset.y > -1.5 && offset.y < 3) {
					damage(level, player, BOLT, BOLT_DAMAGE);
				}
			}
		}

		if (animTicks >= ZAP_TICKS) {
			cooldown = 60 + random.nextInt(30);
			start(FLOAT);
		}
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModEntities.UMBRELLA_HUM;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 160;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.UMBRELLA_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.UMBRELLA_DEATH;
	}
}
