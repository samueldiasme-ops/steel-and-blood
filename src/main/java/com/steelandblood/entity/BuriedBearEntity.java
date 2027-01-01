package com.steelandblood.entity;

import java.util.List;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.world.BossAreas;

/**
 * Urso Enterrado: bicho de pelúcia cheio de areia. Espera com a orelha de fora, salta em quem chega perto e abraça.
 * Cada golpe tira areia dele: fica menor e mais rápido. Sem ninguém por perto, se enterra de novo.
 */
public class BuriedBearEntity extends AnimatedMob implements Enemy {
	public static final float HUG_DAMAGE = 6;
	public static final float SQUEEZE_DAMAGE = 2;
	public static final float SWIPE_DAMAGE = 4;
	/** Enterrado é o primeiro: é assim que ele nasce. */
	public static final int BURIED = 0;
	public static final int BURST = 1;
	public static final int IDLE = 2;
	public static final int WALK = 3;
	public static final int HUG = 4;
	public static final int SQUEEZE = 5;
	public static final int RELEASE = 6;
	public static final int SWIPE = 7;
	public static final int DIG = 8;
	public static final int DEATH = 9;
	public static final List<String> FILES =
			List.of("buried", "burst", "idle", "walk", "hug", "squeeze", "release", "swipe", "dig", "death");
	/** Escuta passos até aqui; de quem anda agachado, só bem perto. */
	private static final double HEARING = 5;
	private static final double QUIET_HEARING = 1.8;
	private static final int ERUPTS = 8;
	private static final int GRAB = 12;
	private static final int HUG_TICKS = 19;
	private static final int SQUEEZE_TICKS = 100;
	private static final int SWIPE_HIT = 8;
	/** Vazio ele fica com este tanto do tamanho. */
	private static final float SMALLEST = 0.7F;
	private static final double SLOWEST = 0.21;
	private static final double FASTEST = 0.34;
	public static final int SITS = 23;
	public static final int DEATH_TICKS = 86;

