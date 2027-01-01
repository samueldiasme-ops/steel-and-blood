package com.steelandblood.entity;

import java.util.ArrayDeque;
import java.util.Deque;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.world.BossAreas;
import com.steelandblood.world.DesertSun;

/**
 * Lagarto da Lupa: a gola é uma lente. De longe junta o sol num risco que corre atrás do alvo; na sombra o raio apaga
 * e ele fica sem defesa. De perto gira e bate com a cauda, que é o cabo da lupa. Sem sol, dorme.
 */
public class LensLizardEntity extends AnimatedMob implements Enemy {
	public static final float BEAM_DAMAGE = 2;
	public static final float SWING_DAMAGE = 6;
	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int NOTICE = 2;
	public static final int RAISE = 3;
	public static final int BURN = 4;
	public static final int LOWER = 5;
	public static final int SHADE = 6;
	public static final int SWING = 7;
	public static final int SLEEP = 8;
	public static final int DEATH = 9;
	public static final List<String> FILES =
			List.of("idle", "walk", "notice", "raise", "burn", "lower", "shade", "swing", "sleep", "death");
	/** A lente acende neste tique do gesto de erguer. */
	public static final int LIT = 15;
	/** Centro da lente erguida: altura e distância à frente. */
	public static final double LENS_HEIGHT = 1.78;
	public static final double LENS_AHEAD = 0.27;
	private static final int RAISE_TICKS = 18;
	private static final int BURN_TICKS = 90;
	private static final int SWING_HIT = 10;
	/** Um pouco mais rápido que andar, mais lento que correr. */
	private static final double CHASE = 0.23;
	private static final double BEAM_RADIUS = 0.95;
	public static final int FLIPPED = 41;
	public static final int SHATTERED = 62;
	public static final int DEATH_TICKS = 80;

