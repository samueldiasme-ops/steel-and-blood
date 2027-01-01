package com.steelandblood.entity;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.world.BossAreas;
import com.steelandblood.world.Morning;

/**
 * Papa-Sonhos, o mob da Noite sem Fim. Atrai com a lua acesa, apaga a lua e some; volta rastejando pelas costas,
 * e só anda quando ninguém está olhando. De perto, rasga com as garras ou agarra e morde. Tem medo de tocha, mas o
 * medo passa. Um em cada 50 nasce dourado. Depois que amanhece, fica amigo.
 */
public class PapaSonhosEntity extends Monster {
	/** Cada garra: 3 corações e meio. */
	public static final float SCRATCH_DAMAGE = 7;
	/** A mordida: 7 corações. */
	public static final float BITE_DAMAGE = 14;
	/** Quanto é preciso bater nele para soltar quem foi agarrado. */
	public static final float BREAK_FREE = 10;
	/** Chance de nascer dourado: 2%. */
	public static final int GOLDEN_ONE_IN = 50;

	public static final float GOLDEN_APPLE_CHANCE = 0.2F;

	public static final int FLOAT = 0;
	public static final int GLIDE = 1;
	public static final int DARK = 2;
	public static final int SLASH = 3;
	public static final int COVER = 4;
	/** Rastejando depressa, porque ninguém está olhando. */
	public static final int STALK = 5;
	/** Flagrado: parado no meio do passo. */
	public static final int STARE = 6;
	public static final int DEVOUR = 7;
	/** Só no desenho. */
	public static final int DEATH = 8;
	public static final List<String> FILES = List.of("float", "glide", "dark", "slash", "cover", "stalk", "stare", "devour",
			"death");

	/** Depois de apagar a lua, o corpo some e só os olhos aparecem. */
	public static final int VANISH = 9;
	private static final int DARK_TICKS = 34;
	private static final int SLASH_TICKS = 40;
	private static final int CLAW_ONE = 19;
	private static final int CLAW_TWO = 29;
	private static final int DEVOUR_TICKS = 48;
	public static final int GRAB_TICK = 14;
	public static final int BITE_TICK = 30;
	private static final int FLEE_TICKS = 100;
	/** Depois de fugir da luz, ele passa um tempo sem ligar para ela. */
	private static final int BRAVE_TICKS = 200;
	private static final int STALK_LIMIT = 260;
	/** Encarado por tempo demais, ele perde a paciência e vem assim mesmo. */
	private static final int PATIENCE = 50;
	/** Do golpe final até a lua apagar no chão. */
	public static final int DEATH_TICKS = 98;
	/** Na morte: levanta de repente e grita; depois engole a si mesmo; a boca se fecha. */
	private static final int RISE = 40;
	private static final int SCREAM = 45;
	private static final int SWALLOW = 61;
	private static final int SNAP = 82;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(PapaSonhosEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> GOLDEN =
			SynchedEntityData.defineId(PapaSonhosEntity.class, EntityDataSerializers.BOOLEAN);

	private int ticks;
	private int cooldown = 40;
	private int flee;
	private int brave;
	private int stalkTicks;
	private int stared;
	/** Tempo rastejando sem ser visto e o mais perto que chegou: se travar no caminho, reaparece adiante. */
	private int unseen;
	private double closest;
	private boolean watched;
	private float holdDamage;
	private int holdLook;
	// cliente
	private int clientAnimStart;
	private int clientAnim;
	private int previousAnim;
	private float previousTime;

	public PapaSonhosEntity(EntityType<? extends PapaSonhosEntity> type, Level level) {
		super(type, level);
		xpReward = 20;
	}

	/** Parece que acabou; ele levanta de uma vez, grita para quem estiver perto e engole a si mesmo. */
	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		Vec3 look = Vec3.directionFromRotation(0, getYRot());
		Vec3 mouth = position().add(look.scale(2.0)).add(0, 3.6, 0);

		if (deathTime == 1) {
			ejectPassengers();
		}

		if (deathTime == 19) {
			level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 14, 0.9, 0.1, 0.9, 0.03);
		}