	private static final ResourceKey<DamageType> CRUSH =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("abraco"));
	private static final EntityDimensions LUMP = EntityDimensions.scalable(1.3F, 0.6F).withEyeHeight(0.5F);

	private int cooldown = 20;
	private int alone;
	private int look;
	private float shownSize = 1;
	private float lastSize = 1;

	public BuriedBearEntity(EntityType<? extends BuriedBearEntity> type, Level level) {
		super(type, level);
		xpReward = 14;
		refreshDimensions();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 100)
				.add(Attributes.MOVEMENT_SPEED, SLOWEST)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.6)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.SCALE, 1)
				.add(Attributes.FOLLOW_RANGE, 20);
	}

	@Override
	protected void registerGoals() {
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	/** Enterrado, só o montinho de areia ocupa lugar. */
	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		return animId() == BURIED ? LUMP : super.getDefaultDimensions(pose);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		refreshDimensions();
	}

	@Override
	protected void start(int id) {
		super.start(id);
		refreshDimensions();
	}

	@Override
	protected float size() {
		return getScale();
	}

	/** Tamanho desenhado: encolhe aos poucos, sem pulo. */
	public float shownSize(float partial) {
		return Mth.lerp(partial, lastSize, shownSize);
	}

	@Override
	public void tick() {
		super.tick();

		if (level().isClientSide()) {
			lastSize = tickCount < 3 ? getScale() : shownSize;
			shownSize = tickCount < 3 ? getScale() : shownSize + (getScale() - shownSize) * 0.3F;
		}
	}

	public void play(int anim) {
		if (animId() != anim) {
			start(anim);
		}
	}

	/** Menos areia: menor e mais rápido. */
	private void empty() {
		float full = Math.clamp(getHealth() / getMaxHealth(), 0.0F, 1.0F);
		getAttribute(Attributes.SCALE).setBaseValue(SMALLEST + (1 - SMALLEST) * full);
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(FASTEST + (SLOWEST - FASTEST) * full);
	}

	// ---------- um tique por vez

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

		if (tickCount % 10 == 0) {
			empty();
		}

		if (animId() != HUG && animId() != SQUEEZE && isVehicle()) {
			ejectPassengers();
		}

		switch (animId()) {
			case BURIED -> buriedTick(level);
			case BURST -> burstTick(level, target);
			case HUG -> hugTick(level, target);
			case SQUEEZE -> squeezeTick(level);
			case RELEASE -> {
				getNavigation().stop();
				finish(16, 50);
			}
			case SWIPE -> swipeTick(level, target);
			case DIG -> digTick(level);
			default -> roam(level, target);
		}
	}

	private void finish(int length, int pause) {
		if (animTicks >= length) {
			cooldown = Math.max(cooldown, pause);
			start(IDLE);
		}
	}

	private void stand(LivingEntity target) {
		getNavigation().stop();

		if (target != null) {
			face(target.position(), 15);
		}
	}

	private void sand(ServerLevel level, Vec3 at, int count, double spread) {
		debris(level, at, Tumble.dust("sand"), count, spread);
	}

	// ---------- enterrado

	private void buriedTick(ServerLevel level) {
		getNavigation().stop();
		setDeltaMovement(0, getDeltaMovement().y, 0);
		setTarget(null);

		if (animTicks % 80 == 24 || animTicks % 80 == 60) {
			sound(ModEntities.BEAR_EAR, 0.8F, 0.95F + random.nextFloat() * 0.1F);
			sand(level, position().add(0, 0.1, 0), 4, 0.2);
		}

		if (animTicks < 20) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			double far = player.distanceTo(this);

			if (player.isAlive() && !player.isSpectator() && !player.isCreative() && far < (player.isShiftKeyDown() ? QUIET_HEARING : HEARING)
					&& Math.abs(player.getY() - getY()) < 3) {
				turnTo(yawTo(player.position()));
				setTarget(player);
				burst();
				return;
			}
		}
	}

	/** Explode para fora da areia. */
	public void burst() {
		alone = 0;
		start(BURST);
		sound(ModEntities.BEAR_BURST, 1.6F, 1.0F);
	}

	private void burstTick(ServerLevel level, LivingEntity target) {
		stand(target);

		if (animTicks == ERUPTS) {
			sand(level, position(), 90, 0.7);
			level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.4, getZ(), 12, 0.7, 0.2, 0.7, 0.06);

			for (ServerPlayer player : level.players()) {
				if (player.isAlive() && !player.isSpectator() && !player.isCreative() && player.distanceTo(this) < 3) {
					launch(player, 0.45, 0.3);
				}
			}
		}

		if (animTicks == ERUPTS * 2) {
			sand(level, position(), 40, 0.8);
		}

		finish(23, 12);
	}

	private void digTick(ServerLevel level) {
		getNavigation().stop();

		if (animTicks < 24 && animTicks % 2 == 0) {
			sand(level, position(), 16, 0.6);
		}

		if (animTicks >= 26) {
			start(BURIED);
		}
	}

	private boolean onSand(ServerLevel level) {
		return level.getBlockState(blockPosition().below()).is(BlockTags.SAND);
	}

	// ---------- perseguir

	private void roam(ServerLevel level, LivingEntity target) {
		if (animId() == WALK && animTicks % 10 == 4) {
			sound(ModEntities.BEAR_STEP, 0.6F, 1.25F - 0.3F * getScale());
			sand(level, position().add(0, -0.1, 0), 2, 0.15);
		}

		if (target == null) {
			getNavigation().stop();
			play(IDLE);

			if (++alone > 100 && onGround() && onSand(level)) {
				start(DIG);
				sound(ModEntities.BEAR_DIG, 1.2F, 1.0F);
			}

			return;
		}

		alone = 0;
		double distance = distanceTo(target);
		double reach = 0.6 + 0.4 * getScale();

		if (cooldown == 0 && distance < 3.6 * reach && hasLineOfSight(target) && !target.isPassenger() && random.nextInt(3) != 0) {
			hug();
			return;
		}

		if (cooldown == 0 && distance < 2.5 * reach) {
			swipe();
			return;
		}

		if (distance > 1.7 * reach) {
			if (tickCount % 6 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}

			play(WALK);
		} else {
			stand(target);
			play(IDLE);
		}
	}

	/** O desenho do passo acompanha a pressa. */
	@Override
	protected float pace() {
		return animId() == WALK ? 1 + (1 - getScale()) * 2.4F : 1;
	}

	// ---------- abraço

	public void hug() {
		getNavigation().stop();
		start(HUG);
		sound(ModEntities.BEAR_LEAP, 1.3F, 1.0F);
	}

	private void hugTick(ServerLevel level, LivingEntity target) {
		if (target != null && animTicks < GRAB && !isVehicle()) {
			face(target.position(), 18);
		}

		if (animTicks == 7 && target != null) {
			// pula para cima do alvo
			Vec3 way = target.position().subtract(position()).multiply(1, 0, 1);
			double far = Math.max(0.01, way.length());
			double push = Math.min(0.62, Math.max(0, far - 1) * 0.3);
			setDeltaMovement(way.x / far * push, 0.28, way.z / far * push);
		}

		if (animTicks == GRAB) {
			if (target != null && canGrab(target)) {
				grab(level, target);
			}
		}

		if (animTicks >= HUG_TICKS) {
			if (isVehicle()) {
				start(SQUEEZE);
				sound(ModEntities.BEAR_SQUEEZE, 1.1F, 1.0F);
			} else {
				cooldown = 35;
				start(IDLE);
			}
		}
	}

	private boolean canGrab(LivingEntity target) {
		Vec3 way = target.position().subtract(position());
		Vec3 front = ahead(1, 0).subtract(position()).normalize();
		return target.isAlive() && !target.isPassenger() && !(target instanceof Player player && (player.isCreative() || player.isSpectator()))
				&& way.horizontalDistance() < 1.5 + 0.8 * getScale() && Math.abs(way.y) < 1.6
				&& (way.horizontalDistance() < 0.9 || way.multiply(1, 0, 1).normalize().dot(front) > 0.4);
	}

	private void grab(ServerLevel level, LivingEntity target) {
		setDeltaMovement(0, getDeltaMovement().y, 0);
		target.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(CRUSH), this), HUG_DAMAGE);

		if (!target.isAlive()) {
			return;
		}

		target.startRiding(this, true, false);
		look = 4;
		sound(ModEntities.BEAR_HUG, 1.3F, 1.0F);
		sand(level, ahead(0.8, 0).add(0, 0.8, 0), 14, 0.3);

		if (target instanceof Player player) {
			player.sendOverlayMessage(Component.translatable("message.sab.bear_hug"));
		}
	}

	private void squeezeTick(ServerLevel level) {
		getNavigation().stop();
		setDeltaMovement(0, getDeltaMovement().y, 0);

		if (!(getFirstPassenger() instanceof LivingEntity held) || !held.isAlive()) {
			// escapuliu agachando? ele segura de novo; morreu ou sumiu? larga
			LivingEntity target = getTarget();

			if (target != null && target.isAlive() && target.level() == level && !target.isPassenger() && target.distanceTo(this) < 3
					&& !(target instanceof Player player && player.isCreative())) {
				target.startRiding(this, true, false);
			} else {
				finish(0, 30);
			}

			return;
		}

		if (animTicks % 10 == 1 && held instanceof Player player) {
			// o aviso do jogo manda agachar, e aqui agachar não solta
			player.sendOverlayMessage(Component.translatable("message.sab.bear_hug"));
		}

		if (animTicks % 20 == 0 && animTicks < SQUEEZE_TICKS) {
			sound(ModEntities.BEAR_SQUEEZE, 1.1F, 0.95F + random.nextFloat() * 0.1F);
		}

		if (animTicks % 20 == 10) {
			held.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(CRUSH), this),
					SQUEEZE_DAMAGE);
			sand(level, ahead(0.8, 0).add(0, 0.6, 0), 8, 0.3);
		}

		if (animTicks >= SQUEEZE_TICKS) {
			release(level);
		}
	}

	/** Solta quem estiver preso e cambaleia. */
	private void release(ServerLevel level) {
		Vec3 front = ahead(1, 0).subtract(position()).normalize();

		for (Entity held : List.copyOf(getPassengers())) {
			held.stopRiding();
			held.setDeltaMovement(front.x * 0.55, 0.3, front.z * 0.55);
			held.syncVelocity = true;

			if (held instanceof Player player) {
				player.sendOverlayMessage(Component.empty());
			}
		}

		start(RELEASE);
		sound(ModEntities.BEAR_RELEASE, 1.3F, 1.0F);
		sand(level, ahead(0.7, 0).add(0, 1, 0), 24, 0.3);
	}

	public boolean isHugging(Entity entity) {
		return hasPassenger(entity);
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return (animId() == HUG || animId() == SQUEEZE) && getPassengers().isEmpty();
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		Vec3 arms = ahead(1.15, 0);
		move.accept(passenger, arms.x, getY() + 0.3, arms.z);

		if (look > 0 && --look >= 0 && passenger instanceof ServerPlayer player) {
			// quem é agarrado dá de cara com ele
			player.lookAt(EntityAnchorArgument.Anchor.EYES, position().add(0, 1.9 * getScale(), 0));
		}
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		Vec3 front = ahead(1.5, 0).add(0, 0.2, 0);
		return level().noCollision(passenger, passenger.getDimensions(passenger.getPose()).makeBoundingBox(front)) ? front
				: position().add(0, 0.1, 0);
	}

	/** Quem está preso não dirige o urso. */
	@Override
	public LivingEntity getControllingPassenger() {
		return null;
	}

	// ---------- patada

	public void swipe() {
		getNavigation().stop();
		start(SWIPE);
		sound(ModEntities.BEAR_SWIPE, 1.2F, 1.0F);
	}

	private void swipeTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null && animTicks < SWIPE_HIT - 2) {
			face(target.position(), 20);
		}

		if (animTicks == SWIPE_HIT) {
			Vec3 front = ahead(1, 0).subtract(position()).normalize();

			for (ServerPlayer player : level.players()) {
				Vec3 way = player.position().subtract(position());

				if (player.isAlive() && !player.isSpectator() && way.horizontalDistance() < 1.3 + 1.5 * getScale() && Math.abs(way.y) < 2
						&& way.multiply(1, 0, 1).normalize().dot(front) > 0.2
						&& player.hurtServer(level, damageSources().mobAttack(this), SWIPE_DAMAGE)) {
					launch(player, 0.7, 0.34);
				}
			}
		}

		finish(16, 30);
	}

	// ---------- apanhar

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean hurt = super.hurtServer(level, source, amount);

		if (!hurt || !isAlive()) {
			return hurt;
		}

		empty();
		sand(level, position().add(0, getBbHeight() * 0.4, 0), 22, 0.3);

		if (animId() == BURIED) {
			if (source.getEntity() instanceof LivingEntity attacker) {
				setTarget(attacker);
				turnTo(yawTo(attacker.position()));
			}

			burst();
		} else if ((animId() == SQUEEZE || animId() == HUG && isVehicle()) && source.getEntity() != null) {
			release(level);
		}

		return hurt;
	}

	@Override
	public boolean isPushable() {
		return animId() != BURIED && super.isPushable();
	}

	/** A barriga abre, a areia vaza e ele murcha até virar só o pano; o olho de botão sai rolando. */
	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		ejectPassengers();
		setDeltaMovement(0, getDeltaMovement().y, 0);

		if (deathTime > 6 && deathTime < 52 && deathTime % 3 == 0) {
			double high = deathTime < SITS ? 0.7 : 0.35;
			sand(level, ahead(0.55, 0).add(0, high * getScale() - 0.2, 0), 12, 0.18);
		}

		if (deathTime == SITS) {
			sand(level, position(), 24, 0.6);
		}

		if (deathTime == 54) {
			sand(level, ahead(0.7, 0).add(0, -0.2, 0), 16, 0.5);
		}

		if (deathTime > 76 && deathTime < 84) {
			level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 3, 0.5, 0.05, 0.5, 0.02);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			remove(RemovalReason.KILLED);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return animId() == IDLE || animId() == WALK ? ModEntities.BEAR_IDLE : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 150;
	}

	/** Menor, a voz fica mais fina. */
	@Override
	public float getVoicePitch() {
		return 1 + (1 - getScale()) * 0.9F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.BEAR_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.BEAR_DEATH;
	}
}