	private static final ResourceKey<DamageType> SUNBEAM =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("raio_de_sol"));
	private static final EntityDataAccessor<Vector3fc> MARK =
			SynchedEntityData.defineId(LensLizardEntity.class, EntityDataSerializers.VECTOR3);

	/** Um pedaço de areia queimada, só para o desenho. */
	public record Scorch(Vec3 at, int tick) {
	}

	private final Deque<Scorch> trail = new ArrayDeque<>();
	private Vec3 shownMark;
	private Vec3 lastMark;
	private int cooldown = 30;
	private int swingPause;
	private int unseen = 200;
	private int shaded;
	private int burnt;
	private int awake;
	private Vec3 spot = Vec3.ZERO;
	private Vec3 wander;

	public LensLizardEntity(EntityType<? extends LensLizardEntity> type, Level level) {
		super(type, level);
		xpReward = 10;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 50)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.ARMOR, 2)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 22);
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

	/** O raio está aceso agora? */
	public boolean isLit() {
		return isAlive() && (animId() == BURN || animId() == RAISE && animTime(0) >= LIT);
	}

	/** Onde a luz bate, sem trancos entre um tique e outro. */
	public Vec3 mark(float partial) {
		Vec3 now = new Vec3(entityData.get(MARK));
		return shownMark == null || lastMark == null ? now : lastMark.lerp(shownMark, partial);
	}

	/** Marcas queimadas na areia, da mais velha para a mais nova. */
	public Deque<Scorch> trail() {
		return trail;
	}

	public Vec3 lens() {
		return ahead(LENS_AHEAD, 0).add(0, LENS_HEIGHT, 0);
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (!level().isClientSide()) {
			return;
		}

		while (!trail.isEmpty() && tickCount - trail.peekFirst().tick() > 50) {
			trail.removeFirst();
		}

		if (!isLit()) {
			shownMark = null;
			lastMark = null;
			return;
		}

		Vec3 now = new Vec3(entityData.get(MARK));
		lastMark = shownMark == null ? now : shownMark;
		shownMark = lastMark.lerp(now, 0.6);

		// só a areia fica marcada; numa parede a luz não deixa rastro
		BlockPos under = BlockPos.containing(shownMark.x, shownMark.y - 0.1, shownMark.z);
		boolean lying = !level().getBlockState(under).isAir() && level().getBlockState(under.above()).getCollisionShape(level(), under.above()).isEmpty();

		if (lying && (trail.isEmpty() || trail.peekLast().at().distanceTo(shownMark) > 0.32)) {
			trail.addLast(new Scorch(shownMark, tickCount));
		}

		level().addParticle(ParticleTypes.SMOKE, shownMark.x, shownMark.y + 0.2, shownMark.z, 0, 0.05, 0);

		for (int i = 0; i < 2; i++) {
			level().addParticle(ParticleTypes.FLAME, shownMark.x + random.nextGaussian() * 0.25, shownMark.y + 0.1,
					shownMark.z + random.nextGaussian() * 0.25, random.nextGaussian() * 0.02, 0.04 + random.nextDouble() * 0.05,
					random.nextGaussian() * 0.02);
		}
	}

	// ---------- sol e sombra

	/** O sol bate neste ponto? Nas Areias Vazias é sempre meio-dia enquanto o Castelo está de pé. */
	private static boolean sunOn(ServerLevel level, BlockPos pos) {
		return level.canSeeSky(pos) && !level.isRainingAt(pos) && (DesertSun.isNoon(level, pos) || !level.isDarkOutside());
	}

	private static boolean sunOn(ServerLevel level, Vec3 at) {
		return sunOn(level, BlockPos.containing(at));
	}

	/** É noite por aqui? */
	private boolean isNight(ServerLevel level) {
		return level.isDarkOutside() && !DesertSun.isNoon(level, blockPosition());
	}

	// ---------- um tique por vez

	public void play(int anim) {
		if (animId() != anim) {
			start(anim);
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		animTicks++;
		cooldown = Math.max(0, cooldown - 1);
		swingPause = Math.max(0, swingPause - 1);
		awake = Math.max(0, awake - 1);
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
			case NOTICE -> {
				stand(target);
				finish(26, 6, IDLE);
			}
			case RAISE -> raiseTick(level, target);
			case BURN -> burnTick(level, target);
			case LOWER -> {
				stand(target);
				finish(10, 50, IDLE);
			}
			case SHADE -> {
				stand(null);
				finish(38, 40, IDLE);
			}
			case SWING -> swingTick(level, target);
			case SLEEP -> sleepTick(level);
			default -> roam(level, target);
		}
	}

	private void stand(LivingEntity target) {
		getNavigation().stop();

		if (target != null) {
			face(target.position(), 12);
		}
	}

	private void finish(int length, int pause, int next) {
		if (animTicks >= length) {
			cooldown = Math.max(cooldown, pause);
			start(next);
		}
	}

	private void roam(ServerLevel level, LivingEntity target) {
		if (animId() == WALK && animTicks % 4 == 0) {
			sound(ModEntities.LIZARD_STEP, 0.4F, 0.9F + random.nextFloat() * 0.2F);
		}

		if (awake == 0 && isNight(level)) {
			getNavigation().stop();
			setTarget(null);
			start(SLEEP);
			return;
		}

		if (target == null) {
			unseen++;

			if (wander == null || tickCount % 100 == 0) {
				wander = random.nextInt(3) == 0 ? position()
						: position().add(random.nextDouble() * 14 - 7, 0, random.nextDouble() * 14 - 7);
				getNavigation().moveTo(wander.x, wander.y, wander.z, 0.6);
			}

			play(getNavigation().isDone() ? IDLE : WALK);
			return;
		}

		double distance = distanceTo(target);

		if (unseen > 160 && distance > 3.5) {
			// viu alguém depois de um tempo sozinho: abre a gola e chia
			unseen = 0;
			start(NOTICE);
			sound(ModEntities.LIZARD_NOTICE, 1.4F, 1.0F);
			return;
		}

		unseen = 0;

		if (swingPause == 0 && distance < 2.9) {
			swing();
			return;
		}

		if (cooldown == 0 && distance > 3.6 && distance < 15 && hasLineOfSight(target) && sunOn(level, lens())
				&& sunOn(level, target.getEyePosition())) {
			raise();
			return;
		}

		if (distance > 2.2) {
			if (tickCount % 6 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(target, 1.0);
			}

			play(WALK);
		} else {
			stand(target);
			play(IDLE);
		}
	}

	// ---------- raio de sol

	/** Ergue a lente e procura o sol. */
	public void raise() {
		burnt = 0;
		shaded = 0;
		getNavigation().stop();
		start(RAISE);
		sound(ModEntities.LIZARD_RAISE, 1.5F, 1.0F);
	}

	private void raiseTick(ServerLevel level, LivingEntity target) {
		stand(target);

		if (animTicks == LIT - 1) {
			spot = ground(level, ahead(2.6, 0), getY());
			aim(level);
		}

		if (animTicks >= LIT) {
			beamTick(level, target);
		}

		if (animId() == RAISE && animTicks >= RAISE_TICKS) {
			start(BURN);
		}
	}

	private void burnTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null) {
			face(target.position(), 5);
		}

		if (animTicks >= BURN_TICKS || target == null || distanceTo(target) > 19) {
			start(LOWER);
			return;
		}

		beamTick(level, target);
	}

	/** A luz corre pela areia atrás do alvo e queima quem estiver em cima dela. */
	private void beamTick(ServerLevel level, LivingEntity target) {
		if (burnt % 20 == 0) {
			soundAt(spot, ModEntities.LIZARD_BEAM, 1.1F, 1.0F);
		}

		burnt++;

		if (target != null) {
			shaded = sunOn(level, target.getEyePosition()) ? 0 : shaded + 1;
		}

		if (shaded > 5 || !sunOn(level, lens())) {
			fizzle(level);
			return;
		}

		if (target != null) {
			Vec3 way = target.position().subtract(spot).multiply(1, 0, 1);
			double far = way.length();
			Vec3 next = far < CHASE ? target.position() : spot.add(way.scale(CHASE / far));
			spot = ground(level, next, target.getY());
		}

		boolean free = aim(level);

		if (burnt % 10 != 0 || !free) {
			return;
		}

		for (ServerPlayer player : level.players()) {
			Vec3 offset = player.position().subtract(spot);

			if (player.isAlive() && !player.isSpectator() && offset.horizontalDistance() <= BEAM_RADIUS && offset.y > -1.2 && offset.y < 2.4
					&& damage(level, player, SUNBEAM, BEAM_DAMAGE)) {
				player.igniteForTicks(25);
			}
		}
	}

	/** Mostra onde a luz bate; uma parede no meio do caminho segura o raio. */
	private boolean aim(ServerLevel level) {
		Vec3 from = lens();
		Vec3 to = spot.add(0, 0.15, 0);
		BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		boolean free = hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(to) < 0.9;
		entityData.set(MARK, (free ? spot : hit.getLocation()).toVector3f());
		return free;
	}

	/** O chão mais perto da altura do alvo. */
	private static Vec3 ground(ServerLevel level, Vec3 at, double near) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int x = (int) Math.floor(at.x);
		int z = (int) Math.floor(at.z);

		for (int y = (int) Math.floor(near) + 2; y > near - 6; y--) {
			pos.set(x, y - 1, z);
			var shape = level.getBlockState(pos).getCollisionShape(level, pos);

			if (!shape.isEmpty()) {
				return new Vec3(at.x, y - 1 + shape.max(net.minecraft.core.Direction.Axis.Y), at.z);
			}
		}

		return new Vec3(at.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), at.z);
	}

	/** Perdeu o sol: o raio falha e ele fica olhando para a lente, sem entender. */
	private void fizzle(ServerLevel level) {
		start(SHADE);
		sound(ModEntities.LIZARD_FIZZLE, 1.4F, 1.0F);
		Vec3 lens = lens();
		level.sendParticles(ParticleTypes.SMOKE, lens.x, lens.y, lens.z, 16, 0.4, 0.3, 0.4, 0.02);
	}

	// ---------- cabo da lupa

	/** Gira e acerta com a cauda quem estiver na frente. */
	public void swing() {
		getNavigation().stop();
		start(SWING);
		sound(ModEntities.LIZARD_SWING, 1.4F, 1.0F);
	}

	private void swingTick(ServerLevel level, LivingEntity target) {
		getNavigation().stop();

		if (target != null && animTicks < 5) {
			face(target.position(), 25);
		}

		if (animTicks == SWING_HIT) {
			Vec3 tip = ahead(2, 0);
			debris(level, tip.add(0, -0.2, 0), level.getBlockState(BlockPos.containing(tip).below()), 18, 0.5);
			Vec3 look = ahead(1, 0).subtract(position());

			for (ServerPlayer player : level.players()) {
				Vec3 offset = player.position().subtract(position());

				if (player.isAlive() && !player.isSpectator() && offset.horizontalDistance() < 3.5 && Math.abs(offset.y) < 2
						&& offset.multiply(1, 0, 1).normalize().dot(look) > 0.1
						&& player.hurtServer(level, damageSources().mobAttack(this), SWING_DAMAGE)) {
					launch(player, 0.95, 0.42);
				}
			}
		}

		if (animTicks >= 21) {
			swingPause = 45;
			start(IDLE);
		}
	}

	// ---------- sono

	private void sleepTick(ServerLevel level) {
		getNavigation().stop();
		setTarget(null);

		if (animTicks % 80 == 2) {
			sound(ModEntities.LIZARD_SNORE, 0.9F, 1.0F);
		}

		if (!isNight(level)) {
			start(IDLE);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean hurt = super.hurtServer(level, source, amount);

		if (hurt && isAlive() && animId() == SLEEP) {
			// acordado na marra: à noite só sobra o cabo da lupa
			awake = 400;
			unseen = 0;
			start(IDLE);

			if (source.getEntity() instanceof LivingEntity attacker) {
				setTarget(attacker);
			}
		}

		return hurt;
	}

	// ---------- morte

	/** A lente racha, o sol cai nele mesmo, ele pega fogo, vira de barriga para cima, e a lupa se parte. */
	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		setDeltaMovement(0, getDeltaMovement().y, 0);

		if (deathTime == 6 || deathTime == 15) {
			Vec3 lens = lens();
			level.sendParticles(ParticleTypes.CRIT, lens.x, lens.y, lens.z, 12, 0.35, 0.3, 0.35, 0.2);
			debris(level, lens.add(0, -0.3, 0), Tumble.dust("light_blue_stained_glass"), 8, 0.3);
		}

		if (deathTime > 20 && deathTime < FLIPPED) {
			level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 1, getZ(), 5, 0.45, 0.25, 0.45, 0.03);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.3, getZ(), 2, 0.3, 0.2, 0.3, 0.02);
		}

		if (deathTime == FLIPPED + 9) {
			debris(level, position().add(0, -0.2, 0), level.getBlockState(blockPosition().below()), 30, 0.7);
		}

		if (deathTime > FLIPPED && deathTime < 76 && deathTime % 4 == 0) {
			level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.8, getZ(), 4, 0.4, 0.1, 0.4, 0.02);
		}

		if (deathTime == SHATTERED) {
			debris(level, ahead(0.6, 1.4), Tumble.dust("light_blue_stained_glass"), 30, 0.35);
		}

		if (deathTime > 70 && deathTime < 78) {
			level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 4, 0.6, 0.1, 0.6, 0.02);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return animId() == IDLE || animId() == WALK ? ModEntities.LIZARD_IDLE : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 160;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.LIZARD_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.LIZARD_DEATH;
	}
}
