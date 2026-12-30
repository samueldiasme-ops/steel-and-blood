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
import net.minecraft.world.entity.MoverType;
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

/**
 * Guarda-Chuva-Viva: nada no ar aos impulsos, com a própria chuva. Marca o chão um segundo antes do raio
 * ou se fecha e mergulha de ponta; se erra, fica cravada no chão por um tempo.
 */
public class UmbrellaEntity extends AnimatedMob implements Enemy {
	public static final float BOLT_DAMAGE = 5;
	public static final float STAB_DAMAGE = 6;
	public static final double BOLT_RADIUS = 1.15;
	public static final int FLOAT = 0;
	public static final int SWIM = 1;
	public static final int NOTICE = 2;
	public static final int ZAP = 3;
	public static final int DIVE = 4;
	public static final int STUCK = 5;
	public static final int POP = 6;
	public static final int DEATH = 7;
	public static final List<String> FILES = List.of("float", "swim", "notice", "zap", "dive", "stuck", "pop", "death");
	/** Do aviso até o raio: 1 segundo. */
	public static final int WARNING = 20;
	/** Na morte: quando o vento a vira do avesso, quando o próprio raio cai nela e quando some. */
	public static final int FLIPPED = 7;
	public static final int STRUCK = 28;
	public static final int DEATH_TICKS = 88;
	private static final int ZAP_TICKS = 28;
	private static final int NOTICE_TICKS = 22;
	/** Mergulho: mira no tique 9, solta no 12 e chega 7 depois. */
	private static final int AIM = 9;
	private static final int DROP = 12;
	private static final int FLIGHT = 7;
	private static final int STUCK_TICKS = 36;
	private static final int POP_TICKS = 14;