		if (deathTime == RISE - 1 && level.getNearestPlayer(this, 24) instanceof Player near) {
			face(near.position());
		}

		if (deathTime == SCREAM) {
			for (Player player : level.players()) {
				if (!player.isSpectator() && player.distanceTo(this) < 10) {
					player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 12, 0, false, false));
				}
			}
		}

		if (deathTime > SWALLOW && deathTime < SNAP) {
			for (int i = 0; i < 6; i++) {
				Vec3 from = position().add((random.nextDouble() - 0.5) * 4, random.nextDouble() * 4, (random.nextDouble() - 0.5) * 4);
				Vec3 pull = mouth.subtract(from).scale(0.12);
				level.sendParticles(ParticleTypes.SMOKE, from.x, from.y, from.z, 0, pull.x, pull.y, pull.z, 1);
			}
		}

		if (deathTime == SNAP) {
			// os sonhos engolidos escapam
			level.sendParticles(ParticleTypes.SQUID_INK, mouth.x, mouth.y, mouth.z, 24, 0.3, 0.3, 0.3, 0.12);
			level.sendParticles(ParticleTypes.END_ROD, mouth.x, mouth.y, mouth.z, 26, 0.3, 0.3, 0.3, 0.09);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
		}
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 120)
				.add(Attributes.MOVEMENT_SPEED, 0.24)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 32);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, FLOAT);
		builder.define(GOLDEN, false);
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

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
			SpawnGroupData group) {
		setGolden(random.nextInt(GOLDEN_ONE_IN) == 0);
		return super.finalizeSpawn(level, difficulty, reason, group);
	}

	public int anim() {
		return entityData.get(ANIM);
	}

	public float animTime(float partial) {
		return (level().isClientSide() ? tickCount - clientAnimStart : ticks) + partial;
	}

	/** Pose de onde ele veio, para uma animação emendar na outra. */
	public int previousAnim() {
		return previousAnim;
	}

	public float previousTime() {
		return previousTime;
	}

	public boolean isGolden() {
		return entityData.get(GOLDEN);
	}

	public void setGolden(boolean value) {
		entityData.set(GOLDEN, value);
	}

	/** Sumiu no escuro: só os olhos aparecem. */
	public boolean isVanished(float partial) {
		return anim() == DARK && animTime(partial) >= VANISH;
	}

	private void play(int anim) {
		if (anim() != anim) {
			entityData.set(ANIM, anim);
			ticks = 0;
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (level().isClientSide()) {
			if (isGolden() && random.nextInt(3) == 0 && !isVanished(0)) {
				level().addParticle(ParticleTypes.WAX_ON, getRandomX(0.8), getRandomY(), getRandomZ(0.8), 0, 0.3, 0);
			}

			return;
		}

		if (!isAlive() || !(level() instanceof ServerLevel level)) {
			return;
		}

		ticks++;
		cooldown = Math.max(0, cooldown - 1);
		brave = Math.max(0, brave - 1);

		// a área do chefe é só do chefe: ele não persegue ninguém lá dentro
		if (getTarget() != null && BossAreas.contains(level, getTarget().blockPosition())) {
			setTarget(null);
		}

		if (tickCount % 20 == 0 && !hasCustomName() && BossAreas.contains(level, blockPosition())) {
			discard();
			return;
		}

		if (Morning.isPeaceful(level)) {
			friendlyTick(level);
			return;
		}

		LivingEntity target = getTarget();

		switch (anim()) {
			case DARK -> darkTick(level, target);
			case STALK, STARE -> stalkTick(level, target);
			case SLASH -> slashTick(level, target);
			case DEVOUR -> devourTick(level, target);
			case COVER -> {
				getNavigation().stop();

				if (ticks >= 16) {
					flee = FLEE_TICKS;
					play(GLIDE);
				}
			}
			default -> roam(level, target);
		}
	}

	/** De manhã ele não ataca ninguém: chega perto, cantarola e solta corações. Se apanhar, só foge. */
	private void friendlyTick(ServerLevel level) {
		setTarget(null);

		if (flee > 0) {
			flee--;
			play(GLIDE);
			return;
		}

		Player friend = level.getNearestPlayer(this, 10);

		if (friend == null || friend.isSpectator()) {
			play(getNavigation().isDone() ? FLOAT : GLIDE);
			return;
		}

		double distance = distanceTo(friend);
		getLookControl().setLookAt(friend, 30, 30);

		if (distance > 4) {
			if (tickCount % 20 == 0) {
				getNavigation().moveTo(friend, 0.8);
			}
		} else {
			getNavigation().stop();

			if (random.nextInt(70) == 0) {
				level.sendParticles(ParticleTypes.HEART, getX(), getY() + 2.6, getZ(), 1, 0.3, 0.2, 0.3, 0);
			}
		}

		play(getNavigation().isDone() ? FLOAT : GLIDE);
	}

	@Override
	public void setTarget(LivingEntity target) {
		super.setTarget(level() instanceof ServerLevel level && Morning.isPeaceful(level) ? null : target);
	}

	private void roam(ServerLevel level, LivingEntity target) {
		Vec3 light = (tickCount % 5 == 0 || flee > 0) && brave == 0 ? lightNear(level) : null;

		if (flee > 0) {
			if (--flee == 0) {
				brave = BRAVE_TICKS;
			}

			if (getNavigation().isDone() || flee % 20 == 0) {
				Vec3 from = light != null ? light : target != null ? target.position() : position().add(getLookAngle());
				Vec3 away = position().subtract(from).multiply(1, 0, 1);
				away = away.lengthSqr() < 0.01 ? getLookAngle() : away.normalize();
				Vec3 goal = position().add(away.scale(12));
				getNavigation().moveTo(goal.x, goal.y, goal.z, 1.5);
			}

			play(GLIDE);
			return;
		}

		if (light != null) {
			scare(light);
			return;
		}

		if (target == null) {
			play(getNavigation().isDone() ? FLOAT : GLIDE);
			return;
		}

		double distance = distanceTo(target);
		getLookControl().setLookAt(target, 30, 30);

		// a lua acesa atrai; quando o jogador chega perto, ela apaga
		if (cooldown == 0 && distance < 12 && hasLineOfSight(target)) {
			getNavigation().stop();
			play(DARK);
			sound(ModEntities.PAPA_DARK, 1.2F, 1.0F);
			return;
		}

		if (distance > 7) {
			if (tickCount % 10 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}

			play(GLIDE);
		} else {
			getNavigation().stop();
			play(FLOAT);
		}
	}

	private void scare(Vec3 light) {
		getNavigation().stop();
		face(light);
		play(COVER);
		sound(ModEntities.PAPA_SCARED, 1.2F, 1.0F);
	}

	private void darkTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null) {
			face(target.position());
		}

		if (ticks < DARK_TICKS) {
			return;
		}

		if (target == null || !target.isAlive() || distanceTo(target) > 22) {
			cooldown = 60;
			play(FLOAT);
			return;
		}

		behind(level, target, 10);
		unseen = 0;
		closest = distanceTo(target);
		face(target.position());
		stalkTicks = 0;
		stared = 0;
		watched = false;
		play(STALK);
		sound(ModEntities.PAPA_BREATH, 1.0F, 1.0F);
		level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.6, getZ(), 14, 0.4, 0.9, 0.4, 0.02);
	}

	/** Reaparece longe, nas costas do jogador; se não couber ali, tenta dos lados e mais perto. */
	private void behind(ServerLevel level, LivingEntity target, double farthest) {
		for (double distance : new double[] { 10, 8, 6, 4, 2.5 }) {
			if (distance > farthest) {
				continue;
			}

			for (int turn : new int[] { 0, 30, -30, 60, -60, 95, -95 }) {
				Vec3 back = Vec3.directionFromRotation(0, target.getYRot() + 180 + turn).scale(distance);

				for (int dy : new int[] { 0, 1, -1, 2, -2, 3, -3 }) {
					Vec3 at = target.position().add(back.x, dy, back.z);
					BlockPos ground = BlockPos.containing(at.x, at.y - 0.1, at.z);

					if (level.getBlockState(ground).isSolid() && !BossAreas.contains(level, ground.above())
							&& level.noCollision(this, getDimensions(getPose()).makeBoundingBox(at))) {
						teleportTo(at.x, at.y, at.z);
						return;
					}
				}
			}
		}
	}

	/** Alguém olhando para ele, sem parede no meio. */
	private boolean isWatched(ServerLevel level) {
		for (Player player : level.players()) {
			if (player.isSpectator() || distanceTo(player) > 30) {
				continue;
			}

			Vec3 to = position().add(0, 2.2, 0).subtract(player.getEyePosition());

			if (player.getViewVector(1).dot(to.normalize()) > 0.62 && player.hasLineOfSight(this)) {
				return true;
			}
		}

		return false;
	}

	/** A caça: rasteja quando ninguém olha e congela quando é visto. */
	private void stalkTick(ServerLevel level, LivingEntity target) {
		if (target == null || !target.isAlive() || distanceTo(target) > 30 || ++stalkTicks > STALK_LIMIT) {
			getNavigation().stop();
			cooldown = 80;
			play(FLOAT);
			return;
		}

		Vec3 light = tickCount % 5 == 0 && brave == 0 ? lightNear(level) : null;

		if (light != null) {
			scare(light);
			return;
		}

		double distance = distanceTo(target);
		boolean seen = isWatched(level);

		if (distance <= 3.3 && hasLineOfSight(target)) {
			getNavigation().stop();
			face(target.position());

			// pelas costas ele quase sempre agarra; de frente, usa as garras
			if (!target.isPassenger() && random.nextFloat() < (seen ? 0.35F : 0.8F)) {
				play(DEVOUR);
				sound(ModEntities.PAPA_OPEN, 1.2F, 1.0F);
			} else {
				play(SLASH);
			}

			return;
		}

		if (seen) {
			stared++;
		}

		if (seen && stared < PATIENCE) {
			getNavigation().stop();
			setDeltaMovement(0, getDeltaMovement().y, 0);

			if (!watched) {
				sound(ModEntities.PAPA_FREEZE, 1.0F, 1.0F);
			} else if (stared % 34 == 20) {
				sound(ModEntities.PAPA_BREATH, 0.9F, 1.0F);
			}

			watched = true;
			play(STARE);
			return;
		}

		watched = false;
		play(STALK);
		getLookControl().setLookAt(target, 60, 30);

		if (tickCount % 5 == 0 || getNavigation().isDone()) {
			getNavigation().moveTo(target, 2.0);
		}

		if (distance < closest - 0.8) {
			closest = distance;
			unseen = 0;
		} else if (++unseen > 24) {
			// árvore ou pedra no caminho: some na sombra e surge mais perto
			unseen = 0;
			level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.6, getZ(), 14, 0.4, 0.9, 0.4, 0.02);
			behind(level, target, Math.max(2.5, distance - 1.5));
			face(target.position());
			closest = distanceTo(target);
			sound(ModEntities.PAPA_BREATH, 0.9F, 1.0F);
		}

		if (ticks % 6 == 1) {
			sound(ModEntities.PAPA_CRAWL, 0.9F, 0.9F + random.nextFloat() * 0.2F);
		}
	}

	private boolean isAhead(LivingEntity target, double degrees) {
		Vec3 to = target.position().subtract(position()).multiply(1, 0, 1);
		return to.lengthSqr() < 0.01 || Vec3.directionFromRotation(0, yBodyRot).dot(to.normalize()) > Math.cos(Math.toRadians(degrees));
	}

	private void slashTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null && ticks < CLAW_TWO - 3) {
			face(target.position());
		}

		if (ticks == 4) {
			sound(ModEntities.PAPA_APPEAR, 1.2F, 1.05F);
		}

		// avança junto com cada garra
		if (target != null && ticks > 14 && ticks < CLAW_TWO && distanceTo(target) > 2.3) {
			Vec3 step = target.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.3);
			setDeltaMovement(step.x, getDeltaMovement().y, step.z);
		}

		if (ticks == CLAW_ONE - 4 || ticks == CLAW_TWO - 4) {
			sound(ModEntities.PAPA_SCRATCH, 1.0F, ticks < CLAW_ONE ? 1.0F : 0.92F);
		}

		if (ticks == CLAW_ONE || ticks == CLAW_TWO) {
			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.9),
					other -> other == target || other instanceof Player player && !player.isCreative() && !player.isSpectator())) {
				if (distanceTo(victim) <= 3.9 && isAhead(victim, 80)) {
					// a segunda garra vem logo depois: sem isto, o jogador ainda estaria protegido da primeira
					victim.setInvulnerableTime(0);
					victim.hurtServer(level, damageSources().mobAttack(this), SCRATCH_DAMAGE);
				}
			}
		}

		if (ticks >= SLASH_TICKS) {
			cooldown = 60;
			play(FLOAT);
		}
	}

	/** Abre a máscara, agarra, segura na frente da boca e morde. Quem bater forte nele se solta. */
	private void devourTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null && ticks < GRAB_TICK) {
			face(target.position());
		}

		if (ticks == 5) {
			sound(ModEntities.PAPA_APPEAR, 1.4F, 1.0F);
		}

		if (ticks == GRAB_TICK - 2 && target != null) {
			sound(ModEntities.PAPA_GRAB, 1.2F, 1.0F);
			Vec3 step = target.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.45);
			setDeltaMovement(step.x, getDeltaMovement().y, step.z);
		}

		if (ticks == GRAB_TICK && target != null && !target.isPassenger() && distanceTo(target) <= 3.8 && isAhead(target, 60)
				&& !(target instanceof Player player && player.isCreative())) {
			holdDamage = 0;
			target.startRiding(this, true, false);
			holdLook = target instanceof Player ? 4 : 0;

			if (target instanceof Player player) {
				player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.sab.papa_grab"));
			}
		}

		// quem é agarrado é obrigado a olhar para dentro da boca
		if (holdLook > 0 && --holdLook >= 0 && getFirstPassenger() instanceof net.minecraft.server.level.ServerPlayer held) {
			held.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
					position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.9)).add(0, 4.0, 0));
		}

		if (ticks > GRAB_TICK && ticks < BITE_TICK && ticks % 5 == 0 && isVehicle()) {
			Vec3 mouth = position().add(Vec3.directionFromRotation(0, getYRot()).scale(1.8)).add(0, 3, 0);
			level.sendParticles(ParticleTypes.SOUL, mouth.x, mouth.y, mouth.z, 3, 0.3, 0.3, 0.3, 0.02);
		}

		if (ticks == BITE_TICK) {
			for (var held : List.copyOf(getPassengers())) {
				if (held instanceof LivingEntity victim) {
					victim.setInvulnerableTime(0);
					victim.hurtServer(level, damageSources().mobAttack(this), BITE_DAMAGE);
					victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
					Vec3 mouth = victim.position().add(0, 1, 0);
					level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, mouth.x, mouth.y, mouth.z, 10, 0.3, 0.3, 0.3, 0.1);
				}
			}

			sound(ModEntities.PAPA_BITE, 1.4F, 1.0F);
		}

		if (ticks == BITE_TICK + 4) {
			letGo();
		}

		if (ticks >= DEVOUR_TICKS) {
			letGo();
			cooldown = 70;
			play(FLOAT);
		}
	}

	/** Solta quem estiver preso, jogando para a frente. */
	private void letGo() {
		Vec3 look = Vec3.directionFromRotation(0, getYRot());

		for (var held : List.copyOf(getPassengers())) {
			held.stopRiding();
			held.setDeltaMovement(look.x * 0.75, 0.3, look.z * 0.75);
			held.syncVelocity = true;
		}
	}

	@Override
	protected boolean canAddPassenger(net.minecraft.world.entity.Entity passenger) {
		return anim() == DEVOUR && getPassengers().isEmpty();
	}

	/** Quem foi agarrado fica nas mãos dele, na altura da boca. */
	@Override
	protected void positionRider(net.minecraft.world.entity.Entity passenger, MoveFunction move) {
		float time = animTime(0) - GRAB_TICK;
		float up = Math.clamp(time / 5, 0.0F, 1.0F);
		Vec3 look = Vec3.directionFromRotation(0, getYRot());
		move.accept(passenger, getX() + look.x * 2.3, getY() + 2.1 * up, getZ() + look.z * 2.3);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		Vec3 look = Vec3.directionFromRotation(0, getYRot());
		Vec3 front = position().add(look.scale(2.0)).add(0, 0.3, 0);
		return level().noCollision(passenger, passenger.getDimensions(passenger.getPose()).makeBoundingBox(front)) ? front
				: position().add(0, 0.1, 0);
	}

	/** Quem está preso não dirige o monstro. */
	@Override
	public LivingEntity getControllingPassenger() {
		return null;
	}

	private static boolean isLight(ItemStack stack) {
		return stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH) || stack.is(Items.COPPER_TORCH)
				|| stack.is(Items.LANTERN) || stack.is(Items.SOUL_LANTERN);
	}

	/** Tochas e fogueiras. As lanternas penduradas pelo bosque são do lugar dele, e não o assustam. */
	private static boolean isLight(BlockState state) {
		return state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH) || state.is(Blocks.SOUL_TORCH)
				|| state.is(Blocks.SOUL_WALL_TORCH) || state.is(Blocks.COPPER_TORCH) || state.is(Blocks.COPPER_WALL_TORCH)
				|| state.is(Blocks.CAMPFIRE);
	}

	/** Tocha acesa por perto, no chão ou na mão de alguém. */
	private Vec3 lightNear(ServerLevel level) {
		for (Player player : level.players()) {
			if (!player.isSpectator() && distanceTo(player) < 6
					&& (isLight(player.getMainHandItem()) || isLight(player.getOffhandItem()))) {
				return player.position();
			}
		}

		for (BlockPos pos : BlockPos.betweenClosed(blockPosition().offset(-5, -2, -5), blockPosition().offset(5, 4, 5))) {
			if (isLight(level.getBlockState(pos))) {
				return Vec3.atCenterOf(pos);
			}
		}

		return null;
	}

	private void face(Vec3 point) {
		float yaw = (float) (Mth.atan2(point.z - getZ(), point.x - getX()) * Mth.RAD_TO_DEG) - 90;
		setYRot(yaw);
		setYBodyRot(yaw);
		setYHeadRot(yaw);
	}

	private void sound(SoundEvent event, float volume, float pitch) {
		level().playSound(null, getX(), getY() + 1.6, getZ(), event, SoundSource.HOSTILE, volume, isGolden() ? pitch * 1.25F : pitch);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isVanished(0) && source.getEntity() != null) {
			return false; // no escuro não há o que acertar
		}

		boolean hurt = super.hurtServer(level, source, amount);

		if (hurt && anim() == DEVOUR && isVehicle()) {
			holdDamage += amount;

			if (holdDamage >= BREAK_FREE) {
				letGo();
			}
		}

		if (hurt && isAlive() && Morning.isPeaceful(level) && source.getEntity() != null) {
			flee = FLEE_TICKS;
			Vec3 away = position().subtract(source.getEntity().position()).multiply(1, 0, 1).normalize().scale(12);
			getNavigation().moveTo(getX() + away.x, getY(), getZ() + away.z, 1.5);
			sound(ModEntities.PAPA_SCARED, 1.2F, 1.0F);
		}

		return hurt;
	}

	/** O dourado, além das lágrimas, tem 20% de chance de soltar uma maçã dourada. */
	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
		super.dropCustomDeathLoot(level, source, byPlayer);

		if (isGolden()) {
			spawnAtLocation(level, new ItemStack(com.steelandblood.item.ModItems.NIGHTMARE_THREAD, 2)); // com o da tabela, 3
		}

		if (isGolden() && random.nextFloat() < GOLDEN_APPLE_CHANCE) {
			spawnAtLocation(level, new ItemStack(Items.GOLDEN_APPLE));
		}
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false; // ele flutua
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == FLOAT || anim() == GLIDE ? ModEntities.PAPA_LULLABY : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 180;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.PAPA_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.PAPA_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return isDeadOrDying() ? 1 : isGolden() ? 1.25F : 0.95F + random.nextFloat() * 0.1F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("Golden", isGolden());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setGolden(input.getBooleanOr("Golden", false));
	}
}
