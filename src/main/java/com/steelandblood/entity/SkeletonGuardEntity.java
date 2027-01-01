package com.steelandblood.entity;

import java.util.EnumSet;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Esqueleto Guarda: 5 blocos, anda devagar, ergue o escudo (defende pela frente; machado abre a guarda)
 * e golpeia com a espada de osso tirando 5 corações. O segundo golpe é a escudada: tira 3 corações e empurra longe,
 * mas deixa a guarda aberta. Quando morre, desmonta osso por osso.
 */
public class SkeletonGuardEntity extends Monster {
	public static final float DAMAGE = 10;
	public static final float BASH_DAMAGE = 6;
	public static final int ATTACK_TICKS = 30;
	public static final int HIT_TICK = 18;
	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int GUARD = 2;
	public static final int ATTACK = 3;
	public static final int BASH = 4;
	public static final int ALERT = 5;
	/** Só no desenho: os ossos caindo. */
	public static final int DEATH = 6;
	public static final int BASH_TICKS = 32;
	public static final int BASH_HIT = 12;
	/** Depois da escudada ele fica desequilibrado, sem defesa. */
	public static final int OPEN_TICKS = 34;
	public static final int ALERT_TICKS = 29;
	/** Do golpe final até o último osso virar pó. */
	public static final int DEATH_TICKS = 66;
	private static final int ALERT_AGAIN = 400;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(SkeletonGuardEntity.class, EntityDataSerializers.INT);

	private BlockPos home = BlockPos.ZERO;
	private int attackTicks = -1;
	private int cooldown;
	private int shieldDown;
	private boolean bashing;
	/** Começa em verdadeiro para o primeiro golpe ser sempre o da espada. */
	private boolean lastWasBash = true;
	private int opened;
	private int alertTicks = -1;
	private int alertCooldown;
	private boolean hadTarget;
	private int stepTicks;
	// cliente
	private int clientAnimStart;
	private int clientAnim;
	private int previousAnim;
	private float previousTime;

	public SkeletonGuardEntity(EntityType<? extends SkeletonGuardEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		// joelhos no chão, crânio no chão e, no fim, pó de osso
		if (deathTime == 11 || deathTime == 19 || deathTime == 42) {
			dust(level, deathTime == 11 ? 8 : 18, 0.5);
		} else if (deathTime >= 55 && deathTime % 2 == 0) {
			dust(level, 9, 0.8);
			level.sendParticles(ParticleTypes.WHITE_ASH, getX(), getY() + 0.5, getZ(), 12, 0.8, 0.4, 0.8, 0.02);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
		}
	}