	private static final ResourceKey<DamageType> BOLT =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("raio_vivo"));
	private static final ResourceKey<DamageType> STAB =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("estocada_viva"));
	private static final EntityDataAccessor<Vector3fc> MARK =
			SynchedEntityData.defineId(UmbrellaEntity.class, EntityDataSerializers.VECTOR3);

	private int cooldown = 30;
	private int bolts;
	private int waited;
	private int unseen = 200;
	private Vec3 wander;
	private Vec3 aim = Vec3.ZERO;
	private Vec3 flight = Vec3.ZERO;
	private boolean stabbed;
	private boolean low;

	public UmbrellaEntity(EntityType<? extends UmbrellaEntity> type, Level level) {
		super(type, level);
		xpReward = 8;
		setNoGravity(true);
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
		move(MoverType.SELF, getDeltaMovement());
		setDeltaMovement(getDeltaMovement().scale(0.86));
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (level().isClientSide() && animId() != DIVE && animId() != STUCK) {
			for (int i = 0; i < 3 && isAlive(); i++) {
				level().addParticle(ParticleTypes.FALLING_WATER, getRandomX(1.1), getY() + 0.7 + random.nextDouble() * 0.7,
						getRandomZ(1.1), 0, 0, 0);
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

		switch (animId()) {
			case NOTICE -> noticeTick(level, target);
			case ZAP -> zapTick(level, target);
			case DIVE -> diveTick(level, target);
			case STUCK -> stuckTick();
			case POP -> popTick(level);
			default -> swimTick(level, target);
		}
	}

	private void swimTick(ServerLevel level, LivingEntity target) {
		if (target != null && unseen > 160) {
			// viu alguém depois de um tempo sozinha: fecha, gira e abre de estalo
			unseen = 0;
			start(NOTICE);
			soundAt(position(), ModEntities.UMBRELLA_TWIRL, 1.3F, 1.0F);
			return;
		}

		unseen = target == null ? unseen + 1 : 0;
		hover(level, target);

		if (target == null || cooldown > 0 || distanceTo(target) > 13 || !hasLineOfSight(target)) {
			return;
		}

		double far = position().subtract(target.position()).horizontalDistance();
		boolean dive = bolts >= 2 || bolts > 0 && random.nextInt(2) == 0;

		if (dive && far > 2.5 && far < 9.5) {
			dive();
		} else if (bolts < 2 || far <= 2.5 || cooldown == 0 && waited++ > 50) {
			begin(target);
		}

		// longe demais para a estocada: segue nadando até chegar perto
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

		Vec3 way = goal.subtract(position());
		double flat = way.horizontalDistance();
		boolean swimming = animId() == SWIM;

		if ((swimming ? animTicks >= 20 && animTicks % 20 == 0 : animTicks >= 8) && swimming != flat > (swimming ? 0.8 : 1.6)) {
			start(swimming ? FLOAT : SWIM);
			swimming = !swimming;
		}

		// a cada segundo a copa se fecha e empurra; no resto do tempo ela desliza
		double push = !swimming || flat < 0.3 ? 0 : animTicks % 20 >= 2 && animTicks % 20 < 8 ? 0.085 : 0.012;
		setDeltaMovement(getDeltaMovement().add(flat < 0.1 ? 0 : way.x / flat * push, climb(level, target, 1.4),
				flat < 0.1 ? 0 : way.z / flat * push));
	}

	/** Empurrão para cima ou para baixo que leva à altura pedida acima do chão. */
	private double climb(ServerLevel level, LivingEntity target, double height) {
		int ground = Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ()),
				target != null ? target.getBlockY() - 3 : level.getMinY());
		// pedra ou barranco no caminho: sobe antes de bater
		Vec3 heading = getDeltaMovement().horizontalDistanceSqr() > 0.0004 || target == null ? getDeltaMovement()
				: target.position().subtract(position());
		heading = heading.multiply(1, 0, 1).normalize();

		for (int step = 1; step <= 3; step++) {
			int ahead = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(getX() + heading.x * step),
					(int) Math.floor(getZ() + heading.z * step));

			if (ahead > ground && ahead < getY() + 6) {
				ground = ahead;
			}
		}

		if (horizontalCollision) {
			return 0.075;
		}

		return Math.clamp(ground + height + Math.sin(tickCount * 0.08) * 0.2 - getY(), -1.0, 1.0) * 0.048;
	}

	private void noticeTick(ServerLevel level, LivingEntity target) {
		if (target != null) {
			face(target.position(), 12);
		}

		setDeltaMovement(getDeltaMovement().add(0, climb(level, target, 1.4), 0));

		if (animTicks == 14) {
			level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 1.6, getZ(), 60, 1.1, 0.3, 1.1, 0.4);
			level.sendParticles(ParticleTypes.FALLING_WATER, getX(), getY() + 1.8, getZ(), 30, 1.4, 0.3, 1.4, 0);
		}

		if (animTicks >= NOTICE_TICKS) {
			cooldown = Math.max(cooldown, 12);
			start(FLOAT);
		}
	}

	/** Marca o chão embaixo do alvo e começa a contagem. */
	public void begin(LivingEntity target) {
		bolts++;
		waited = 0;
		unseen = 0;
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
			cooldown = 40 + random.nextInt(25);
			start(FLOAT);
		}
	}

	/** Vira a ponta para baixo e se fecha. */
	public void dive() {
		bolts = 0;
		waited = 0;
		unseen = 0;
		stabbed = false;
		flight = Vec3.ZERO;
		start(DIVE);
		soundAt(position(), ModEntities.UMBRELLA_FOLD, 1.4F, 1.0F);
	}

	private void diveTick(ServerLevel level, LivingEntity target) {
		if (animTicks <= AIM) {
			if (target != null) {
				face(target.position(), 20);
				aim = target.position();
			} else if (animTicks == 1) {
				aim = ahead(5, 0);
			}
		}

		if (animTicks < DROP) {
			setDeltaMovement(getDeltaMovement().multiply(0.6, 1, 0.6).add(0, climb(level, target, 2.5) * 1.6, 0));
			return;
		}

		if (animTicks == DROP) {
			Vec3 way = aim.subtract(position());
			double flat = Math.max(0.01, way.horizontalDistance());
			double reach = Math.min(flat, 10) / flat;
			flight = new Vec3(way.x * reach / FLIGHT, Math.min(-0.2, way.y / FLIGHT), way.z * reach / FLIGHT);
			soundAt(position(), ModEntities.UMBRELLA_DIVE, 1.5F, 1.0F);
		}

		setDeltaMovement(flight);

		for (ServerPlayer player : level.players()) {
			if (!stabbed && player.isAlive() && !player.isSpectator()
					&& player.getBoundingBox().intersects(getBoundingBox().deflate(0.35, 0, 0.35))) {
				stabbed = damage(level, player, STAB, STAB_DAMAGE);

				if (stabbed) {
					launch(player, 0.6, 0.3);
				}
			}
		}

		if (isInWater()) {
			splash(level, position(), 60, 0.8);
			pop();
		} else if (animTicks > DROP && onGround()) {
			setDeltaMovement(Vec3.ZERO);
			start(STUCK);
			sound(ModEntities.UMBRELLA_STICK, 1.5F, 1.0F);
			debris(level, position(), level.getBlockState(blockPosition().below()), 40, 0.4);
		} else if (animTicks > DROP + 26) {
			pop();
		}
	}

	private void stuckTick() {
		setDeltaMovement(Vec3.ZERO);

		if (animTicks % 12 == 6) {
			sound(ModEntities.UMBRELLA_TUG, 1.1F, 0.95F + random.nextFloat() * 0.15F);
		}

		if (animTicks >= STUCK_TICKS) {
			pop();
		}
	}

	private void pop() {
		start(POP);
		sound(ModEntities.UMBRELLA_POP, 1.4F, 1.0F);
	}

	private void popTick(ServerLevel level) {
		if (animTicks == 4) {
			setDeltaMovement(0, 0.3, 0);
			level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.8, getZ(), 40, 1.0, 0.3, 1.0, 0.3);

			for (ServerPlayer player : level.players()) {
				if (player.isAlive() && !player.isSpectator() && player.distanceTo(this) < 2.4) {
					launch(player, 0.45, 0.2);
				}
			}
		}

		if (animTicks >= POP_TICKS) {
			cooldown = 40 + random.nextInt(25);
			start(FLOAT);
		}
	}

	/** O vento a vira do avesso, o próprio raio cai nela, e ela despenca queimada. */
	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		if (deathTime == 1) {
			low = !level.noCollision(this, getBoundingBox().move(0, -0.8, 0));
		}

		if (deathTime == FLIPPED) {
			level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.8, getZ(), 16, 0.7, 0.3, 0.7, 0.12);
			level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 1.8, getZ(), 40, 1.0, 0.3, 1.0, 0.4);
		}

		if (low && deathTime >= FLIPPED && deathTime < FLIPPED + 8) {
			move(MoverType.SELF, new Vec3(0, 0.17, 0));
		}

		if (deathTime == STRUCK) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1.4, getZ(), 50, 0.6, 0.8, 0.6, 0.4);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.6, getZ(), 20, 0.6, 0.6, 0.6, 0.03);
		}

		if (deathTime > STRUCK + 4 && !onGround()) {
			double speed = isInWater() ? 0.04 : Math.min(0.9, 0.075 * (deathTime - STRUCK - 4));
			move(MoverType.SELF, new Vec3(0, -speed, 0));
		}

		if (deathTime == 41) {
			debris(level, position(), level.getBlockState(blockPosition().below()), 24, 0.6);
		}

		if (deathTime > STRUCK && deathTime < 70 && deathTime % 2 == 0) {
			level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.7, getZ(), 3, 0.4, 0.3, 0.4, 0.02);
		}

		if (deathTime > 66 && deathTime < 84) {
			level.sendParticles(ParticleTypes.ASH, getX(), getY() + 0.4, getZ(), 10, 0.7, 0.3, 0.7, 0.02);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			// sobra a última gota
			level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.1, getZ(), 8, 0.1, 0.05, 0.1, 0.05);
			remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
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
