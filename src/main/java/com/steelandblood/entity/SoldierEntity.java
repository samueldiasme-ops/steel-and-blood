package com.steelandblood.entity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.SoldierYard;

/**
 * O Soldado que Esperou, segundo chefe dos Picos. Na primeira fase é um gigante de madeira com quatro golpes difíceis de
 * esquivar; na segunda, o peito dele arrebenta e sai um soldadinho do tamanho do jogador, que ataca em sequências rápidas
 * e para de vez em quando para tomar fôlego. Danos em pontos de vida (2 pontos = 1 coração).
 */
public class SoldierEntity extends AnimatedMob implements FilmedBoss {
	public static final float HEALTH = 1400;
	/** O golpe mais forte dele: 11 corações. */
	public static final float SLAM_DAMAGE = 22;
	public static final float LOW_DAMAGE = 13 * FilmedBoss.FORCE;
	public static final float HIGH_DAMAGE = 13 * FilmedBoss.FORCE;
	public static final float CHARGE_DAMAGE = 11 * FilmedBoss.FORCE;
	public static final float SWIPE_DAMAGE = 13 * FilmedBoss.FORCE;
	public static final float SPIN_DAMAGE = 11 * FilmedBoss.FORCE;
	public static final float RING_DAMAGE = 9 * FilmedBoss.FORCE;
	public static final float CUT_DAMAGE = 7 * FilmedBoss.FORCE;
	public static final float THRUST_DAMAGE = 9 * FilmedBoss.FORCE;
	public static final float DROP_DAMAGE = 10 * FilmedBoss.FORCE;
	/** Quanto do dano passa quando ele está no meio de uma sequência. */
	public static final float PARRY = 0.35F;
	public static final int LISTEN_TICKS = 100;
	public static final int FIRST_XP = 36000;
	public static final int NEXT_XP = 1500;
	/** Raio de dentro da paliçada. */
	public static final double YARD = 24.2;
	private static final double ROOM = 19;
	/** Onde o gigante se ajoelha pela última vez, contado do meio do pátio. */
	private static final Vec3 LAST_KNEEL = new Vec3(0, 0, -14.5);
	private static final int RING_TICKS = 24;
	static final ResourceKey<DamageType> ATTACK = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("soldado"));

	private static final EntityDataAccessor<BlockPos> ANCHOR = define(EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<Boolean> SMALL = define(EntityDataSerializers.BOOLEAN);
	/** O corpo vazio do gigante, na segunda fase. */
	private static final EntityDataAccessor<Vector3fc> HUSK = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Vector3fc> FROM = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Vector3fc> MIDDLE = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Vector3fc> TO = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Float> PATH_FROM = define(EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> PATH_TO = define(EntityDataSerializers.FLOAT);
	/** Última pancada no chão: onde, com que força, e quantas já foram. */
	private static final EntityDataAccessor<Vector3fc> QUAKE_AT = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Float> QUAKE_POWER = define(EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> QUAKES = define(EntityDataSerializers.INT);
	private static final EntityDataAccessor<Vector3fc> RING_AT = define(EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Integer> RINGS = define(EntityDataSerializers.INT);

	private static <T> EntityDataAccessor<T> define(net.minecraft.network.syncher.EntityDataSerializer<T> serializer) {
		return SynchedEntityData.defineId(SoldierEntity.class, serializer);
	}

	private interface Step {
		void begin(ServerLevel level, ServerPlayer target);
	}

	/** Um avanço dentro da sequência: de que tick a que tick, e quantos blocos no máximo. */
	private record Dash(int from, int to, double most) {
	}

	private enum Cut {
		SLICE, CHOP, TURN, THRUST, DROP
	}

	private static final Dash[] DASH_A = { new Dash(2, 7, 7.5), new Dash(11, 16, 1.5), new Dash(18, 23, 1.5), new Dash(28, 33, 1.3), new Dash(39, 42, 3.2) };
	private static final Dash[] DASH_B = { new Dash(2, 9, -1), new Dash(13, 18, 8), new Dash(21, 26, 1.5), new Dash(28, 31, 1.5), new Dash(35, 45, 9) };
	private static final Dash[] DASH_C = { new Dash(4, 8, 7.5), new Dash(12, 17, -2), new Dash(18, 21, 2.2), new Dash(27, 30, 3.4), new Dash(35, 40, 1.5) };
	private static final Map<Integer, Cut> CUT_A = Map.of(9, Cut.SLICE, 16, Cut.SLICE, 23, Cut.CHOP, 31, Cut.TURN, 42, Cut.THRUST);
	private static final Map<Integer, Cut> CUT_B = Map.of(20, Cut.SLICE, 26, Cut.SLICE, 31, Cut.SLICE, 45, Cut.DROP);
	private static final Map<Integer, Cut> CUT_C = Map.of(8, Cut.THRUST, 21, Cut.SLICE, 30, Cut.THRUST, 38, Cut.TURN);

	private final Deque<Step> plan = new ArrayDeque<>();
	private final Map<UUID, Integer> hit = new HashMap<>();
	private final Set<UUID> ringed = new HashSet<>();
	private final Map<UUID, Vec3> where = new HashMap<>();
	private final Map<UUID, Vec3> moving = new HashMap<>();
	private final List<Integer> bag = new ArrayList<>();
	private int last = -1;
	private int participants = 1;
	private int alone;
	private int cooldown = 20;
	private int holdFor = 20;
	private int restFor = 32;
	private int ringAge = 1000;
	private Vec3 ringAt = Vec3.ZERO;
	private int lastGroan = -100;
	private int rests;
	private int waiting;
	private boolean introduced;
	private boolean seen;
	private boolean dropped;
	private final Set<Integer> taught = new HashSet<>();
	/** Só para os testes: não escolhe ataques sozinho. */
	private boolean passive;

	// só no cliente
	private int quakedAt = -1000;
	private int ringedAt = -1000;

	public SoldierEntity(EntityType<? extends SoldierEntity> type, Level level) {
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
		builder.define(SMALL, false);
		builder.define(HUSK, new Vector3f());
		builder.define(FROM, new Vector3f());
		builder.define(MIDDLE, new Vector3f());
		builder.define(TO, new Vector3f());
		builder.define(PATH_FROM, 0F);
		builder.define(PATH_TO, 1F);
		builder.define(QUAKE_AT, new Vector3f());
		builder.define(QUAKE_POWER, 1F);
		builder.define(QUAKES, 0);
		builder.define(RING_AT, new Vector3f());
		builder.define(RINGS, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (SMALL.equals(key)) {
			refreshDimensions();
		}

		if (level().isClientSide() && tickCount > 0) {
			if (QUAKES.equals(key)) {
				quakedAt = tickCount;
			} else if (RINGS.equals(key)) {
				ringedAt = tickCount;
			}
		}
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		return isSmall() ? EntityDimensions.scalable(0.75F, 2.15F).withEyeHeight(1.75F) : EntityDimensions.scalable(4.4F, 13).withEyeHeight(11.2F);
	}

	// ---------- estado visível

	public SoldierAnim anim() {
		return SoldierAnim.values()[animId()];
	}

	public BlockPos anchor() {
		return entityData.get(ANCHOR);
	}

	public void setAnchor(BlockPos pos) {
		entityData.set(ANCHOR, pos);
	}

	/** Meio do pátio, no chão. */
	public Vec3 home() {
		return Vec3.atBottomCenterOf(anchor());
	}

	/** Já é o soldadinho? */
	public boolean isSmall() {
		return entityData.get(SMALL);
	}

	public Vec3 husk() {
		return new Vec3(entityData.get(HUSK));
	}

	public boolean isIntroduced() {
		return introduced;
	}

	/** Sentado no fim, ou esperando a ordem: não é mais um inimigo. */
	public boolean isOver() {
		return anim().isOver();
	}

	public boolean isResting() {
		return anim() == SoldierAnim.RESTING;
	}

	/** Parado para tomar fôlego ou para ouvir a caixinha: é a hora de bater. */
	public boolean isOpen() {
		return anim() == SoldierAnim.BREATHE || anim() == SoldierAnim.LISTEN;
	}

	/** Vida no fim, quando ele começa a emendar uma sequência na outra. */
	public boolean isFrantic() {
		return isSmall() && getHealth() < getMaxHealth() * 0.25F;
	}

	public void setPassive(boolean value) {
		passive = value;
		plan.clear();
	}

	private Vec3 get(EntityDataAccessor<Vector3fc> key) {
		return new Vec3(entityData.get(key));
	}

	/** Onde ele está neste instante da animação; servidor e cliente fazem a mesma conta. */
	public Vec3 pathAt(float time) {
		float begin = entityData.get(PATH_FROM), end = entityData.get(PATH_TO);
		float u = Math.clamp((time - begin) / Math.max(0.01F, end - begin), 0, 1);
		Vec3 a = get(FROM), b = get(MIDDLE), c = get(TO);
		return a.lerp(b, u).lerp(b.lerp(c, u), u);
	}

	public Vec3 quakeAt() {
		return get(QUAKE_AT);
	}

	public float quakePower() {
		return entityData.get(QUAKE_POWER);
	}

	/** Cliente: ticks desde a última pancada no chão. */
	public float sinceQuake(float partial) {
		return tickCount - quakedAt + partial;
	}

	public float sinceRing(float partial) {
		return tickCount - ringedAt + partial;
	}

	public static float ringRadius(float ticks) {
		return 2.2F + ticks * 0.95F;
	}

	/** Trecho da música: 0 parada, 1 gigante, 2 soldadinho, 3 fim. */
	public int song() {
		return switch (anim()) {
			case SLEEP, RESTING -> 0;
			case DEATH, ATTENTION, REST -> 3;
			default -> isSmall() ? 2 : 1;
		};
	}

	@Override
	public boolean inIntro() {
		return anim() == SoldierAnim.INTRO || anim() == SoldierAnim.BREAK;
	}

	@Override
	public boolean isShowing(Entity viewer, float partial) {
		return anim().isScene() && viewer.level() == level() && !viewer.isSpectator() && viewer.position().distanceTo(home()) <= 40;
	}

	/** Durante as cenas ninguém se machuca. */
	public static boolean isWatching(ServerPlayer player) {
		return !player.level().getEntities(ModEntities.SOLDIER, boss -> boss.isShowing(player, 0)).isEmpty();
	}

	// ---------- dano recebido

	public boolean isInvulnerablePhase() {
		return anim() == SoldierAnim.SLEEP || anim().isScene() || isOver();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() == null && source.getDirectEntity() == null) {
			return super.hurtServer(level, source, amount); // comando
		}

		ServerPlayer player = source.getEntity() instanceof ServerPlayer found ? found : null;

		if (!introduced && !passive && !isOver()) {
			if (player != null && !player.isCreative()) {
				introduce(level, player);
			}

			return false;
		}

		if (isInvulnerablePhase()) {
			return false;
		}

		if (!isSmall()) {
			float floor = getMaxHealth() / 2;
			boolean done = super.hurtServer(level, source, Math.min(amount, Math.max(0.01F, getHealth() - floor + 0.01F)));

			if (done) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState()), getX(), getY() + 2.4, getZ(), 18,
						1.5, 1.2, 1.5, 0.1);

				if (getHealth() <= floor + 0.05F) {
					burst(level);
				}
			}

			return done;
		}

		boolean open = isOpen() || passive && anim() == SoldierAnim.GUARD;

		if (!open) {
			amount *= PARRY;
			Vec3 front = ahead(0.7, 0);
			level.sendParticles(ParticleTypes.CRIT, front.x, getY() + 1.3, front.z, 10, 0.2, 0.3, 0.2, 0.3);
			sound(ModEntities.SOLDIER_PARRY, 1.4F, 0.95F + random.nextFloat() * 0.1F);

			if (player != null) {
				teach(level, 6, "message.sab.soldier_parry");
			}
		}

		// a última batida não mata: ele ainda espera uma ordem
		boolean end = amount >= getHealth();
		boolean done = super.hurtServer(level, source, end ? Math.max(0.01F, getHealth() - 0.5F) : amount);

		if (done && open) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, com.steelandblood.block.ModBlocks.TOY_GATE.defaultBlockState()), getX(), getY() + 1.2, getZ(),
					12, 0.25, 0.4, 0.25, 0.1);
		}

		if (done && end) {
			finish(level);
		}

		return done;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if (tickCount - lastGroan < (isSmall() ? 4 : 8)) {
			return null;
		}

		lastGroan = tickCount;
		return isSmall() ? isOpen() ? ModEntities.SOLDIER_WOOD : null : ModEntities.SOLDIER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return null;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == SoldierAnim.SLEEP ? ModEntities.SOLDIER_CREAK : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 140;
	}

	@Override
	protected float getSoundVolume() {
		return 1.8F;
	}

	@Override
	public boolean isPickable() {
		return (anim() == SoldierAnim.ATTENTION || !isInvulnerablePhase()) && super.isPickable();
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
	public void travel(Vec3 input) {
		setDeltaMovement(Vec3.ZERO); // quem anda é a própria animação
	}

	// ---------- luta

	public List<ServerPlayer> fighters(ServerLevel level) {
		Vec3 center = home();
		List<ServerPlayer> list = new ArrayList<>();

		for (ServerPlayer player : level.players()) {
			Vec3 offset = player.position().subtract(center);

			if (player.isAlive() && !player.isSpectator() && !player.isCreative()
					&& offset.horizontalDistance() <= YARD + 0.4 && offset.y > -3 && offset.y < 16) {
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

	private void teach(ServerLevel level, int lesson, String message) {
		if (taught.add(lesson)) {
			for (ServerPlayer player : fighters(level)) {
				player.sendOverlayMessage(Component.translatable(message));
			}
		}
	}

	/** Acerta uma vez a cada tantos ticks. */
	private boolean strike(ServerLevel level, ServerPlayer player, float amount, double push, double up) {
		Integer before = hit.get(player.getUUID());

		if (before != null && tickCount - before < (isSmall() ? 4 : 11)) {
			return false;
		}

		hit.put(player.getUUID(), tickCount);
		player.damageCooldownTime = 0;

		if (!damage(level, player, ATTACK, amount)) {
			return false;
		}

		if (push > 0) {
			launch(player, push, up);
		}

		return true;
	}

	private void clear() {
		plan.clear();
		hit.clear();
		ringAge = 1000;
	}

	private void reset(ServerLevel level) {
		clear();
		participants = 1;
		cooldown = 20;
		rests = 0;
		introduced = false;
		entityData.set(SMALL, false);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());
		removeAllEffects();
		stay(home());
		turnTo(0);
		play(SoldierAnim.SLEEP);
	}

	public void play(SoldierAnim anim) {
		start(anim.ordinal());
	}

	private void stay(Vec3 at) {
		move(at, at.lerp(at, 0), at, 0, 1);
		setPos(at);
	}

	private void move(Vec3 from, Vec3 middle, Vec3 to, float begin, float end) {
		entityData.set(FROM, from.toVector3f());
		entityData.set(MIDDLE, middle.toVector3f());
		entityData.set(TO, to.toVector3f());
		entityData.set(PATH_FROM, begin);
		entityData.set(PATH_TO, end);
	}

	private void move(Vec3 to, float begin, float end) {
		move(position(), position().lerp(to, 0.5), to, begin, end);
	}

	private void pose(SoldierAnim anim) {
		stay(position());
		play(anim);
	}

	private static Vec3 flat(Vec3 v) {
		return v.multiply(1, 0, 1);
	}

	private double far(Entity other) {
		return flat(other.position().subtract(position())).length();
	}

	/** Dentro do pátio, e fora do corpo vazio do gigante. */
	private Vec3 inYard(Vec3 point, double radius) {
		Vec3 offset = flat(point.subtract(home()));
		Vec3 at = home().add(offset.length() > radius ? offset.normalize().scale(radius) : offset);

		if (isSmall()) {
			Vec3 from = flat(at.subtract(husk()));

			if (from.length() < 4.6) {
				at = husk().add((from.length() < 0.1 ? new Vec3(0, 0, 1) : from.normalize()).scale(4.6));
			}
		}

		return new Vec3(at.x, home().y, at.z);
	}

	private Vec3 lead(ServerPlayer player, double ticks) {
		return player.position().add(moving.getOrDefault(player.getUUID(), Vec3.ZERO).scale(ticks));
	}

	private void follow(List<ServerPlayer> players) {
		for (ServerPlayer player : players) {
			Vec3 before = where.put(player.getUUID(), player.position());

			if (before != null) {
				Vec3 step = flat(player.position().subtract(before));
				moving.put(player.getUUID(), step.length() > 1.2 ? Vec3.ZERO : moving.getOrDefault(player.getUUID(), Vec3.ZERO).lerp(step, 0.4));
			}
		}
	}

	/** Ângulo do jogador visto por ele: 0 = frente, 90 = esquerda. */
	private float side(Entity other) {
		Vec3 way = other.position().subtract(position());
		return Mth.wrapDegrees((float) (Mth.atan2(way.x, way.z) * Mth.RAD_TO_DEG) + getYRot());
	}

	/** Gira para a lâmina cair em cima do ponto: ela desce um pouco à direita do corpo dele. */
	private void aim(Vec3 point, float step) {
		double distance = Math.max(3, flat(point.subtract(position())).length());
		turnTo(Mth.approachDegrees(getYRot(), yawTo(point) - (float) (Math.asin(1.2 / distance) * Mth.RAD_TO_DEG), step));
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (isDeadOrDying()) {
			return;
		}

		List<ServerPlayer> players = fighters(level);

		if (isOver()) {
			ending(level, players);
			return;
		}

		if (introduced) {
			scale(players.size());
		}

		if (players.isEmpty()) {
			animTicks++;

			if (!anim().loop && animTicks >= anim().length) {
				if (anim() == SoldierAnim.BREAK) {
					emerge();
				} else {
					pose(isSmall() ? SoldierAnim.GUARD : introduced || passive ? SoldierAnim.IDLE : SoldierAnim.SLEEP);
				}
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

			if (anim() != SoldierAnim.SLEEP) {
				pose(SoldierAnim.SLEEP);
			}

			players.stream().filter(player -> far(player) < 17 && Math.abs(player.getY() - getY()) < 5)
					.findFirst().ifPresent(player -> introduce(level, player));
			return;
		}

		follow(players);
		ServerPlayer target = players.stream().min(Comparator.comparingDouble(this::far)).orElseThrow();
		animTicks++;
		setPos(pathAt(animTicks));

		if (anim() == SoldierAnim.INTRO) {
			introTick(level, animTicks);

			if (animTicks >= SoldierAnim.INTRO.length) {
				cooldown = 10;
				pose(SoldierAnim.IDLE);
			}

			return;
		}

		if (anim() == SoldierAnim.BREAK) {
			burstTick(level, animTicks);

			if (animTicks >= SoldierAnim.BREAK.length) {
				emerge();
				plan.add((l, t) -> combo(SoldierAnim.COMBO_A));
			}

			return;
		}

		holdIn(level, players);
		ring(level, players);

		if (isSmall()) {
			small(level, players, target);
		} else {
			giant(level, players, target);
		}
	}

	private void next(ServerLevel level, ServerPlayer target) {
		Step step = plan.poll();

		if (step != null) {
			step.begin(level, target);
		} else {
			cooldown = isSmall() ? 5 : 14;
			pose(isSmall() ? SoldierAnim.GUARD : SoldierAnim.IDLE);
		}
	}

	/** O vento da serra segura todo mundo dentro da paliçada até a luta acabar, e o corpo dele empurra quem encosta. */
	private void holdIn(ServerLevel level, List<ServerPlayer> players) {
		for (ServerPlayer player : players) {
			Vec3 offset = flat(player.position().subtract(home()));

			if (offset.length() > YARD - 0.9 && introduced && offset.length() > 0.1) {
				Vec3 in = offset.normalize().scale(-0.45);
				player.setDeltaMovement(in.x, Math.max(0.1, player.getDeltaMovement().y), in.z);
				player.syncVelocity = true;
				level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1, player.getZ(), 10, 0.4, 0.7, 0.4, 0.05);
			}

			shove(player, isSmall() ? husk() : position(), isSmall() ? 3.4 : 1.9);
		}
	}

	/** Ninguém atravessa o gigante andando. */
	private static void shove(ServerPlayer player, Vec3 body, double wide) {
		Vec3 offset = flat(player.position().subtract(body));

		if (offset.length() < wide && player.getY() < body.y + 9) {
			Vec3 out = (offset.length() < 0.05 ? new Vec3(0, 0, 1) : offset.normalize()).scale(0.32);
			player.setDeltaMovement(out.x, player.getDeltaMovement().y, out.z);
			player.syncVelocity = true;
		}
	}

	private void ring(ServerLevel level, List<ServerPlayer> players) {
		if (ringAge > RING_TICKS) {
			return;
		}

		float radius = ringRadius(++ringAge);

		for (ServerPlayer player : players) {
			double distance = flat(player.position().subtract(ringAt)).length();

			if (Math.abs(distance - radius) < 0.9 && player.getY() < home().y + 0.5 && ringed.add(player.getUUID())) {
				player.damageCooldownTime = 0;

				if (damage(level, player, ATTACK, RING_DAMAGE)) {
					player.setDeltaMovement(player.getDeltaMovement().x, 0.55, player.getDeltaMovement().z);
					player.syncVelocity = true;
				}
			}
		}
	}

	private void quake(ServerLevel level, Vec3 at, float power) {
		entityData.set(QUAKE_AT, at.toVector3f());
		entityData.set(QUAKE_POWER, power);
		entityData.set(QUAKES, entityData.get(QUAKES) + 1);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()), at.x, at.y + 0.4, at.z,
				(int) (200 * power), 2.2 * power, 0.5, 2.2 * power, 0.35);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), at.x, at.y + 0.4, at.z,
				(int) (160 * power), 2.6 * power, 0.5, 2.6 * power, 0.3);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.4, at.z, (int) (16 * power), 1.8 * power, 0.2, 1.8 * power, 0.02);
		level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, (int) (14 * power), 0.8, 0.1, 0.8, 0);
	}

	// ---------- o gigante

	private void giant(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		int t = animTicks;
		Vec3 at = target.position();

		switch (anim()) {
			case IDLE, SLEEP -> {
				if (anim() == SoldierAnim.SLEEP) {
					pose(SoldierAnim.IDLE);
				}

				face(at, 5);

				if (!plan.isEmpty()) {
					next(level, target);
				} else if (!passive && --cooldown <= 0) {
					if (far(target) > 11.5) {
						walk(target);
					} else {
						attack(draw());
						next(level, target);
					}
				}
			}
			case WALK -> {
				face(at, 5);

				if (t % 17 == 12) {
					stomp(level, t / 17 % 2 == 0 ? 1.6 : -1.6);
				}

				if (t % 17 == 0) {
					if (far(target) < 10 || t >= 68) {
						attack(draw());
						next(level, target);
					} else {
						Vec3 way = flat(at.subtract(position()));
						move(inYard(position().add(way.normalize().scale(Math.min(3.1, way.length() - 7))), ROOM), t, t + 17);
					}
				}
			}
			case RAISE -> {
				aim(at, 6);

				if (t == 1) {
					sound(ModEntities.SOLDIER_CREAK, 2.4F, 0.8F);
					step(target, 2, 20, 2.6, 8);
				}

				if (t == 15) {
					stomp(level, 1.6);
				}

				if (t >= SoldierAnim.RAISE.length) {
					pose(SoldierAnim.HOLD);
					sound(ModEntities.SOLDIER_HOLD, 2.2F, 1);
				}
			}
			case HOLD -> {
				aim(at, 6);

				if (t % 4 == 0) {
					sound(ModEntities.SOLDIER_RATCHET, 1.3F, 0.8F + t * 0.02F);
				}

				if (t >= holdFor) {
					pose(SoldierAnim.STRIKE);
					sound(ModEntities.SOLDIER_BLADE, 2.8F, 1);
				}
			}
			case STRIKE -> {
				if (t <= 2) {
					aim(at, 9);
				}

				if (t == SoldierAnim.STRIKE_HIT) {
					slam(level, players, 1);
				}

				if (t == 34) {
					sound(ModEntities.SOLDIER_CREAK, 2, 1);
				}
			}
			case SWEEP -> sweepTick(level, players, target, t);
			case CHARGE -> chargeTick(level, players, target, t);
			case SPIN -> spinTick(level, players, target, t);
			default -> {
			}
		}

		if (!anim().loop && animTicks >= anim().length) {
			next(level, target);
		}
	}

	/** Um passo para a frente durante o golpe, sem chegar perto demais. */
	private void step(ServerPlayer target, int from, int to, double most, double keep) {
		Vec3 way = flat(target.position().subtract(position()));
		double length = Math.clamp(way.length() - keep, 0, most);
		move(inYard(position().add(way.length() < 0.1 ? Vec3.ZERO : way.normalize().scale(length)), ROOM), from, to);
	}

	private void stomp(ServerLevel level, double side) {
		Vec3 at = ahead(1.5, side);
		sound(ModEntities.SOLDIER_STEP, 2.6F, 0.95F + random.nextFloat() * 0.1F);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), at.x, at.y + 0.2, at.z, 40, 1, 0.2, 1, 0.15);
		level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.1, at.z, 8, 1, 0.05, 1, 0.03);
	}

	/** A pancada de frente: a lâmina inteira e o chão em volta da ponta. */
	private void slam(ServerLevel level, List<ServerPlayer> players, float power) {
		Vec3 tip = ahead(11.2, 1.2);

		for (ServerPlayer player : players) {
			double distance = far(player);
			double angle = side(player) * Mth.DEG_TO_RAD;
			double forward = Math.cos(angle) * distance, across = Math.sin(angle) * distance + 1.2;

			if (forward > 1.5 && forward < 14.8 && Math.abs(across) < 1.7 && player.getY() < home().y + 3) {
				strike(level, player, SLAM_DAMAGE, 1.1, 0.5);
			} else if (flat(player.position().subtract(tip)).length() < 4.4 && player.getY() < home().y + 0.5) {
				strike(level, player, SLAM_DAMAGE * 0.45F, 0.8, 0.5);
			}
		}

		quake(level, tip, power);
		sound(ModEntities.SOLDIER_IMPACT, 4, 1);
	}

	/** A lâmina passa por quem está no ângulo dela; rente ao chão pula-se, na altura da cabeça agacha-se. */
	private void blade(ServerLevel level, List<ServerPlayer> players, int t, boolean low, float amount) {
		double reach = SoldierBlade.reach(anim(), t) + 0.7;

		for (ServerPlayer player : players) {
			double distance = far(player);

			if (distance < 2.2 || distance > reach || !SoldierBlade.crosses(anim(), t, side(player), (float) Math.toDegrees(0.45 / distance))) {
				continue;
			}

			double high = player.getY() - home().y;

			if (low ? high < 0.45 : high > -1 && high < 3 && !player.isCrouching()) {
				strike(level, player, amount, 1.0, 0.42);
			}
		}
	}

	private void sweepTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t == 1) {
			step(target, 3, 15, 3, 8.5);
			sound(ModEntities.SOLDIER_CREAK, 2.2F, 0.9F);
			teach(level, 1, "message.sab.soldier_sweep");
		}

		if (t == 13) {
			stomp(level, 1.6);
		}

		if (t < 20) {
			face(target.position(), 6);
		} else if (t > SoldierAnim.LOW_TO && t < SoldierAnim.HIGH_FROM - 2) {
			face(target.position(), 4);
		} else if (t > SoldierAnim.HIGH_TO && t < 62) {
			aim(target.position(), 8);
		}

		if (t == 21) {
			sound(ModEntities.SOLDIER_BLADE, 2.6F, 0.9F);
			sound(ModEntities.SOLDIER_SCRAPE, 2.2F, 1);
		}

		if (t == 41) {
			sound(ModEntities.SOLDIER_RETURN, 2.6F, 1);
		}

		if (t >= SoldierAnim.LOW_FROM && t <= SoldierAnim.LOW_TO) {
			blade(level, players, t, true, LOW_DAMAGE);
			float[] tip = SoldierBlade.track(SoldierAnim.SWEEP)[t * SoldierBlade.PER_TICK];
			Vec3 at = ahead(tip[5] * 0.85, tip[3] * 0.85);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()), at.x, at.y + 0.2, at.z, 30, 1.2, 0.2, 1.2, 0.25);
			level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.1, at.z, 2, 0.6, 0, 0.6, 0);
		} else if (t >= SoldierAnim.HIGH_FROM && t <= SoldierAnim.HIGH_TO) {
			blade(level, players, t, false, HIGH_DAMAGE);
		} else if (t == SoldierAnim.SWEEP_HIT - 5) {
			sound(ModEntities.SOLDIER_BLADE, 2.8F, 1.1F);
		} else if (t == SoldierAnim.SWEEP_HIT) {
			slam(level, players, 0.9F);
		}
	}

	private void chargeTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t == 1) {
			sound(ModEntities.SOLDIER_CREAK, 2.4F, 0.7F);
			teach(level, 2, "message.sab.soldier_charge");
		}

		if (t < SoldierAnim.RUN_FROM) {
			face(target.position(), 7);
		}

		if (t == SoldierAnim.RUN_FROM - 1) {
			// sai de lado e fecha a curva em cima do jogador
			Vec3 to = lead(target, 20);
			Vec3 way = flat(to.subtract(position()));
			way = way.length() < 1 ? ahead(1, 0).subtract(position()) : way;
			Vec3 right = way.normalize().cross(new Vec3(0, 1, 0)).scale(random.nextBoolean() ? 1 : -1);
			Vec3 end = inYard(to, ROOM);
			move(position(), inYard(position().lerp(end, 0.55).add(right.scale(Math.min(6, way.length() * 0.45))), ROOM), end, t, SoldierAnim.RUN_TO - 8);
			sound(ModEntities.SOLDIER_ROAR, 2.2F, 1.15F);
		}

		if (t == SoldierAnim.RUN_MIDDLE) {
			Vec3 ahead = pathAt(t + 1).subtract(pathAt(t - 1));
			Vec3 to = lead(target, 10);
			Vec3 way = flat(to.subtract(position()));
			Vec3 end = inYard(to.add(way.length() < 0.5 ? Vec3.ZERO : way.normalize().scale(2.5)), ROOM + 1);
			Vec3 bend = ahead.length() < 0.05 ? position().lerp(end, 0.5) : position().add(flat(ahead).normalize().scale(end.distanceTo(position()) * 0.4));
			move(position(), bend, end, t, SoldierAnim.RUN_TO);
		}

		if (t >= SoldierAnim.RUN_FROM && t < SoldierAnim.RUN_TO) {
			Vec3 way = flat(pathAt(t + 1).subtract(pathAt(t)));

			if (way.length() > 0.02) {
				turnTo(Mth.approachDegrees(getYRot(), yawTo(position().add(way)), 14));
			}

			if ((t - SoldierAnim.RUN_FROM) % 7 == 5) {
				stomp(level, (t / 7) % 2 == 0 ? 1.6 : -1.6);
			}

			for (ServerPlayer player : players) {
				if (far(player) < 3.1 && player.getY() < home().y + 6 && strike(level, player, CHARGE_DAMAGE, 1.5, 0.55)) {
					sound(ModEntities.SOLDIER_SHOULDER, 2.6F, 1);
				}
			}
		}

		if (t == SoldierAnim.RUN_TO) {
			sound(ModEntities.SOLDIER_SCRAPE, 2.4F, 0.85F);
			Vec3 at = ahead(2, 0);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), at.x, at.y + 0.2, at.z, 90, 1.8, 0.3, 1.8, 0.3);
		}

		if (t >= SoldierAnim.TURN_FROM && t < SoldierAnim.SWIPE_FROM) {
			face(target.position(), 13);
		}

		if (t == SoldierAnim.SWIPE_FROM - 3) {
			sound(ModEntities.SOLDIER_RETURN, 2.8F, 0.85F);
		}

		if (t >= SoldierAnim.SWIPE_FROM && t <= SoldierAnim.SWIPE_TO) {
			blade(level, players, t, true, SWIPE_DAMAGE);
		}

		if (t == SoldierAnim.SWIPE_TO) {
			float[] tip = SoldierBlade.track(SoldierAnim.CHARGE)[t * SoldierBlade.PER_TICK];
			quake(level, ahead(tip[5] * 0.8, tip[3] * 0.8), 0.6F);
			sound(ModEntities.SOLDIER_IMPACT, 3, 1.15F);
		}
	}

	private void spinTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t == 1) {
			sound(ModEntities.SOLDIER_HOLD, 2.4F, 0.8F);
			teach(level, 3, "message.sab.soldier_spin");
		}

		if (t < 24) {
			face(target.position(), 6);

			if (t % 4 == 0) {
				sound(ModEntities.SOLDIER_RATCHET, 1.6F, 0.7F + t * 0.02F);
			}
		}

		if (t == 25 || t == 46 || t == 66) {
			Vec3 way = flat(target.position().subtract(position()));
			double length = Math.clamp(way.length() - 4.5, 0, t == 25 ? 3.5 : 4.5);
			move(inYard(position().add(way.length() < 0.1 ? Vec3.ZERO : way.normalize().scale(length)), ROOM), t, t + 20);
		}

		if (t >= SoldierAnim.SPIN_FROM && t <= SoldierAnim.SPIN_TO) {
			blade(level, players, t, true, SPIN_DAMAGE);

			if (t % 3 == 0) {
				double angle = random.nextDouble() * Math.PI * 2, r = 4 + random.nextDouble() * 9;
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), getX() + Math.cos(angle) * r,
						getY() + 0.3, getZ() + Math.sin(angle) * r, 20, 1, 0.2, 1, 0.25);
			}
		}

		for (int i = 0; i < SPINS.length; i++) {
			if (t == SPINS[i]) {
				sound(i % 2 == 0 ? ModEntities.SOLDIER_BLADE : ModEntities.SOLDIER_RETURN, 2.6F, 0.9F + i * 0.1F);
			}
		}

		if (t > SoldierAnim.SPIN_TO && t < SoldierAnim.SPIN_HIT - 3) {
			aim(target.position(), 12);
		}

		if (t == SoldierAnim.SPIN_HIT - 5) {
			sound(ModEntities.SOLDIER_ROAR, 3, 1);
			sound(ModEntities.SOLDIER_BLADE, 2.8F, 0.9F);
		}

		if (t == SoldierAnim.SPIN_HIT) {
			ringed.clear();
			slam(level, players, 1.15F);
			ringAt = ahead(4, 0);
			ringAge = 0;
			entityData.set(RING_AT, ringAt.toVector3f());
			entityData.set(RINGS, entityData.get(RINGS) + 1);
			sound(ModEntities.SOLDIER_RING, 3.4F, 1);
		}
	}

	/** Quando cada volta começa. */
	private static final int[] SPINS = { 27, 45, 62, 75, 84 };

	public Vec3 ringAt() {
		return get(RING_AT);
	}

	private void walk(ServerPlayer target) {
		pose(SoldierAnim.WALK);
		Vec3 way = flat(target.position().subtract(position()));
		move(inYard(position().add(way.normalize().scale(Math.min(3.1, way.length() - 7))), ROOM), 0, 17);
	}

	/** Os quatro golpes saem em ordem sorteada, e nenhum volta antes de todos aparecerem. */
	private int draw() {
		if (bag.isEmpty()) {
			bag.addAll(List.of(0, 1, 2, 3));
			java.util.Collections.shuffle(bag, new java.util.Random(random.nextLong()));

			if (bag.get(0) == last) {
				java.util.Collections.swap(bag, 0, 2);
			}
		}

		return bag.remove(0);
	}

	/** 0 Golpe Preso, 1 Vaivém, 2 Carga e Cotovelo, 3 Corda Solta. */
	private void attack(int pick) {
		last = pick;

		switch (pick) {
			case 0 -> {
				plan.add((level, target) -> {
					holdFor = 8 + random.nextInt(30);
					pose(SoldierAnim.RAISE);
					teach(level, 0, "message.sab.soldier_hold");
				});
			}
			case 1 -> plan.add((level, target) -> pose(SoldierAnim.SWEEP));
			case 2 -> plan.add((level, target) -> pose(SoldierAnim.CHARGE));
			default -> plan.add((level, target) -> pose(SoldierAnim.SPIN));
		}
	}

	// ---------- o soldadinho

	private void small(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		int t = animTicks;

		switch (anim()) {
			case GUARD -> {
				face(target.position(), 18);

				if (!plan.isEmpty()) {
					next(level, target);
				} else if (!passive && --cooldown <= 0) {
					sequence();
					next(level, target);
				}
			}
			case RUN -> {
				face(target.position(), 20);
				double left = far(target) - 5;

				if (t % 5 == 0) {
					sound(ModEntities.SOLDIER_TAP, 1, 1);
				}

				if (left <= 0.5 || t >= 30) {
					next(level, target);
				} else {
					Vec3 way = flat(target.position().subtract(position())).normalize();
					move(inYard(position().add(way.scale(Math.min(left, 0.5))), 22.5), t, t + 1);
				}
			}
			case BREATHE -> {
				if (t % 16 == 2) {
					sound(ModEntities.SOLDIER_BREATH, 1.5F, 1);
				}

				if (t == 4) {
					teach(level, 4, "message.sab.soldier_breathe");
				}

				if (t >= restFor) {
					next(level, target);
				}
			}
			case LISTEN -> {
				if (t % 6 == 0) {
					level.sendParticles(ParticleTypes.NOTE, getX(), getY() + 2.6, getZ(), 1, 0.5, 0.2, 0.5, 1);
				}

				if (t >= LISTEN_TICKS) {
					pose(SoldierAnim.WAKE);
					sound(ModEntities.SOLDIER_WAKE, 2, 1);
				}
			}
			case WAKE -> face(target.position(), 25);
			case COMBO_A -> comboTick(level, players, target, t, DASH_A, CUT_A);
			case COMBO_B -> comboTick(level, players, target, t, DASH_B, CUT_B);
			case COMBO_C -> comboTick(level, players, target, t, DASH_C, CUT_C);
			default -> {
			}
		}

		if (!anim().loop && animTicks >= anim().length) {
			if (anim() == SoldierAnim.WAKE && plan.isEmpty() && !passive) {
				sequence();
			}

			next(level, target);
		}
	}

	/** Uma ou duas sequências e a pausa; com a vida no fim ele emenda mais e descansa menos. */
	private void sequence() {
		int chain = isFrantic() ? 2 : 1;

		for (int i = 0; i < chain; i++) {
			if (bag.isEmpty()) {
				bag.addAll(List.of(0, 1, 2));
				java.util.Collections.shuffle(bag, new java.util.Random(random.nextLong()));
			}

			int pick = bag.remove(0) % 3;
			SoldierAnim anim = pick == 0 ? SoldierAnim.COMBO_A : pick == 1 ? SoldierAnim.COMBO_B : SoldierAnim.COMBO_C;
			plan.add((level, target) -> {
				if (far(target) > 9) {
					pose(SoldierAnim.RUN);
					plan.addFirst((l, tgt) -> combo(anim));
				} else {
					combo(anim);
				}
			});
		}

		plan.add((level, target) -> breathe());
	}

	private void combo(SoldierAnim anim) {
		pose(anim);
		hit.clear();
	}

	private void breathe() {
		rests++;
		restFor = rests == 1 ? 44 : isFrantic() ? 27 : 34;
		pose(SoldierAnim.BREATHE);
	}

	private void comboTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t, Dash[] dashes, Map<Integer, Cut> cuts) {
		for (Dash dash : dashes) {
			if (t == dash.from) {
				dash(level, target, dash);
			}

			if (t > dash.from && t <= dash.to && t % 2 == 0) {
				level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.1, getZ(), 4, 0.2, 0.05, 0.2, 0.04);
			}
		}

		// acompanha o jogador até pouco antes de cada corte: depois disso dá para sair do lado
		boolean locked = cuts.keySet().stream().anyMatch(at -> t >= at - 3 && t <= at);

		if (!locked) {
			face(target.position(), 24);
		}

		Cut soon = cuts.get(t + 1);

		if (soon != null) {
			sound(soon == Cut.THRUST ? ModEntities.SOLDIER_THRUST : ModEntities.SOLDIER_CUT, 1.8F, 0.95F + random.nextFloat() * 0.1F);
		}

		Cut cut = cuts.get(t);

		if (cut == null) {
			return;
		}

		if (cut == Cut.DROP) {
			quake(level, position(), 0.3F);
			sound(ModEntities.SOLDIER_IMPACT, 1.6F, 1.5F);
		}

		for (ServerPlayer player : players) {
			double distance = far(player);
			float side = Math.abs(side(player));
			double high = player.getY() - home().y;
			boolean in = high < 2.1 && switch (cut) {
				case SLICE -> distance < 2.8 && (side < 72 || distance < 0.8);
				case CHOP -> distance < 2.9 && (side < 36 || distance < 0.8);
				case TURN -> distance < 3.0;
				case THRUST -> distance < 4.1 && side < Math.max(14, Math.toDegrees(Math.atan(0.75 / Math.max(0.5, distance))));
				case DROP -> distance < 3.1 && high < 0.6;
			};

			if (in) {
				strike(level, player, cut == Cut.THRUST ? THRUST_DAMAGE : cut == Cut.DROP ? DROP_DAMAGE : CUT_DAMAGE,
						cut == Cut.THRUST ? 0.9 : cut == Cut.DROP ? 0.7 : 0.22, cut == Cut.DROP ? 0.4 : 0.12);
			}
		}
	}

	private void dash(ServerLevel level, ServerPlayer target, Dash dash) {
		int ticks = dash.to - dash.from;
		Vec3 aim = lead(target, ticks);
		Vec3 way = flat(aim.subtract(position()));
		way = way.length() < 0.05 ? ahead(1, 0).subtract(position()) : way;
		Vec3 to;

		if (dash.most == -1) { // salta por cima e cai do lado do jogador
			Vec3 out = flat(position().subtract(target.position()));
			out = out.length() < 0.1 ? new Vec3(0, 0, 1) : out.normalize();
			to = target.position().add(out.yRot((random.nextBoolean() ? 1 : -1) * 1.5F).scale(5.5));
			sound(ModEntities.SOLDIER_LEAP, 1.4F, 1.1F);
		} else if (dash.most == -2) { // passa pelo jogador e para atrás dele
			to = position().add(way.normalize().scale(Math.min(way.length() + 2.4, 9)));
		} else {
			double keep = dash.to - dash.from >= 9 ? 0 : 1.8;
			to = position().add(way.normalize().scale(Math.clamp(way.length() - keep, 0, dash.most)));
		}

		sound(ModEntities.SOLDIER_TAP, 1.2F, 1.05F);
		move(inYard(to, 22.5), dash.from, dash.to);
	}

	/** A Caixinha de Música tocou aqui perto. Só o soldadinho escuta. */
	public boolean listen(ServerLevel level) {
		if (!isSmall() || isInvulnerablePhase()) {
			return false;
		}

		plan.clear();
		pose(SoldierAnim.LISTEN);
		taught.add(5);
		return true;
	}

	// ---------- usados pelos testes

	/** 0 a 3: golpes do gigante; 10 a 12: sequências do soldadinho; 13: pausa. */
	public void perform(ServerLevel level, int number, ServerPlayer target) {
		plan.clear();
		hit.clear();

		if (number >= 10) {
			plan.add(number == 13 ? (l, t) -> breathe() : (l, t) -> combo(SoldierAnim.values()[SoldierAnim.COMBO_A.ordinal() + number - 10]));
		} else {
			attack(number);
		}

		next(level, target);
	}

	public void setHold(int ticks) {
		holdFor = ticks;
	}

	public void place(Vec3 at, float yaw) {
		clear();
		stay(at);
		turnTo(yaw);
		play(isSmall() ? SoldierAnim.GUARD : SoldierAnim.IDLE);
	}

	/** Vai direto para a fase. */
	public void skipTo(int phase) {
		introduced = true;
		seen = true;
		clear();

		if (phase == 1) {
			entityData.set(SMALL, false);
			setHealth(getMaxHealth());
			stay(home());
			play(SoldierAnim.IDLE);
		} else {
			entityData.set(HUSK, home().add(LAST_KNEEL).toVector3f());
			emerge();
			setHealth(getMaxHealth() / 2);
		}

		cooldown = 10;
	}

	// ---------- cenas

	private void introduce(ServerLevel level, ServerPlayer finder) {
		introduced = true;
		clear();
		stay(home());
		turnTo(0);

		if (seen) {
			// da segunda vez ele já se levanta lutando
			sound(ModEntities.SOLDIER_ROAR, 3.5F, 1);
			sound(ModEntities.SOLDIER_WAKES, 2, 1.3F);
			cooldown = 30;
			play(SoldierAnim.IDLE);
			return;
		}

		seen = true;
		Vec3 front = new Vec3(-1.7, 0, 10);
		Vec3 spot = home().add(front);
		finder.stopRiding();
		finder.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), 180, 0, true);
		FerreiroEntity.gather(level, finder, front, 0);
		play(SoldierAnim.INTRO);
	}

	private void introTick(ServerLevel level, int t) {
		for (int at : new int[] { 21, 30, 40 }) {
			if (t == at) {
				sound(ModEntities.SOLDIER_RATCHET, 2.6F, 0.8F);
			}
		}

		if (t == 28) {
			level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 5, getZ() + 3.4, 12, 0.3, 0.3, 0.1, 0);
		}

		if (t == SoldierAnim.EYES) {
			sound(ModEntities.SOLDIER_WAKES, 3.2F, 1);
		}

		if (t > SoldierAnim.STAND && t < 100 && t % 4 == 0) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), getX(), getY() + 9, getZ(), 30, 2, 1.5, 1.5, 0.05);
		}

		if (t == 107) {
			sound(ModEntities.SOLDIER_SCRAPE, 2.4F, 0.9F);
			sound(ModEntities.SOLDIER_CREAK, 2.4F, 0.8F);
		}

		if (t == SoldierAnim.STOMP) {
			stomp(level, 1.6);
			quake(level, ahead(3, 1.6), 0.5F);
			sound(ModEntities.SOLDIER_IMPACT, 2.4F, 0.8F);
		}

		if (t == SoldierAnim.STOMP + 9) {
			sound(ModEntities.SOLDIER_ROAR, 4, 1);
		}
	}

	/** Metade da vida: o gigante vai para o fundo do pátio, ajoelha e o peito arrebenta. */
	private void burst(ServerLevel level) {
		clear();
		setHealth(getMaxHealth() / 2);
		stay(home().add(LAST_KNEEL));
		turnTo(0);
		play(SoldierAnim.BREAK);
		List<ServerPlayer> players = fighters(level);

		if (!players.isEmpty()) {
			ServerPlayer first = players.get(0);
			Vec3 front = new Vec3(1.4, 0, 14.6);
			Vec3 spot = position().add(front);
			first.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), 180, 0, true);
			FerreiroEntity.gather(level, first, front, 0);
		}
	}

	private void burstTick(ServerLevel level, int t) {
		Vec3 chest = position().add(0, 5.1, 3.4);

		if (t == 1) {
			sound(ModEntities.SOLDIER_HURT, 3, 0.8F);
			sound(ModEntities.SOLDIER_CREAK, 3, 0.7F);
		}

		if (t == SoldierAnim.KNEEL) {
			quake(level, position().add(0, 0, 3), 0.6F);
			sound(ModEntities.SOLDIER_IMPACT, 3, 0.9F);
		}

		for (int i = 0; i < 5; i++) {
			if (t == 41 + i * 3) {
				sound(ModEntities.SOLDIER_KNOCK, 2 + i * 0.3F, 0.9F + i * 0.05F);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState()), chest.x, chest.y, chest.z, 10, 0.5, 0.5, 0.2, 0.1);
			}
		}

		if (t == SoldierAnim.CRACK || t == SoldierAnim.LEAP) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState()), chest.x, chest.y, chest.z, 260, 0.9, 0.9, 0.6, 0.5);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SPRUCE_PLANKS.defaultBlockState()), chest.x, chest.y, chest.z, 160, 0.9, 0.9, 0.6, 0.5);
			level.sendParticles(ParticleTypes.LAVA, chest.x, chest.y, chest.z, 30, 0.6, 0.6, 0.3, 0);
			level.sendParticles(ParticleTypes.FLAME, chest.x, chest.y, chest.z, 60, 0.6, 0.6, 0.3, 0.12);
		}

		if (t == SoldierAnim.CRACK) {
			sound(ModEntities.SOLDIER_BREAK, 4, 1);
		}

		if (t == SoldierAnim.LEAP) {
			sound(ModEntities.SOLDIER_LEAP, 2.4F, 0.9F);
		}

		if (t == SoldierAnim.LAND) {
			Vec3 at = position().add(0, 0, SoldierAnim.LANDS);
			level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.1, at.z, 9, 0.7, 0.05, 0.7, 0.03);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), at.x, at.y + 0.2, at.z, 60, 0.8, 0.1, 0.8, 0.2);
			soundAt(at, ModEntities.SOLDIER_WOOD, 2, 1);
			soundAt(at, ModEntities.SOLDIER_TAP, 2, 0.9F);
		}

		if (t == 100) {
			soundAt(position().add(0, 0, SoldierAnim.LANDS), ModEntities.SOLDIER_WAKE, 2.2F, 1);
		}
	}

	/** O soldadinho assume a luta; o corpo do gigante fica ajoelhado no fundo. */
	private void emerge() {
		if (anim() == SoldierAnim.BREAK) {
			entityData.set(HUSK, position().toVector3f());
		}

		entityData.set(SMALL, true);
		refreshDimensions();
		stay(husk().add(0, 0, SoldierAnim.LANDS));
		turnTo(0);
		play(SoldierAnim.GUARD);
		cooldown = 12;
		rests = 0;
		bag.clear();
		plan.clear();

		if (level() instanceof ServerLevel level) {
			for (ServerPlayer player : fighters(level)) {
				if (player.getInventory().contains(new ItemStack(ModItems.MUSIC_BOX)) && taught.add(5)) {
					player.sendOverlayMessage(Component.translatable("message.sab.soldier_box"));
				}
			}
		}
	}

	// ---------- o fim

	private void finish(ServerLevel level) {
		clear();
		setHealth(1);
		removeAllEffects();
		stay(husk().add(0, 0, SoldierAnim.RESTS));
		turnTo(0);
		play(SoldierAnim.DEATH);
		sound(ModEntities.SOLDIER_WOOD, 2.4F, 0.8F);
	}

	private void ending(ServerLevel level, List<ServerPlayer> players) {
		int t = ++animTicks;
		setPos(pathAt(t));
		players.forEach(player -> shove(player, husk(), 3.4));

		switch (anim()) {
			case DEATH -> {
				if (t == 8 || t == 30) {
					sound(ModEntities.SOLDIER_BREATH, 2, 0.8F);
				}

				if (t > 66 && t < 112 && (t - 66) % 9 == 6) {
					sound(ModEntities.SOLDIER_TAP, 1.6F, t % 2 == 0 ? 0.8F : 1);
				}

				if (t == 158) {
					sound(ModEntities.SOLDIER_SALUTE, 2.4F, 1);
				}

				if (t >= SoldierAnim.DEATH.length) {
					waiting = 0;
					play(SoldierAnim.ATTENTION);
				}
			}
			case ATTENTION -> {
				if (waiting++ % 50 == 4) {
					for (ServerPlayer player : players) {
						player.sendOverlayMessage(Component.translatable("message.sab.soldier_order"));
					}
				}

				// ninguém deu a ordem: depois de um minuto ele entende sozinho
				if (waiting > 1200) {
					dismiss(level);
				}
			}
			case REST -> {
				if (t == SoldierAnim.SIT) {
					sound(ModEntities.SOLDIER_SIT, 2, 1);
				}

				if (t == 92 || t == 112 || t == 130) {
					sound(ModEntities.SOLDIER_TICK, 1.6F, t == 92 ? 1 : t == 112 ? 0.9F : 0.75F);
				}

				if (t > 60) {
					level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 7, getZ(), 6, 7, 1.5, 7, 0.01);
				}

				if (t == SoldierAnim.GIFT) {
					reward(level);
				}

				if (t >= SoldierAnim.REST.length) {
					play(SoldierAnim.RESTING);
				}
			}
			default -> {
				if (!dropped) {
					reward(level);
				}
			}
		}
	}

	@Override
	protected InteractionResult mobInteract(Player who, InteractionHand hand) {
		if (anim() != SoldierAnim.ATTENTION) {
			return super.mobInteract(who, hand);
		}

		if (level() instanceof ServerLevel level) {
			dismiss(level);
		}

		return InteractionResult.SUCCESS;
	}

	/** "Pode descansar." */
	public void dismiss(ServerLevel level) {
		// quem deu a ordem assiste de lado, sem ficar na frente da câmera
		List<ServerPlayer> players = fighters(level);

		if (!players.isEmpty()) {
			ServerPlayer first = players.get(0);
			Vec3 front = new Vec3(-3.7, 0, 9.4);
			Vec3 spot = husk().add(front);
			first.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), -130, 8, true);
			FerreiroEntity.gather(level, first, front, 50);
		}

		play(SoldierAnim.REST);
		sound(ModEntities.SOLDIER_ATEASE, 3, 1);
	}

	private void reward(ServerLevel level) {
		if (dropped) {
			return;
		}

		dropped = true;
		Vec3 back = position();
		setPos(back.add(0, 0, 2.2));
		scatter(level, new ItemStack(ModItems.SOLDIER_HEART), participants, 1, 0.03);
		scatter(level, new ItemStack(ModItems.SOLDIER_BUGLE), participants, 1, 0.03);
		setPos(back);
		sound(ModEntities.SOLDIER_GIFT, 2.4F, 1);
		ExperienceOrb.award(level, back.add(0, 1, 3), SoldierYard.win(level) ? FIRST_XP : NEXT_XP);
	}

	// ---------- salvar

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Anchor", BlockPos.CODEC, anchor());
		output.putBoolean("Small", isSmall());
		output.store("Husk", Vec3.CODEC, husk());
		output.putInt("Participants", participants);
		output.putBoolean("Introduced", introduced);
		output.putBoolean("Seen", seen);
		output.putBoolean("Dropped", dropped);
		output.putInt("Ending", !isOver() ? 0 : anim() == SoldierAnim.DEATH || anim() == SoldierAnim.ATTENTION ? 1 : 2);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setAnchor(input.read("Anchor", BlockPos.CODEC).orElse(blockPosition()));
		entityData.set(SMALL, input.getBooleanOr("Small", false));
		entityData.set(HUSK, input.read("Husk", Vec3.CODEC).orElse(home().add(LAST_KNEEL)).toVector3f());
		refreshDimensions();
		participants = input.getIntOr("Participants", 1);
		introduced = input.getBooleanOr("Introduced", false);
		seen = input.getBooleanOr("Seen", introduced);
		dropped = input.getBooleanOr("Dropped", false);
		int ending = input.getIntOr("Ending", 0);
		stay(ending > 0 ? husk().add(0, 0, SoldierAnim.RESTS) : introduced ? position() : home());
		play(ending == 1 ? SoldierAnim.ATTENTION : ending == 2 ? SoldierAnim.RESTING : isSmall() ? SoldierAnim.GUARD
				: introduced ? SoldierAnim.IDLE : SoldierAnim.SLEEP);
	}
}