	private void dust(ServerLevel level, int count, double spread) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()), getX(),
				getY() + 0.2, getZ(), count, spread, 0.12, spread, 0.08);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 80)
				.add(Attributes.MOVEMENT_SPEED, 0.17)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 20);
	}

	public BlockPos home() {
		return home;
	}

	public void setHome(BlockPos pos) {
		home = pos;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new SwordGoal());
		goalSelector.addGoal(5, new GuardPostGoal());
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, IDLE);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			previousAnim = clientAnim;
			previousTime = tickCount - clientAnimStart;
			clientAnim = anim();
			clientAnimStart = tickCount;
		}
	}

	public int anim() {
		return entityData.get(ANIM);
	}

	public float animTime(float partial) {
		return tickCount - clientAnimStart + partial;
	}

	/** Pose de onde ele veio, para uma animação emendar na outra. */
	public int previousAnim() {
		return previousAnim;
	}

	public float previousTime() {
		return previousTime;
	}

	public boolean isGuarding() {
		return (anim() == GUARD || anim() == ALERT) && shieldDown <= 0;
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (level().isClientSide() || !isAlive()) {
			return;
		}

		if (cooldown > 0) {
			cooldown--;
		}

		if (shieldDown > 0) {
			shieldDown--;
		}

		if (alertCooldown > 0) {
			alertCooldown--;
		}

		if (opened > 0) {
			opened--;
			getNavigation().stop();
		}

		notice();
		int next;
		boolean moving = !getNavigation().isDone();

		if (attackTicks >= 0) {
			if (bashing) {
				bash();
			} else {
				attack();
			}

			next = attackTicks < 0 ? shieldDown > 0 ? IDLE : GUARD : bashing ? BASH : ATTACK;
		} else if (alertTicks >= 0) {
			next = ALERT;
		} else if (opened > 0) {
			next = IDLE;
		} else if (getTarget() != null && shieldDown <= 0) {
			next = GUARD;
		} else {
			next = moving ? WALK : IDLE;
		}

		if (next != anim()) {
			entityData.set(ANIM, next);
		}

		// um passo a cada meia volta da animação de andar
		stepTicks = moving && attackTicks < 0 ? stepTicks + 1 : 0;

		if (stepTicks % 18 == 5) {
			play(ModEntities.GUARD_STEP, 0.8F, 0.94F + random.nextFloat() * 0.12F);
		}
	}

	/** Viu alguém: para, bate a espada no escudo duas vezes e só então vem. */
	private void notice() {
		LivingEntity target = getTarget();

		if (target != null && !hadTarget && alertCooldown <= 0 && attackTicks < 0) {
			alertTicks = 0;
			alertCooldown = ALERT_AGAIN;
			play(ModEntities.GUARD_ALERT, 1.3F, 1.0F);
		}

		hadTarget = target != null;

		if (alertTicks >= 0) {
			getNavigation().stop();

			if (target != null) {
				face(target);
			}

			if ((alertTicks == 11 || alertTicks == 19) && level() instanceof ServerLevel level) {
				Vec3 front = position().add(Vec3.directionFromRotation(0, getYRot()).scale(1.5));
				level.sendParticles(ParticleTypes.CRIT, front.x, front.y + 3.6, front.z, 8, 0.1, 0.1, 0.1, 0.3);
			}

			if (++alertTicks >= ALERT_TICKS) {
				alertTicks = -1;
			}
		}
	}

	/** Acerta quem estiver na frente: o alvo e os outros jogadores que estiverem juntos. */
	private java.util.List<LivingEntity> inReach(double reach, double degrees) {
		return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach),
				other -> (other == getTarget() || other instanceof Player player && !player.isCreative() && !player.isSpectator())
						&& other.isAlive() && distanceTo(other) <= reach && inFront(other.position(), degrees));
	}

	/** Recua o escudo, avança e empurra. Depois fica com a guarda aberta. */
	private void bash() {
		LivingEntity target = getTarget();
		attackTicks++;
		getNavigation().stop();

		if (attackTicks < BASH_HIT - 2 && target != null) {
			face(target);
		}

		if (attackTicks == 2) {
			play(ModEntities.GUARD_LUNGE, 1.0F, 1.0F);
		}

		Vec3 look = Vec3.directionFromRotation(0, yBodyRot);

		if (attackTicks == BASH_HIT - 2) {
			setDeltaMovement(getDeltaMovement().add(look.scale(0.5)));
		}

		if (attackTicks == BASH_HIT) {
			java.util.List<LivingEntity> victims = inReach(4.2, 60);

			for (LivingEntity victim : victims) {
				victim.hurtServer((ServerLevel) level(), damageSources().mobAttack(this), BASH_DAMAGE);
				// o empurrão vem mesmo se o jogador defender
				victim.setDeltaMovement(look.x * 1.35, 0.42, look.z * 1.35);
				victim.syncVelocity = true;
			}

			if (!victims.isEmpty()) {
				play(ModEntities.GUARD_BASH, 1.2F, 0.95F + random.nextFloat() * 0.1F);
				Vec3 front = position().add(look.scale(2.2));
				((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, front.x, front.y + 1, front.z, 10, 0.4, 0.4, 0.4, 0.06);
			}
		}

		if (attackTicks >= BASH_TICKS) {
			attackTicks = -1;
			opened = OPEN_TICKS;
			shieldDown = Math.max(shieldDown, OPEN_TICKS);
			cooldown = OPEN_TICKS + 6;
		}
	}

	private void attack() {
		LivingEntity target = getTarget();
		attackTicks++;
		getNavigation().stop();

		if (attackTicks < HIT_TICK - 5 && target != null) {
			face(target);
		}

		if (attackTicks == HIT_TICK - 7) {
			play(ModEntities.GUARD_SWING, 1.0F, 1.0F);
		}

		if (attackTicks == HIT_TICK) {
			for (LivingEntity victim : inReach(4.4, 75)) {
				victim.hurtServer((ServerLevel) level(), damageSources().mobAttack(this), DAMAGE);
			}

			// a lâmina termina no chão
			play(ModEntities.GUARD_SLAM, 1.0F, 0.95F + random.nextFloat() * 0.1F);
			Vec3 tip = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(2.6));
			BlockPos ground = BlockPos.containing(tip.x, tip.y - 0.2, tip.z);
			BlockState floor = level().getBlockState(ground);

			if (!floor.isAir()) {
				((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), tip.x, tip.y + 0.1,
						tip.z, 14, 0.25, 0.05, 0.25, 0.1);
			}
		}

		if (attackTicks >= ATTACK_TICKS) {
			attackTicks = -1;
			cooldown = 24;
		}
	}

	private void face(LivingEntity target) {
		float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - getZ(), target.getX() - getX())) - 90;
		setYRot(yaw);
		setYBodyRot(yaw);
		setYHeadRot(yaw);
	}

	private boolean inFront(Vec3 point, double degrees) {
		Vec3 to = point.subtract(position()).multiply(1, 0, 1);

		if (to.lengthSqr() < 1.0E-4) {
			return true;
		}

		Vec3 look = Vec3.directionFromRotation(0, yBodyRot);
		return look.dot(to.normalize()) > Math.cos(Math.toRadians(degrees));
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Vec3 from = source.getSourcePosition();

		if (isGuarding() && from != null && !source.is(DamageTypeTags.BYPASSES_SHIELD) && inFront(from, 60)) {
			if (source.getWeaponItem() != null && source.getWeaponItem().is(ItemTags.AXES)) {
				shieldDown = 100;
				level.playSound(null, getX(), getY(), getZ(), ModEntities.GUARD_OPEN, SoundSource.HOSTILE, 1.2F, 1.0F);
			} else {
				level.playSound(null, getX(), getY(), getZ(), ModEntities.GUARD_BLOCK, SoundSource.HOSTILE, 1.0F, 0.95F + random.nextFloat() * 0.1F);
				return false;
			}
		}

		alertTicks = -1; // quem apanha não termina a pose
		return super.hurtServer(level, source, amount);
	}

	private void play(SoundEvent sound, float volume, float pitch) {
		level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return attackTicks >= 0 || alertTicks >= 0 ? null : ModEntities.GUARD_RATTLE;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.GUARD_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.GUARD_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return isDeadOrDying() ? 1.0F : 0.95F + random.nextFloat() * 0.1F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("home", BlockPos.CODEC, home);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		home = input.read("home", BlockPos.CODEC).orElse(BlockPos.ZERO);
	}

	/** Persegue devagar e golpeia quando chega perto. */
	private class SwordGoal extends Goal {
		SwordGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return getTarget() != null && getTarget().isAlive();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = getTarget();

			if (target == null || attackTicks >= 0 || alertTicks >= 0 || opened > 0) {
				return;
			}

			getLookControl().setLookAt(target, 30, 30);

			if (distanceTo(target) <= 3.6 && hasLineOfSight(target)) {
				getNavigation().stop();
				face(target);

				if (cooldown <= 0) {
					// a espada vem primeiro; nunca duas escudadas seguidas; quem se esconde atrás do escudo é empurrado
					bashing = !lastWasBash && (target.isBlocking() || random.nextFloat() < 0.6F);
					lastWasBash = bashing;
					attackTicks = 0;
				}
			} else if (tickCount % 10 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}
		}
	}

	/** Sem alvo, anda perto do seu posto. */
	private class GuardPostGoal extends Goal {
		GuardPostGoal() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return !home.equals(BlockPos.ZERO) && getTarget() == null && random.nextInt(100) == 0;
		}

		@Override
		public void start() {
			getNavigation().moveTo(home.getX() + random.nextInt(9) - 4 + 0.5, home.getY(),
					home.getZ() + random.nextInt(9) - 4 + 0.5, 0.8);
		}

		@Override
		public boolean canContinueToUse() {
			return !getNavigation().isDone() && getTarget() == null;
		}
	}
}
