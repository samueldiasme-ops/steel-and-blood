package com.steelandblood.entity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.MirrorLake;

/**
 * A Bailarina de Gelo, primeiro chefe dos Picos. Três fases: a dança (risco, pião e salto), o dueto com o próprio
 * reflexo e o holofote no escuro. Ela anda por caminhos combinados com o cliente, para o desenho e o golpe estarem
 * sempre no mesmo lugar. Danos em pontos de vida (2 pontos = 1 coração).
 */
public class BallerinaEntity extends AnimatedMob implements FilmedBoss {
	public static final float HEALTH = 900;
	public static final float GLIDE_DAMAGE = 10 * FilmedBoss.FORCE;
	public static final float SPIKE_DAMAGE = 8 * FilmedBoss.FORCE;
	public static final float LUNGE_DAMAGE = 12 * FilmedBoss.FORCE;
	public static final float SHARD_DAMAGE = 9 * FilmedBoss.FORCE;
	/** O golpe mais forte dela: 11 corações. */
	public static final float LEAP_DAMAGE = 22;
	public static final float WAVE_DAMAGE = 9 * FilmedBoss.FORCE;
	public static final float SWEEP_DAMAGE = 11 * FilmedBoss.FORCE;
	public static final float TRICK_DAMAGE = 8 * FilmedBoss.FORCE;
	public static final float COLD_DAMAGE = 3;
	/** Blocos por tick deslizando no gelo, em cada fase. */
	private static final float[] SPEED = { 1.35F, 1.4F, 1.5F };
	/** Raio do lago e até onde ela vai. */
	public static final double ICE = 23.3;
	private static final double RIM = 20.5;
	public static final double FIGHT_RANGE = 27;
	public static final double LIGHT_RADIUS = 3.9;
	private static final int COLD_GRACE = 40;
	private static final int WAVE_TICKS = 20;
	public static final int FIRST_XP = 24000;
	public static final int NEXT_XP = 1000;
	static final ResourceKey<DamageType> ATTACK = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("bailarina"));
	static final ResourceKey<DamageType> COLD = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("frio"));

	private static final EntityDataAccessor<BlockPos> ANCHOR = define(EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<Integer> PHASE = define(EntityDataSerializers.INT);
	/** Esta é a falsa, o reflexo que saiu do gelo. */
	private static final EntityDataAccessor<Boolean> TWIN = define(EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DARK = define(EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Vector3fc> FROM = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Vector3fc> MIDDLE = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Vector3fc> TO = define(EntityDataSerializers.VECTOR3);
	/** Ticks até o meio e até o fim do caminho. */
	private static final EntityDataAccessor<Float> MIDDLE_AT = define(EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> END_AT = define(EntityDataSerializers.FLOAT);
	/** Onde a falha do pião começa (graus) e para que lado ela roda. */
	private static final EntityDataAccessor<Float> GAP_FROM = define(EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> GAP_LEFT = define(EntityDataSerializers.BOOLEAN);
	/** Meio da onda de gelo e quantas já saíram (para o cliente perceber uma nova no mesmo lugar). */
	private static final EntityDataAccessor<Vector3fc> WAVE_AT = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Integer> WAVES = define(EntityDataSerializers.INT);
	private static final EntityDataAccessor<Vector3fc> LIGHT = define(EntityDataSerializers.VECTOR3);

	private static <T> EntityDataAccessor<T> define(net.minecraft.network.syncher.EntityDataSerializer<T> serializer) {
		return SynchedEntityData.defineId(BallerinaEntity.class, serializer);
	}

	/** Um passo da coreografia: começa quando o anterior acaba. */
	private interface Step {
		void begin(ServerLevel level, ServerPlayer target);
	}

	private final Deque<Step> plan = new ArrayDeque<>();
	private final Set<UUID> hit = new HashSet<>();
	private final Set<UUID> waved = new HashSet<>();
	private BallerinaEntity twin;
	private BallerinaEntity owner;
	private int participants = 1;
	private int alone;
	private int cooldown = 20;
	private int waveAge = 1000;
	private int lastGroan = -100;
	private int crossings;
	private boolean struck;
	private boolean introduced;
	private boolean seen;
	private boolean dropped;
	private boolean taught;
	private final List<Integer> bag = new ArrayList<>();
	private int last = -1;
	private Vec3 goal = Vec3.ZERO;
	private Vec3 lightGoal = Vec3.ZERO;
	private BlockPos lamp;
	/** Só para os testes: não escolhe ataques sozinha. */
	private boolean passive;

	// só no cliente
	private int wavedAt = -1000;

	public BallerinaEntity(EntityType<? extends BallerinaEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		setNoGravity(true);
		noPhysics = true;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, HEALTH)
				.add(Attributes.MOVEMENT_SPEED, 0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.FOLLOW_RANGE, 64);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANCHOR, BlockPos.ZERO);
		builder.define(PHASE, 1);
		builder.define(TWIN, false);
		builder.define(DARK, false);
		builder.define(FROM, new Vector3f());
		builder.define(MIDDLE, new Vector3f());
		builder.define(TO, new Vector3f());
		builder.define(MIDDLE_AT, 0F);
		builder.define(END_AT, 1F);
		builder.define(GAP_FROM, 0F);
		builder.define(GAP_LEFT, false);
		builder.define(WAVE_AT, new Vector3f());
		builder.define(WAVES, 0);
		builder.define(LIGHT, new Vector3f());
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (WAVES.equals(key) && level().isClientSide() && tickCount > 0) {
			wavedAt = tickCount;
		}
	}

	// ---------- estado visível

	public BallerinaAnim anim() {
		return BallerinaAnim.values()[animId()];
	}

	public BlockPos anchor() {
		return entityData.get(ANCHOR);
	}

	public void setAnchor(BlockPos pos) {
		entityData.set(ANCHOR, pos);
	}

	/** Meio do lago, em cima do gelo. */
	public Vec3 home() {
		return Vec3.atBottomCenterOf(anchor());
	}

	public int phase() {
		return entityData.get(PHASE);
	}

	public boolean isTwin() {
		return entityData.get(TWIN);
	}

	public boolean isDark() {
		return entityData.get(DARK);
	}

	public Vec3 light() {
		return new Vec3(entityData.get(LIGHT));
	}

	public boolean isIntroduced() {
		return introduced;
	}

	public void setPassive(boolean value) {
		passive = value;
		plan.clear();
	}

	public BallerinaEntity twin() {
		return twin != null && !twin.isRemoved() ? twin : null;
	}

	private Vec3 get(EntityDataAccessor<Vector3fc> key) {
		return new Vec3(entityData.get(key));
	}

	/** Onde ela está neste instante da animação; servidor e cliente fazem a mesma conta. */
	public Vec3 pathAt(float time) {
		BallerinaAnim anim = anim();
		Vec3 from = get(FROM), to = get(TO);

		if (anim.isGliding()) {
			float middle = entityData.get(MIDDLE_AT);
			float end = Math.max(1, entityData.get(END_AT));

			if (middle <= 0) {
				return from.lerp(to, Math.clamp(time / end, 0, 1));
			}

			return time < middle ? from.lerp(get(MIDDLE), Math.max(0, time / middle))
					: get(MIDDLE).lerp(to, Math.clamp((time - middle) / Math.max(1, end - middle), 0, 1));
		}

		float r = switch (anim) {
			case LUNGE -> (time - BallerinaAnim.DASH_FROM) / (BallerinaAnim.DASH_TO - BallerinaAnim.DASH_FROM);
			case LEAP -> (time - BallerinaAnim.LEAP_UP) / (BallerinaAnim.LEAP_DOWN - BallerinaAnim.LEAP_UP);
			case DEATH -> time / 24;
			default -> 1;
		};
		r = Math.clamp(r, 0, 1);
		return from.lerp(to, anim == BallerinaAnim.LEAP ? r : r * r * (3 - 2 * r));
	}

	public Vec3 landing() {
		return get(TO);
	}

	/** Meio da falha quando sai a rodada de lascas de número "pulse", em graus (0 = sul, 90 = leste). */
	public float gapAt(int pulse) {
		return gapNow(BallerinaAnim.PULSE_FIRST + BallerinaAnim.PULSE_EVERY * pulse);
	}

	public float gapNow(float time) {
		float moved = (time - BallerinaAnim.PULSE_FIRST) * BallerinaAnim.GAP_SPEED;
		return entityData.get(GAP_FROM) + (entityData.get(GAP_LEFT) ? -moved : moved);
	}

	public Vec3 waveAt() {
		return get(WAVE_AT);
	}

	/** Cliente: ticks desde que a onda saiu. */
	public float sinceWave(float partial) {
		return tickCount - wavedAt + partial;
	}

	public static float waveRadius(float ticks) {
		return 1.2F + ticks * 0.48F;
	}

	/** Trecho da música: 0 parada, 1 dança, 2 dueto, 4 escuro, 3 fim. */
	public int song() {
		return isTwin() ? 0 : switch (anim()) {
			case SLEEP -> 0;
			case DEATH -> 3;
			default -> phase() == 3 ? 4 : phase();
		};
	}

	@Override
	public boolean inIntro() {
		return anim() != BallerinaAnim.DEATH;
	}

	@Override
	public boolean isShowing(Entity viewer, float partial) {
		boolean scene = !isTwin() && (anim() == BallerinaAnim.INTRO || anim() == BallerinaAnim.DEATH);
		return scene && viewer.level() == level() && !viewer.isSpectator() && viewer.position().distanceTo(home()) <= 40;
	}

	/** Durante as cenas ninguém se machuca. */
	public static boolean isWatching(ServerPlayer player) {
		return !player.level().getEntities(ModEntities.BALLERINA, boss -> boss.isShowing(player, 0)).isEmpty();
	}

	// ---------- dano recebido

	public boolean isInvulnerablePhase() {
		return switch (anim()) {
			case SLEEP, INTRO, MERGE, LIGHTS_OUT, DEATH -> true;
			default -> false;
		};
	}

	/** Vida em que esta fase acaba. */
	private float floor() {
		return phase() >= 3 ? 0 : getMaxHealth() * (3 - phase()) / 3;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() == null && source.getDirectEntity() == null) {
			return !isTwin() && super.hurtServer(level, source, amount); // comando
		}

		ServerPlayer player = source.getEntity() instanceof ServerPlayer found ? found : null;

		if (isTwin()) {
			if (owner != null && player != null && anim() == BallerinaAnim.WATCH) {
				owner.fooled(level, player);
			}

			return false;
		}

		if (!introduced && !passive) {
			if (player != null && !player.isCreative()) {
				introduce(level, player);
			}

			return false;
		}

		if (isInvulnerablePhase()) {
			return false;
		}

		float floor = floor();
		boolean done = super.hurtServer(level, source, phase() < 3 ? Math.min(amount, Math.max(0.01F, getHealth() - floor + 0.01F)) : amount);

		if (done && isAlive()) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()), getX(), getY() + 2.2, getZ(), 14, 0.5,
					0.9, 0.5, 0.1);

			if (phase() < 3 && getHealth() <= floor + 0.05F) {
				advance(level);
			} else if (twin() != null && anim() == BallerinaAnim.WATCH) {
				caught(level);
			}
		}

		return done;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if (tickCount - lastGroan < 10) {
			return null;
		}

		lastGroan = tickCount;
		return ModEntities.BALLERINA_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return null; // o som vem na cena final
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == BallerinaAnim.SLEEP ? ModEntities.BALLERINA_TUNE : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 160;
	}

	@Override
	protected float getSoundVolume() {
		return 1.8F;
	}

	@Override
	public boolean isPickable() {
		return !isInvulnerablePhase() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity other) {
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean canFreeze() {
		return false;
	}

	@Override
	public void travel(Vec3 input) {
		setDeltaMovement(Vec3.ZERO); // quem anda é a própria dança
	}

	// ---------- luta

	public List<ServerPlayer> fighters(ServerLevel level) {
		Vec3 center = home();
		List<ServerPlayer> list = new ArrayList<>();

		for (ServerPlayer player : level.players()) {
			Vec3 offset = player.position().subtract(center);

			if (player.isAlive() && !player.isSpectator() && !player.isCreative()
					&& offset.horizontalDistance() <= FIGHT_RANGE && offset.y > -3 && offset.y < 12) {
				list.add(player);
			}
		}

		return list;
	}

	public static float healthFor(int players) {
		return HEALTH * (1 + 0.5F * (Math.clamp(players, 1, 4) - 1));
	}

	private void scale(int players) {
		if (players > participants) {
			float ratio = getHealth() / getMaxHealth();
			participants = players;
			getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(players));
			setHealth(getMaxHealth() * ratio);
		}
	}

	void hurt(ServerLevel level, ServerPlayer player, float amount) {
		damage(level, player, ATTACK, amount);
	}

	private void strike(ServerLevel level, ServerPlayer player, float amount) {
		if (hit.add(player.getUUID()) && damage(level, player, ATTACK, amount)) {
			struck = true;
			launch(player, 0.5, 0.28);
		}
	}

	private void clear(ServerLevel level) {
		plan.clear();
		level.getEntities(ModEntities.ICE_LINE, line -> line.position().distanceTo(home()) < 60).forEach(Entity::discard);

		if (twin() != null) {
			twin.discard();
		}

		twin = null;
		waveAge = 1000;
	}

	private void reset(ServerLevel level) {
		clear(level);
		participants = 1;
		cooldown = 20;
		introduced = false;
		entityData.set(PHASE, 1);
		setDark(level, false);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());
		removeAllEffects();
		stay(home());
		play(BallerinaAnim.SLEEP);
	}

	/** Toca a animação sem sair do lugar. */
	public void play(BallerinaAnim anim) {
		start(anim.ordinal());
		hit.clear();
	}

	private void stay(Vec3 at) {
		go(at, at, at, 0, 1);
		setPos(at);
	}

	private void go(Vec3 from, Vec3 middle, Vec3 to, float middleAt, float endAt) {
		entityData.set(FROM, from.toVector3f());
		entityData.set(MIDDLE, middle.toVector3f());
		entityData.set(TO, to.toVector3f());
		entityData.set(MIDDLE_AT, middleAt);
		entityData.set(END_AT, endAt);
	}

	private void pose(BallerinaAnim anim) {
		stay(position());
		play(anim);
	}

	/** Dentro do gelo, a no máximo tantos blocos do meio. */
	private Vec3 onIce(Vec3 point, double radius) {
		Vec3 offset = point.subtract(home()).multiply(1, 0, 1);
		return home().add(offset.length() > radius ? offset.normalize().scale(radius) : offset);
	}

	/** Seguindo reto de "from" na direção de "through", onde o lago acaba. */
	private Vec3 rim(Vec3 from, Vec3 through) {
		Vec3 way = through.subtract(from).multiply(1, 0, 1);
		way = way.lengthSqr() < 0.25 ? home().subtract(from).multiply(1, 0, 1) : way;
		way = way.lengthSqr() < 0.25 ? new Vec3(0, 0, 1) : way.normalize();
		Vec3 offset = from.subtract(home()).multiply(1, 0, 1);
		double b = offset.dot(way);
		double c = offset.lengthSqr() - RIM * RIM;
		double reach = -b + Math.sqrt(Math.max(0, b * b - c));
		return home().add(offset.add(way.scale(Math.max(4, reach))));
	}

	private float speed() {
		return SPEED[phase() - 1];
	}

	private static Vec3 flat(Vec3 v) {
		return v.multiply(1, 0, 1);
	}

	private final java.util.Map<UUID, Vec3> where = new java.util.HashMap<>();
	private final java.util.Map<UUID, Vec3> moving = new java.util.HashMap<>();

	/** Onde o jogador vai estar daqui a tantos ticks, se continuar andando assim. */
	private Vec3 lead(ServerPlayer player, double ticks) {
		return onIce(player.position().add(moving.getOrDefault(player.getUUID(), Vec3.ZERO).scale(ticks)), RIM);
	}

	private void follow(List<ServerPlayer> players) {
		for (ServerPlayer player : players) {
			Vec3 before = where.put(player.getUUID(), player.position());

			if (before != null) {
				Vec3 step = flat(player.position().subtract(before));
				Vec3 old = moving.getOrDefault(player.getUUID(), Vec3.ZERO);
				moving.put(player.getUUID(), step.length() > 1.2 ? Vec3.ZERO : old.lerp(step, 0.35));
			}
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (isDeadOrDying()) {
			return;
		}

		if (isTwin()) {
			if (owner == null || owner.isRemoved() || owner.isDeadOrDying()) {
				discard();
				return;
			}

			animTicks++;
			setPos(pathAt(animTicks));
			return;
		}

		List<ServerPlayer> players = fighters(level);

		if (introduced) {
			scale(players.size());
		}

		if (players.isEmpty()) {
			animTicks++;

			if (!anim().loop && animTicks >= anim().length) {
				pose(introduced || passive ? BallerinaAnim.IDLE : BallerinaAnim.SLEEP);
			}

			setPos(pathAt(animTicks));

			// todos morreram ou saíram: depois de 5 s a luta recomeça do zero
			if (++alone == 100 && introduced) {
				reset(level);
			}

			return;
		}

		alone = 0;

		if (!introduced && !passive) {
			animTicks++;

			if (anim() != BallerinaAnim.SLEEP) {
				pose(BallerinaAnim.SLEEP);
			}

			players.stream().filter(player -> flat(player.position().subtract(home())).length() < 10 && Math.abs(player.getY() - getY()) < 3)
					.findFirst().ifPresent(player -> introduce(level, player));
			return;
		}

		follow(players);
		ServerPlayer target = players.stream().min(Comparator.comparingDouble(player -> player.distanceToSqr(this))).orElseThrow();
		Vec3 before = position();
		animTicks++;
		setPos(pathAt(animTicks));

		if (anim() == BallerinaAnim.INTRO) {
			introTick(level, animTicks);

			if (animTicks >= BallerinaAnim.INTRO.length) {
				cooldown = 14;
				pose(BallerinaAnim.IDLE);
			}

			return;
		}

		holdIn(players);
		wave(level, players);

		if (isDark()) {
			dark(level, players);
		}

		if (anim() == BallerinaAnim.IDLE || anim() == BallerinaAnim.SLEEP) {
			if (anim() == BallerinaAnim.SLEEP) {
				pose(BallerinaAnim.IDLE);
			}

			face(target.position(), 12);

			if (!plan.isEmpty()) {
				next(level, target);
			} else if (!passive && --cooldown <= 0) {
				choose(level);
				next(level, target);
			}

			return;
		}

		attack(level, players, target, before);

		if (animTicks >= duration()) {
			next(level, target);
		}
	}

	private int duration() {
		return anim().isGliding() ? Mth.ceil(entityData.get(END_AT)) : anim() == BallerinaAnim.WATCH ? 64 : anim().length;
	}

	private void next(ServerLevel level, ServerPlayer target) {
		Step step = plan.poll();

		if (step != null) {
			step.begin(level, target);
		} else {
			cooldown = phase() == 1 ? 18 : 12;
			pose(BallerinaAnim.IDLE);

			if (twin() != null) {
				twin.pose(BallerinaAnim.IDLE);
			}
		}
	}

	/** Um vento gelado segura todo mundo dentro do lago até a luta acabar. */
	private void holdIn(List<ServerPlayer> players) {
		for (ServerPlayer player : players) {
			Vec3 offset = flat(player.position().subtract(home()));

			if (offset.length() > ICE - 0.6 && introduced) {
				Vec3 in = offset.normalize().scale(-0.55);
				player.setDeltaMovement(in.x, Math.max(0.12, player.getDeltaMovement().y), in.z);
				player.syncVelocity = true;
				((ServerLevel) level()).sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1, player.getZ(), 12, 0.4, 0.7, 0.4, 0.05);
			}
		}
	}

	private void wave(ServerLevel level, List<ServerPlayer> players) {
		if (waveAge > WAVE_TICKS) {
			return;
		}

		float radius = waveRadius(++waveAge);

		for (ServerPlayer player : players) {
			double distance = flat(player.position().subtract(waveAt())).length();

			if (Math.abs(distance - radius) < 0.75 && player.getY() < home().y + 0.55 && waved.add(player.getUUID())) {
				hurt(level, player, WAVE_DAMAGE);
			}
		}
	}

	private void land(ServerLevel level, List<ServerPlayer> players, Vec3 at, double reach, float amount, boolean wave) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), at.x, at.y + 0.3, at.z, 120, 1.4, 0.3,
				1.4, 0.3);
		level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.4, at.z, 60, 1.6, 0.3, 1.6, 0.12);

		for (ServerPlayer player : players) {
			if (flat(player.position().subtract(at)).length() < reach && player.getY() < at.y + 3) {
				strike(level, player, amount);
				waved.add(player.getUUID());
			}
		}

		if (wave) {
			entityData.set(WAVE_AT, at.toVector3f());
			entityData.set(WAVES, entityData.get(WAVES) + 1);
			waveAge = 0;
		}
	}

	private void attack(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, Vec3 before) {
		int t = animTicks;

		switch (anim()) {
			case GLIDE -> {
				sweep(level, players, before, position(), 1.35, GLIDE_DAMAGE, false);

				if (t % 2 == 0) {
					level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.15, getZ(), 5, 0.3, 0.05, 0.3, 0.06);
				}
			}
			case SWEEP -> {
				sweep(level, players, before, position(), 1.7, SWEEP_DAMAGE, true);

				if (t == Mth.ceil(entityData.get(MIDDLE_AT))) {
					turnTo(yawTo(get(TO)));

					if (twin() != null) {
						twin.turnTo(twin.yawTo(twin.get(TO)));
					}
				}

				if (twin() != null) {
					sweep(level, players, twin.pathAt(t - 1), twin.pathAt(t), 1.7, SWEEP_DAMAGE, true);
				}
			}
			case LUNGE -> {
				if (t < 12) {
					face(target.position(), 14);
				} else if (t == 12) {
					aim(level, this, target);

					if (twin() != null && twin.anim() == BallerinaAnim.LUNGE) {
						aim(level, twin, target);
					}
				} else if (t >= BallerinaAnim.DASH_FROM && t <= BallerinaAnim.DASH_TO) {
					if (t == BallerinaAnim.DASH_FROM) {
						sound(ModEntities.BALLERINA_BLADE, 2.4F, 1.0F);
					}

					sweep(level, players, before, position(), 1.7, LUNGE_DAMAGE, false);

					if (twin() != null && twin.anim() == BallerinaAnim.LUNGE) {
						sweep(level, players, twin.pathAt(t - 1), twin.pathAt(t), 1.7, LUNGE_DAMAGE, false);
					}
				}
			}
			case SPIN -> spinTick(level, players, t);
			case LEAP -> {
				if (t == BallerinaAnim.LEAP_UP) {
					sound(ModEntities.BALLERINA_JUMP, 2.4F, 1.0F);
				}

				if (t == BallerinaAnim.LEAP_DOWN) {
					waved.clear();
					land(level, players, landing(), 2.3, LEAP_DAMAGE, true);
					sound(ModEntities.BALLERINA_LAND, 3.0F, 1.0F);
				}
			}
			case MERGE -> {
				if (t == 31) {
					sound(ModEntities.BALLERINA_CRACK, 2.0F, 0.9F);
				}

				if (t == BallerinaAnim.TWIN_OUT) {
					call(level);
				}
			}
			case WATCH -> {
				face(target.position(), 8);

				if (twin() != null) {
					twin.face(target.position(), 8);
				}
			}
			case STUCK -> {
				if (t == 6) {
					sound(ModEntities.BALLERINA_STUCK, 2.2F, 1.0F);
				}

				if (t == 18 || t == 30 || t == 42) {
					sound(ModEntities.BALLERINA_CRACK, 1.2F, 1.5F);
				}
			}
			case LIGHTS_OUT -> {
				if (t == BallerinaAnim.LIGHT_OFF) {
					entityData.set(LIGHT, onIce(target.position(), 15).toVector3f());
					lightGoal = light();
					setDark(level, true);
					sound(ModEntities.BALLERINA_LIGHT, 3.5F, 1.0F);

					for (ServerPlayer player : players) {
						player.sendOverlayMessage(Component.translatable("message.sab.ballet_light"));
					}
				}
			}
			default -> {
			}
		}
	}

	/** Quem estiver no caminho apanha; agachado, as lâminas da passada baixa passam por cima. */
	private void sweep(ServerLevel level, List<ServerPlayer> players, Vec3 from, Vec3 to, double wide, float amount, boolean high) {
		for (ServerPlayer player : players) {
			if (player.getY() < home().y + (high ? 1.3 : 2.4) && !(high && player.isCrouching())
					&& IceLineEntity.distance(player.position(), from, to) < wide) {
				strike(level, player, amount);
			}
		}
	}

	private void aim(ServerLevel level, BallerinaEntity dancer, ServerPlayer target) {
		Vec3 from = dancer.position();
		Vec3 way = flat(lead(target, 9).subtract(from));
		double reach = Math.min(way.length() + 2, 17);
		Vec3 to = onIce(from.add((way.length() < 0.5 ? flat(target.position().subtract(from)) : way).normalize().scale(reach)), RIM + 1);
		dancer.go(from, from, to, 0, 1);
		dancer.turnTo(dancer.yawTo(to));
		IceLineEntity.draw(level, this, from, to, 10, 0);
	}

	private void spinTick(ServerLevel level, List<ServerPlayer> players, int t) {
		if (t >= 18 && t < 88 && t % 6 == 0) {
			sound(ModEntities.BALLERINA_SPIN, 1.8F, 0.9F + (t - 18) / 200F);
		}

		for (int pulse = 0; pulse < BallerinaAnim.PULSES; pulse++) {
			float age = t - BallerinaAnim.PULSE_FIRST - BallerinaAnim.PULSE_EVERY * pulse;

			if (age >= 0 && age < 1) {
				sound(ModEntities.BALLERINA_SHARDS, 2.0F, 0.95F + random.nextFloat() * 0.1F);
			}

			if (age <= 0 || age > 32) {
				continue;
			}

			float in = BallerinaAnim.pulseRadius(age - 1) - 0.3F, out = BallerinaAnim.pulseRadius(age) + 0.2F;

			for (ServerPlayer player : players) {
				Vec3 offset = flat(player.position().subtract(position()));
				double distance = offset.length();

				if (distance >= in && distance < out && player.getY() < getY() + 2
						&& Math.abs(Mth.wrapDegrees(angle(offset) - gapAt(pulse))) > BallerinaAnim.GAP) {
					hurt(level, player, SHARD_DAMAGE);
				}
			}
		}

		for (ServerPlayer player : players) {
			if (t > 16 && t < 88 && flat(player.position().subtract(position())).length() < 1.5) {
				launch(player, 0.35, 0.1);
			}
		}
	}

	/** Direção vista do meio: 0 = sul, 90 = leste. */
	public static float angle(Vec3 offset) {
		return (float) (Mth.atan2(offset.x, offset.z) * Mth.RAD_TO_DEG);
	}

	// ---------- coreografias

	private void choose(ServerLevel level) {
		if (phase() == 2 && twin() == null) {
			planDuet();
			return;
		}

		if (phase() == 2) {
			planCrossing();
			return;
		}

		if (phase() == 3) {
			if (isDark()) {
				planDarkness();
			} else {
				planLightsOut();
			}

			return;
		}

		solo(draw());
	}

	/** Os três números saem em ordem sorteada, e nenhum volta antes de todos aparecerem. */
	private int draw() {
		if (bag.isEmpty()) {
			bag.addAll(List.of(0, 1, 2));
			java.util.Collections.shuffle(bag, new java.util.Random(random.nextLong()));

			if (bag.get(0) == last) {
				java.util.Collections.swap(bag, 0, 2);
			}
		}

		return bag.remove(0);
	}

	/** Um dos três números da dança: 0 risco, 1 pião, 2 salto. */
	private void solo(int pick) {
		last = pick;

		switch (pick) {
			case 0 -> {
				for (int i = 0; i < 3; i++) {
					planSlash(true);
				}

				planLunge();
			}
			case 1 -> {
				planReturn(home());
				plan.add((level, target) -> beginSpin(target));
			}
			default -> {
				plan.add((level, target) -> beginLeap(level, target));
				plan.add((level, target) -> beginLeap(level, target));
				plan.add((level, target) -> pose(BallerinaAnim.STUCK));
			}
		}
	}

	/** Gira no lugar, mostra o risco e atravessa o lago por cima de quem ela mirou. */
	private void planSlash(boolean bursts) {
		plan.add((level, target) -> {
			Vec3 from = position();
			Vec3 to = rim(from, lead(target, 10));
			goal = to;
			pose(BallerinaAnim.TURN);
			turnTo(yawTo(to));
			int glide = Mth.ceil(to.distanceTo(from) / speed());
			IceLineEntity.draw(level, this, from, to, BallerinaAnim.TURN.length + glide + (bursts ? 14 : 0), bursts ? SPIKE_DAMAGE : 0);
			sound(ModEntities.BALLERINA_TURN, 1.6F, 1.0F);
		});
		plan.add((level, target) -> beginGlide(goal));
	}

	private void beginGlide(Vec3 to) {
		Vec3 from = position();
		go(from, from, to, 0, Math.max(3, (float) from.distanceTo(to) / speed()));
		turnTo(yawTo(to));
		play(BallerinaAnim.GLIDE);
		sound(ModEntities.BALLERINA_GLIDE, 2.2F, 0.95F + random.nextFloat() * 0.1F);
	}

	private void planReturn(Vec3 to) {
		plan.add((level, target) -> {
			if (position().distanceTo(to) < 1) {
				next(level, target);
				return;
			}

			pose(BallerinaAnim.TURN);
			turnTo(yawTo(to));
			IceLineEntity.draw(level, this, position(), to, BallerinaAnim.TURN.length, 0);
			plan.addFirst((l, t) -> beginGlide(to));
		});
	}

	/** A investida: se errar, as lâminas ficam cravadas; se acertar, ela agradece a plateia. */
	private void planLunge() {
		plan.add((level, target) -> {
			struck = false;
			face(target.position(), 180);
			pose(BallerinaAnim.LUNGE);
		});
		plan.add((level, target) -> pose(struck ? BallerinaAnim.TAUNT : BallerinaAnim.STUCK));
	}

	private void beginSpin(ServerPlayer target) {
		entityData.set(GAP_FROM, angle(target.position().subtract(home())));
		entityData.set(GAP_LEFT, random.nextBoolean());
		turnTo(0);
		pose(BallerinaAnim.SPIN);
	}

	private void beginLeap(ServerLevel level, ServerPlayer target) {
		Vec3 to = onIce(lead(target, 16), RIM);
		Vec3 from = position();
		go(from, from, to, 0, 1);
		turnTo(from.distanceTo(to) < 0.5 ? getYRot() : yawTo(to));
		play(BallerinaAnim.LEAP);
	}

	private void planDuet() {
		plan.add((level, target) -> {
			Vec3 side = flat(position().subtract(home()));
			side = side.length() < 0.5 ? new Vec3(1, 0, 0) : side.normalize();
			planReturnFirst(home().add(side.scale(4)));
			next(level, target);
		});
		plan.add((level, target) -> {
			face(home(), 180);
			pose(BallerinaAnim.MERGE);
		});
		planCrossing();
	}

	private void planReturnFirst(Vec3 to) {
		if (position().distanceTo(to) > 1) {
			plan.addFirst((level, target) -> beginGlide(to));
			plan.addFirst((level, target) -> {
				pose(BallerinaAnim.TURN);
				turnTo(yawTo(to));
				IceLineEntity.draw(level, this, position(), to, BallerinaAnim.TURN.length, 0);
			});
		}
	}

	/** O reflexo sai do gelo do outro lado do lago. */
	private void call(ServerLevel level) {
		if (twin() != null) {
			twin.discard();
		}

		Vec3 side = flat(position().subtract(home()));
		Vec3 at = home().subtract(side);
		twin = ModEntities.BALLERINA.create(level, EntitySpawnReason.MOB_SUMMONED);
		twin.owner = this;
		twin.entityData.set(TWIN, true);
		twin.entityData.set(PHASE, 2);
		twin.setAnchor(anchor());
		twin.snapTo(at.x, at.y, at.z, yawTo(home()) + 180, 0);
		twin.turnTo(getYRot() + 180);
		twin.stay(at);
		twin.play(BallerinaAnim.MERGE);
		level.addFreshEntity(twin);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()), at.x, at.y + 0.4, at.z, 140, 1, 0.5, 1, 0.3);
		soundAt(at, ModEntities.BALLERINA_TWIN, 3.0F, 1.0F);
		crossings = 0;
	}

	/** As duas deslizam e se cruzam exatamente em cima do jogador; depois param para ele descobrir qual é a de verdade. */
	private void planCrossing() {
		int times = 2 + random.nextInt(2);

		for (int i = 0; i < times; i++) {
			plan.add((level, target) -> {
				if (twin() == null) {
					next(level, target);
					return;
				}

				goal = onIce(target.position(), 15);
				crossings++;

				for (BallerinaEntity dancer : List.of(this, twin)) {
					dancer.pose(BallerinaAnim.TURN);
					dancer.turnTo(dancer.yawTo(goal));
					IceLineEntity.draw(level, this, dancer.position(), goal, BallerinaAnim.TURN.length + 14, 0);
				}

				sound(ModEntities.BALLERINA_TURN, 1.8F, 1.0F);

				if (crossings <= 2) {
					for (ServerPlayer player : fighters(level)) {
						player.sendOverlayMessage(Component.translatable("message.sab.ballet_duck"));
					}
				}
			});
			plan.add((level, target) -> {
				if (twin() == null) {
					next(level, target);
					return;
				}

				// chegam juntas, cada uma na sua velocidade
				float meet = (float) Math.max(13, Math.max(position().distanceTo(goal), twin.position().distanceTo(goal)) / speed());

				// vindo quase do mesmo lado, cada uma vira para um canto depois de cruzar
				Vec3 mine = flat(goal.subtract(position())), hers = flat(goal.subtract(twin.position()));
				boolean apart = mine.length() < 1 || hers.length() < 1 || mine.normalize().dot(hers.normalize()) < 0.5;

				for (BallerinaEntity dancer : List.of(this, twin)) {
					Vec3 from = dancer.position();
					Vec3 on = flat(goal.subtract(from));
					on = on.length() < 1 ? new Vec3(0, 0, dancer == this ? 1 : -1) : on.yRot(apart ? 0 : dancer == this ? 0.9F : -0.9F);
					Vec3 far = rim(goal, goal.add(on));
					Vec3 to = far.distanceTo(goal) > 13 ? goal.add(far.subtract(goal).normalize().scale(13)) : far;
					dancer.go(from, goal, to, meet, meet + (float) to.distanceTo(goal) / speed());
					dancer.turnTo(dancer.yawTo(goal.distanceTo(from) < 0.5 ? to : goal));
					dancer.play(BallerinaAnim.SWEEP);
				}

				float end = Math.max(entityData.get(END_AT), twin.entityData.get(END_AT));
				entityData.set(END_AT, end);
				twin.entityData.set(END_AT, end);
				sound(ModEntities.BALLERINA_GLIDE, 2.2F, 1.05F);
				twin.sound(ModEntities.BALLERINA_GLIDE, 2.2F, 0.95F);
			});
		}

		plan.add((level, target) -> {
			if (twin() == null) {
				next(level, target);
				return;
			}

			pose(BallerinaAnim.WATCH);
			twin.pose(BallerinaAnim.WATCH);

			if (!taught) {
				for (ServerPlayer player : fighters(level)) {
					player.sendOverlayMessage(Component.translatable("message.sab.ballet_mirror"));
				}
			}
		});
		// ninguém escolheu: as duas investem ao mesmo tempo
		plan.add((level, target) -> {
			if (twin() == null) {
				next(level, target);
				return;
			}

			pose(BallerinaAnim.LUNGE);
			twin.pose(BallerinaAnim.LUNGE);
			twin.face(target.position(), 180);
		});
	}

	/** Acertaram a verdadeira: o reflexo estilhaça e ela fica presa no gelo. */
	private void caught(ServerLevel level) {
		taught = true;
		plan.clear();
		shatter(level);
		pose(BallerinaAnim.HURT);
		plan.add((l, target) -> pose(BallerinaAnim.STUCK));
		solo(draw());
	}

	private void shatter(ServerLevel level) {
		if (twin() == null) {
			return;
		}

		Vec3 at = twin.position();
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()), at.x, at.y + 3, at.z, 320, 0.8, 1.8, 0.8,
				0.35);
		level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 3, at.z, 80, 0.9, 1.8, 0.9, 0.15);
		soundAt(at, ModEntities.BALLERINA_SHATTER, 3.2F, 1.0F);
		twin.discard();
		twin = null;
	}

	/** Acertaram a falsa: ela explode em gelo e congela quem bateu. */
	private void fooled(ServerLevel level, ServerPlayer player) {
		Vec3 at = twin.position();
		plan.clear();
		shatter(level);

		for (ServerPlayer near : fighters(level)) {
			if (near == player || flat(near.position().subtract(at)).length() < 5) {
				hurt(level, near, TRICK_DAMAGE);
				near.setTicksFrozen(220);
				near.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2));
				near.sendOverlayMessage(Component.translatable("message.sab.ballet_fooled"));
			}
		}

		pose(BallerinaAnim.TAUNT);
		planDuet();
	}

	private void planLightsOut() {
		planReturn(home());
		plan.add((level, target) -> pose(BallerinaAnim.LIGHTS_OUT));
	}

	/** Vem do escuro três ou quatro vezes e termina com um golpe que dá para punir. */
	private void planDarkness() {
		int times = 2 + random.nextInt(3);

		for (int i = 0; i < times; i++) {
			planSlash(false);
		}

		if (random.nextInt(3) == 0) {
			plan.add((level, target) -> beginLeap(level, target));
			plan.add((level, target) -> pose(BallerinaAnim.STUCK));
		} else {
			planLunge();
		}
	}

	/** Começa um número agora (usado pelos testes): 0 risco, 1 pião, 2 salto, 3 dueto, 4 escuro, 5 investida. */
	public void perform(ServerLevel level, int number, ServerPlayer target) {
		plan.clear();

		switch (number) {
			case 3 -> planDuet();
			case 4 -> planLightsOut();
			case 5 -> planLunge();
			default -> solo(number);
		}

		next(level, target);
	}

	/** Só para os testes: põe ela num lugar, parada. */
	public void place(Vec3 at) {
		if (level() instanceof ServerLevel level) {
			clear(level);
		}

		stay(at);
		play(BallerinaAnim.IDLE);
	}

	/** Vai direto para a fase (testes e comando). */
	public void skipTo(ServerLevel level, int phase) {
		introduced = true;
		seen = true;
		clear(level);
		entityData.set(PHASE, phase);
		setHealth(getMaxHealth() * (4 - phase) / 3);
		stay(home());
		play(BallerinaAnim.IDLE);
		cooldown = 10;
	}

	private void advance(ServerLevel level) {
		plan.clear();
		shatter(level);
		level.getEntities(ModEntities.ICE_LINE, line -> line.position().distanceTo(home()) < 60).forEach(Entity::discard);
		entityData.set(PHASE, phase() + 1);
		pose(BallerinaAnim.HURT);
		sound(ModEntities.BALLERINA_CRY, 3.0F, 1.0F);

		if (phase() == 2) {
			planDuet();
		} else {
			planLightsOut();
		}
	}

	// ---------- o escuro

	private void setDark(ServerLevel level, boolean on) {
		entityData.set(DARK, on);
		lamp(level, on ? BlockPos.containing(light()).above() : null);
	}

	/** A luz de verdade debaixo do holofote: um bloco invisível que anda junto. */
	private void lamp(ServerLevel level, BlockPos to) {
		if (to != null && to.equals(lamp) || !MirrorLake.isArena(level, anchor())) {
			return;
		}

		if (lamp != null && level.getBlockState(lamp).is(Blocks.LIGHT)) {
			level.setBlock(lamp, Blocks.AIR.defaultBlockState(), 3);
		}

		lamp = to;

		if (to != null && level.getBlockState(to).isAir()) {
			level.setBlock(to, Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 10), 3);
		}
	}

	private void dark(ServerLevel level, List<ServerPlayer> players) {
		Vec3 light = light();

		if (anim() != BallerinaAnim.STUCK && !passive) {
			Vec3 way = flat(lightGoal.subtract(light));

			if (way.length() < 0.3) {
				if (random.nextInt(36) == 0) {
					double angle = random.nextDouble() * Math.PI * 2;
					lightGoal = onIce(light.add(Math.cos(angle) * 9, 0, Math.sin(angle) * 9), 15);
				}
			} else {
				light = light.add(way.normalize().scale(Math.min(way.length(), 0.13)));
				entityData.set(LIGHT, light.toVector3f());
			}
		}

		if (tickCount % 3 == 0) {
			lamp(level, BlockPos.containing(light).above());
		}

		for (ServerPlayer player : players) {
			boolean warm = flat(player.position().subtract(light)).length() < LIGHT_RADIUS;
			int ticks = Math.clamp(player.getTicksFrozen() + (warm ? -9 : 6), 0, player.getTicksRequiredToFreeze() + COLD_GRACE);
			player.setTicksFrozen(ticks);

			if (!warm && ticks >= player.getTicksRequiredToFreeze() + COLD_GRACE && tickCount % 20 == 0) {
				damage(level, player, COLD, COLD_DAMAGE);
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0, false, false));
			}
		}
	}

	// ---------- apresentação

	private void introduce(ServerLevel level, ServerPlayer finder) {
		introduced = true;
		clear(level);
		stay(home());
		turnTo(yawTo(finder.position()));

		if (seen) {
			// da segunda vez ela não repete a cena inteira: explode do gelo e já começa
			land(level, fighters(level), home(), 0, 0, false);
			sound(ModEntities.BALLERINA_BURST, 3.5F, 0.8F);
			sound(ModEntities.BALLERINA_BLADE, 2.4F, 0.9F);
			cooldown = 30;
			play(BallerinaAnim.IDLE);
			return;
		}

		seen = true;
		// como no filme: o jogador fica um pouco de lado, na frente dela
		Vec3 front = ahead(8.8, 0).subtract(position()).add(ahead(0, 2.3).subtract(position()));
		Vec3 spot = home().add(front);
		finder.stopRiding();
		finder.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), getYRot() + 180, 0, true);
		FerreiroEntity.gather(level, finder, front, getYRot());
		play(BallerinaAnim.INTRO);
	}

	private void introTick(ServerLevel level, int t) {
		for (int i = 0; i < 3; i++) {
			if (t == BallerinaAnim.TAPS[i]) {
				sound(ModEntities.BALLERINA_CRACK, 2.0F + i * 0.5F, 1.1F - i * 0.1F);
				level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.2, getZ(), 10 + 10 * i, 0.6, 0.05, 0.6, 0.06);
			}
		}

		if (t == BallerinaAnim.BURST) {
			sound(ModEntities.BALLERINA_BURST, 4.0F, 0.75F);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()), getX(), getY() + 0.5, getZ(), 400, 1.4, 1.2,
					1.4, 0.5);
			level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1, getZ(), 160, 1.5, 1.5, 1.5, 0.35);
		}

		if (t == BallerinaAnim.LANDING) {
			sound(ModEntities.BALLERINA_LAND, 2.0F, 1.2F);
			level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.3, getZ(), 90, 1.6, 0.1, 1.6, 0.12);
		}

		if (t == BallerinaAnim.FACE) {
			sound(ModEntities.BALLERINA_FACE, 3.0F, 1.0F);
		}

		if (t == BallerinaAnim.BLADES) {
			sound(ModEntities.BALLERINA_BLADE, 3.0F, 0.9F);
		}
	}

	// ---------- morte e recompensas

	@Override
	public void die(DamageSource source) {
		super.die(source);

		if (level() instanceof ServerLevel level && !isTwin()) {
			clear(level);
			entityData.set(PHASE, 3);
			go(position(), position(), home(), 0, 24);
			turnTo(0);
			play(BallerinaAnim.DEATH);
			sound(ModEntities.BALLERINA_CRY, 3.5F, 0.8F);

			if (isDark()) {
				entityData.set(LIGHT, home().toVector3f());
				lamp(level, BlockPos.containing(home()).above());
			}

			for (ServerPlayer player : fighters(level)) {
				player.setTicksFrozen(0);
			}
		}
	}

	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}

		if (isTwin()) {
			discard();
			return;
		}

		if (anim() != BallerinaAnim.DEATH) {
			go(position(), position(), home(), 0, 24);
			turnTo(0);
			play(BallerinaAnim.DEATH); // o mundo foi reaberto no meio da cena
		}

		animTicks++;
		int t = animTicks;
		setPos(pathAt(t));

		for (int i = 0; i < BallerinaAnim.TICKS.length; i++) {
			if (t == BallerinaAnim.TICKS[i]) {
				sound(ModEntities.BALLERINA_TICK, 2.6F, 1.05F - i * 0.07F);
			}
		}

		if (t >= BallerinaAnim.SNOW && t < BallerinaAnim.SNOW + 72 && t % 2 == 0) {
			if (t == BallerinaAnim.SNOW + 1 || t == BallerinaAnim.SNOW) {
				sound(ModEntities.BALLERINA_SNOW, 3.0F, 1.0F);
			}

			double high = (t - BallerinaAnim.SNOW) / 52.0 * 6.6;
			level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + Math.min(high, 6.6), getZ(), 26, 0.6, 0.5, 0.6, 0.09);
		}

		if (t == BallerinaAnim.KEY) {
			reward(level);
		}

		if (t == BallerinaAnim.SNOW + 74) {
			setDark(level, false);
		}

		if (t >= BallerinaAnim.STAIR) {
			MirrorLake.raiseStair(level, anchor(), t - BallerinaAnim.STAIR);
		}

		if (t >= BallerinaAnim.DEATH.length) {
			reward(level);
			setDark(level, false);
			MirrorLake.raiseStair(level, anchor(), Integer.MAX_VALUE);
			remove(RemovalReason.KILLED);
		}
	}

	private void reward(ServerLevel level) {
		if (dropped) {
			return;
		}

		dropped = true;
		setPos(home());
		scatter(level, new ItemStack(ModItems.WIND_UP_KEY), participants, 3.6, 0.03);
		scatter(level, new ItemStack(ModItems.MUSIC_BOX), participants, 3.6, 0.03);
		sound(ModEntities.BALLERINA_KEY_FALL, 2.6F, 1.0F);
		ExperienceOrb.award(level, home().add(0, 2.5, 0), MirrorLake.win(level) ? FIRST_XP : NEXT_XP);
	}

	@Override
	public void remove(RemovalReason reason) {
		if (level() instanceof ServerLevel level && reason.shouldDestroy() && lamp != null) {
			lamp(level, null);
		}

		super.remove(reason);
	}

	// ---------- salvar

	@Override
	public boolean shouldBeSaved() {
		return !isTwin() && super.shouldBeSaved();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Anchor", BlockPos.CODEC, anchor());
		output.putInt("Phase", phase());
		output.putInt("Participants", participants);
		output.putBoolean("Introduced", introduced);
		output.putBoolean("Seen", seen);
		output.putBoolean("Dropped", dropped);

		if (lamp != null) {
			output.store("Lamp", BlockPos.CODEC, lamp);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setAnchor(input.read("Anchor", BlockPos.CODEC).orElse(blockPosition()));
		entityData.set(PHASE, Math.clamp(input.getIntOr("Phase", 1), 1, 3));
		participants = input.getIntOr("Participants", 1);
		introduced = input.getBooleanOr("Introduced", false);
		seen = input.getBooleanOr("Seen", introduced);
		dropped = input.getBooleanOr("Dropped", false);
		lamp = input.read("Lamp", BlockPos.CODEC).orElse(null);
		stay(introduced ? position() : home());
		play(introduced ? BallerinaAnim.IDLE : BallerinaAnim.SLEEP);
	}
}
