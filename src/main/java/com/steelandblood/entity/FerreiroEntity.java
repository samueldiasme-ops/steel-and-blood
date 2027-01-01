package com.steelandblood.entity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.block.SwordStandBlock;
import com.steelandblood.item.ModItems;

/**
 * O Ferreiro Caído. Fase 1: acorrentado (anda até 15 blocos), chute e martelada.
 * Fase 2 (metade da vida): quebra as correntes; martelada no chão, giro duplo e puxão.
 * Danos em pontos de vida (2 pontos = 1 coração).
 */
public class FerreiroEntity extends PathfinderMob implements FilmedBoss {
	/** Tamanho em relação ao modelo original: meio bloco mais alto. */
	public static final float SCALE = 1.15F;
	/** Todos os golpes tiram 15% a mais do que na primeira versão, mais a força geral dos chefes. */
	public static final float STRENGTH = 1.15F * FORCE;
	public static final float KICK_DAMAGE = 4 * STRENGTH;
	public static final float HAMMER_DAMAGE = 6 * STRENGTH;
	public static final float SLAM_DAMAGE = 6 * STRENGTH;
	public static final float SPIN_DAMAGE = Math.min(FilmedBoss.STRONGEST, 14 * STRENGTH);
	public static final float PULL_DAMAGE = 4 * STRENGTH;
	public static final float CHARGE_DAMAGE = 10 * STRENGTH;
	/** Brasa que acerta e brasa no chão (por segundo). */
	public static final float EMBER_DAMAGE = 4 * STRENGTH;
	public static final float EMBER_FLOOR_DAMAGE = 2 * STRENGTH;
	public static final double EMBER_RADIUS = 2.7;
	private static final int EMBER_FLOOR_TICKS = 120;
	private static final double CHARGE_SPEED = 1.9;
	/** A esta distância ele alcança com o martelo. */
	private static final double CLOSE = 5.5 * SCALE;
	/** De onde os outros jogadores são trazidos para assistir à apresentação. */
	private static final double GATHER_RANGE = 400;
	public static final float HEAD_MULTIPLIER = 1.5F;
	public static final double CHAIN_LENGTH = 15;
	/** Até onde um jogador conta como participante da luta. */
	private static final double FIGHT_RANGE = 36;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(FerreiroEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> CHAINED =
			SynchedEntityData.defineId(FerreiroEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<BlockPos> ANCHOR =
			SynchedEntityData.defineId(FerreiroEntity.class, EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<Integer> PULLED =
			SynchedEntityData.defineId(FerreiroEntity.class, EntityDataSerializers.INT);

	/** Música da luta: 0 parada, 1 fase 1, 2 fase 2, 3 final. */
	private static final EntityDataAccessor<Integer> SONG =
			SynchedEntityData.defineId(FerreiroEntity.class, EntityDataSerializers.INT);

	/** Onde as brasas caem. */
	private static final EntityDataAccessor<Vector3fc> EMBER_AT =
			SynchedEntityData.defineId(FerreiroEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Boolean> EMBER_FLOOR =
			SynchedEntityData.defineId(FerreiroEntity.class, EntityDataSerializers.BOOLEAN);

	private static final ResourceKey<DamageType> ATTACK =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("ferreiro"));

	// servidor
	private int animTicks;
	/** Sobra de tempo: os golpes andam mais de um tick de animação por tick do jogo. */
	private float beats;
	private int cooldown = 40;
	private int participants = 1;
	private int alone;
	private boolean phaseTwo;
	private boolean dropped;
	private final Set<UUID> hit = new HashSet<>();
	private ServerPlayer pulled;
	private Vec3 pullFrom;
	/** Só para os testes: não escolhe ataques sozinho. */
	private boolean passive;
	private int lastGroan = -100;
	/** Quantos golpes pegaram na cabeça (os testes conferem). */
	private int headshots;

	private boolean introduced;
	private boolean gateShut;
	private int emberFloor;
	/** Investidas que faltam: verdadeiro mira num jogador, falso vai para um lado qualquer. */
	private final Deque<Boolean> charges = new ArrayDeque<>();
	private boolean chargeNext;
	private ServerPlayer chargeTarget;
	private Vec3 chargeDirection = Vec3.ZERO;
	private Vec3 chargeFrom = Vec3.ZERO;
	private double chargeLength;
	private double chargeDone;
	private int chargesMade;

	// cliente
	private int clientAnimStart;
	private int clientFloorStart;

	public FerreiroEntity(EntityType<? extends FerreiroEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 400)
				.add(Attributes.MOVEMENT_SPEED, 0.23)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 48);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, 0);
		builder.define(CHAINED, true);
		builder.define(ANCHOR, BlockPos.ZERO);
		builder.define(PULLED, 0);
		builder.define(SONG, 0);
		builder.define(EMBER_AT, new Vector3f());
		builder.define(EMBER_FLOOR, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			clientAnimStart = tickCount;
		}

		if (EMBER_FLOOR.equals(key) && level().isClientSide()) {
			clientFloorStart = tickCount;
		}
	}

	// ---------- estado visível

	public BossAnim anim() {
		return BossAnim.values()[entityData.get(ANIM) & 0xFF];
	}

	@Override
	public float animTime(float partial) {
		return level().isClientSide() ? (tickCount - clientAnimStart + partial) * anim().pace : animTicks + partial;
	}

	@Override
	public boolean inIntro() {
		return anim() == BossAnim.INTRO;
	}

	public boolean isChained() {
		return entityData.get(CHAINED);
	}

	public int song() {
		return entityData.get(SONG);
	}

	/** Está dentro da arena (e não na caverna acima dela)? */
	private boolean inArena(ServerPlayer player) {
		Vec3 offset = player.position().subtract(Vec3.atBottomCenterOf(anchor()));
		return offset.horizontalDistance() <= 26 && Math.abs(offset.y) <= 10;
	}

	public BlockPos anchor() {
		return entityData.get(ANCHOR);
	}

	public int pulledId() {
		return entityData.get(PULLED);
	}

	public Vec3 emberAt() {
		return new Vec3(entityData.get(EMBER_AT));
	}

	/** Ticks desde que as brasas caíram, ou -1 se não há brasas no chão. */
	public float emberFloorTime(float partial) {
		return entityData.get(EMBER_FLOOR) ? tickCount - clientFloorStart + partial : -1;
	}

	/** Quantas investidas já fez (os testes conferem). */
	public int chargesMade() {
		return chargesMade;
	}

	public boolean isIntroduced() {
		return introduced;
	}

	@Override
	public boolean isShowing(Entity viewer, float partial) {
		return anim().isCutscene(animTime(partial)) && viewer.level() == level() && !viewer.isSpectator()
				&& viewer.position().distanceTo(Vec3.atBottomCenterOf(anchor())) <= 40;
	}

	/** Durante as cenas ninguém se machuca. */
	public static boolean isWatching(ServerPlayer player) {
		return player.level().getEntities(ModEntities.FERREIRO, boss -> boss.isShowing(player, 0)).size() > 0;
	}

	public void setAnchor(BlockPos pos) {
		entityData.set(ANCHOR, pos);
	}

	public void setPassive(boolean value) {
		passive = value;
	}

	public void play(BossAnim anim) {
		if (anim.loop && anim() == anim) {
			return;
		}

		// o contador faz o cliente perceber quando a mesma animação recomeça
		entityData.set(ANIM, ((entityData.get(ANIM) >> 8) + 1 << 8) | anim.ordinal());
		animTicks = 0;
		beats = 0;
		hit.clear();
	}

	// ---------- hitbox e dano recebido

	/** Caixa da cabeça no mundo, no quadro atual, sem o giro do corpo. */
	private AABB headBoxLocal() {
		return BossHeads.box(anim(), animTicks);
	}

	/** O trecho (no mundo) passa pela cabeça? */
	public boolean hitsHead(Vec3 from, Vec3 to) {
		float yaw = getYRot() * Mth.DEG_TO_RAD - BossHeads.yaw(anim(), animTicks) * Mth.DEG_TO_RAD;
		// leva o trecho para o referencial do modelo (olhando para +z)
		Vec3 a = from.subtract(position()).yRot(yaw).scale(1 / SCALE);
		Vec3 b = to.subtract(position()).yRot(yaw).scale(1 / SCALE);
		AABB head = headBoxLocal();
		return head.contains(a) || head.clip(a, b).isPresent();
	}

	private boolean isHeadshot(DamageSource source) {
		Entity direct = source.getDirectEntity();

		if (direct instanceof Projectile projectile) {
			Vec3 step = projectile.getDeltaMovement();
			return hitsHead(projectile.position().subtract(step), projectile.position().add(step.scale(1.5)));
		}

		if (direct instanceof ServerPlayer player) {
			Vec3 eye = player.getEyePosition();
			return hitsHead(eye, eye.add(player.getLookAngle().scale(7)));
		}

		return false;
	}

	public int headshots() {
		return headshots;
	}

	public boolean isInvulnerablePhase() {
		return anim() == BossAnim.ROAR || anim() == BossAnim.INTRO || anim().isDeath();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean command = source.getEntity() == null && source.getDirectEntity() == null;

		if (isInvulnerablePhase() && !command) {
			return false;
		}

		// ninguém tira vida dele antes da apresentação
		if (!introduced && !passive && !command) {
			if (source.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
				introduce(level, player);
			}

			return false;
		}

		boolean head = isHeadshot(source);
		boolean damaged = super.hurtServer(level, source, head ? amount * HEAD_MULTIPLIER : amount);

		if (damaged && head) {
			headshots++;
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 2.8 * SCALE, getZ(), 24, 0.5, 0.3, 0.5, 0.4);
			sound(SoundEvents.ANVIL_LAND, 0.4F, 1.8F);

			if (source.getEntity() instanceof ServerPlayer player) {
				player.sendOverlayMessage(Component.translatable("message.sab.headshot"));
			}
		}

		return damaged;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		// um gemido a cada 2 s no máximo, para não cansar
		if (tickCount - lastGroan < 40) {
			return null;
		}

		lastGroan = tickCount;
		return ModEntities.HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return null; // o som da queda vem na cena final
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == BossAnim.IDLE ? ModEntities.BREATHE : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 160;
	}

	@Override
	protected float getSoundVolume() {
		return 1.5F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		// os passos dele seguem a animação, não os blocos
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	// ---------- luta

	private List<ServerPlayer> fighters(ServerLevel level) {
		Vec3 center = Vec3.atBottomCenterOf(anchor());
		List<ServerPlayer> list = new ArrayList<>();

		for (ServerPlayer player : level.players()) {
			if (player.isAlive() && !player.isSpectator() && !player.isCreative()
					&& player.position().distanceTo(center) <= FIGHT_RANGE) {
				list.add(player);
			}
		}

		return list;
	}

	public static float healthFor(int players) {
		return switch (Math.max(1, players)) {
			case 1 -> 400;
			case 2 -> 600;
			case 3 -> 800;
			default -> 1000;
		};
	}

	private int interval() {
		// com a duração do golpe, dá uma pancada a cada 2 segundos
		return participants >= 3 ? 4 : participants == 2 ? 6 : 7;
	}

	/** Mais gente entrando aumenta a vida; alguém sair ou morrer não diminui. */
	private void scale(int players) {
		if (players > participants) {
			float extra = healthFor(players) - healthFor(participants);
			participants = players;
			getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(players));
			setHealth(getHealth() + extra);
		}
	}

	private void reset() {
		charges.clear();
		chargeNext = false;
		openGate();
		clearEmbers();
		participants = 1;
		phaseTwo = false;
		cooldown = 40;
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());
		entityData.set(CHAINED, true);
		entityData.set(PULLED, 0);
		pulled = null;
		removeAllEffects();
		Vec3 home = Vec3.atBottomCenterOf(anchor());
		teleportTo(home.x, home.y, home.z - 5);
		play(BossAnim.IDLE);
	}

	private void face(Vec3 target) {
		float yaw = (float) (Mth.atan2(target.z - getZ(), target.x - getX()) * Mth.RAD_TO_DEG) - 90;
		setYRot(Mth.approachDegrees(getYRot(), yaw, 14));
		yBodyRot = getYRot();
		yHeadRot = getYRot();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (isDeadOrDying()) {
			return;
		}

		List<ServerPlayer> players = fighters(level);
		scale(players.size());

		if (players.isEmpty()) {
			animTicks++;
			getNavigation().stop();
			play(BossAnim.IDLE);
			entityData.set(SONG, 0);

			// todos morreram ou saíram: depois de 10 s a luta recomeça
			if (++alone == 200 && (getHealth() < getMaxHealth() || participants > 1 || !isChained())) {
				reset();
			}

			return;
		}

		alone = 0;
		emberFloorTick(level, players);

		if (!passive && !introduced) {
			animTicks++;
			players.stream().filter(this::onFloor).findFirst().ifPresent(player -> introduce(level, player));

			if (!introduced) {
				return; // ainda não o encontraram: ele espera martelando
			}
		}

		if (introduced && !gateShut && players.stream().anyMatch(this::onFloor)) {
			shutGate(level);
		}

		if (!phaseTwo && getHealth() <= getMaxHealth() / 2) {
			phaseTwo = true;
			chargeNext = true;
			entityData.set(PULLED, 0);
			pulled = null;
			play(BossAnim.ROAR);
			entityData.set(SONG, 2);
		} else if (song() == 0 && anim() != BossAnim.INTRO && (getHealth() < getMaxHealth() || players.stream().anyMatch(this::inArena))) {
			// a música começa quando a luta começa
			entityData.set(SONG, phaseTwo ? 2 : 1);
		}

		ServerPlayer target = players.stream().min(Comparator.comparingDouble(this::distanceTo)).orElseThrow();
		beats += anim().pace;

		while (beats >= 1) {
			beats--;
			animTicks++;

			switch (anim()) {
				case IDLE, WALK -> chase(level, players, target);
				default -> attackTick(level, players, target);
			}
		}
	}

	private void footsteps() {
		if (anim() == BossAnim.WALK && animTicks % 12 == 0) {
			sound(ModEntities.STEP, 1.0F, 0.95F + random.nextFloat() * 0.1F);

			if (isChained() && animTicks % 24 == 0) {
				sound(ModEntities.CHAIN_DRAG, 1.0F, 1.0F);
			}
		}
	}

	private void chase(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		footsteps();
		ServerPlayer farthest = players.stream().max(Comparator.comparingDouble(this::distanceTo)).orElseThrow();
		double distance = distanceTo(target);

		if (cooldown > 0) {
			cooldown--;
		} else if (!passive) {
			BossAnim next = null;

			// sorteio: não dá para saber qual ataque vem
			int roll = random.nextInt(100);

			if (chargeNext || phaseTwo && (distance <= CLOSE ? roll < 25 : random.nextInt(60) == 0)) {
				startCharges();
				return;
			} else if (phaseTwo && distanceTo(farthest) > 15) {
				pull(farthest);
				return;
			} else if (phaseTwo && distance <= CLOSE) {
				next = roll < 45 ? BossAnim.SPIN : BossAnim.SLAM;
			} else if (!phaseTwo && distance <= CLOSE) {
				next = distance <= 4 * SCALE && roll < 45 ? BossAnim.KICK : BossAnim.HAMMER;
			} else if (!phaseTwo && (outOfReach(target) || random.nextInt(50) == 0)) {
				throwEmbers(players.get(random.nextInt(players.size())));
				return;
			}

			if (next != null) {
				begin(next, target);
				return;
			}
		}

		face(target.position());
		Vec3 goal = target.position();

		if (isChained()) {
			Vec3 home = Vec3.atBottomCenterOf(anchor());
			Vec3 offset = goal.subtract(home);
			double length = offset.horizontalDistance();

			if (length > CHAIN_LENGTH - 0.5) {
				goal = home.add(offset.scale((CHAIN_LENGTH - 0.5) / length));
			}
		}

		if (distance > 3.5 * SCALE && position().distanceTo(goal) > 1.0) {
			if (tickCount % 5 == 0 || getNavigation().isDone()) {
				getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0);
			}

			play(BossAnim.WALK);
		} else {
			getNavigation().stop();
			play(BossAnim.IDLE);
		}

		holdChain();
	}

	/** A corrente não deixa ele chegar perto desse jogador? */
	private boolean outOfReach(ServerPlayer player) {
		return player.position().subtract(Vec3.atBottomCenterOf(anchor())).horizontalDistance() > CHAIN_LENGTH + 4;
	}

	private void holdChain() {
		if (!isChained()) {
			return;
		}

		Vec3 home = Vec3.atBottomCenterOf(anchor());
		Vec3 offset = position().subtract(home);
		double length = offset.horizontalDistance();

		if (length > CHAIN_LENGTH) {
			setPos(home.x + offset.x / length * CHAIN_LENGTH, getY(), home.z + offset.z / length * CHAIN_LENGTH);
			getNavigation().stop();
		}
	}

	/** Começa um ataque agora (usado pela própria IA e pelos testes). */
	public void begin(BossAnim attack, ServerPlayer target) {
		getNavigation().stop();

		if (target != null) {
			float yaw = (float) (Mth.atan2(target.getZ() - getZ(), target.getX() - getX()) * Mth.RAD_TO_DEG) - 90;
			setYRot(yaw);
			yBodyRot = yaw;
			yHeadRot = yaw;
		}

		play(attack);

		switch (attack) {
			case KICK -> sound(ModEntities.KICK_SWING, 1.5F, 1.2F);
			case HAMMER, SLAM -> sound(ModEntities.HAMMER_SWING, 1.6F, 1.2F);
			case SPIN -> sound(ModEntities.SPIN_SOUND, 3.0F, attack.pace);
			default -> {
			}
		}
	}

	/** O puxão sempre acerta. */
	public void pull(ServerPlayer player) {
		begin(BossAnim.PULL, player);
		pulled = player;
		entityData.set(PULLED, player.getId());
	}

	private Vec3 look() {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
	}

	/** Ponto no chão à frente e ao lado, nas medidas do modelo original. */
	private Vec3 ahead(double forward, double side) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		forward *= SCALE;
		side *= SCALE;
		return position().add(-Mth.sin(yaw) * forward + Mth.cos(yaw) * side, 0,
				Mth.cos(yaw) * forward + Mth.sin(yaw) * side);
	}

	private boolean inFront(Entity entity, double range) {
		Vec3 to = entity.position().subtract(position()).multiply(1, 0, 1);
		Vec3 look = look();
		return to.length() <= range && (to.length() < 1.8 * SCALE || to.normalize().dot(look) > 0.45);
	}

	private boolean strike(ServerLevel level, ServerPlayer player, float damage) {
		return !hit.contains(player.getUUID()) && hit.add(player.getUUID())
				&& player.hurtServer(level, new DamageSource(level.registryAccess()
						.lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ATTACK), this), damage);
	}

	private void launch(ServerPlayer player, double speed, double up) {
		Vec3 away = player.position().subtract(position()).multiply(1, 0, 1);
		away = away.lengthSqr() < 0.01 ? look() : away.normalize();
		player.setDeltaMovement(away.x * speed, up, away.z * speed);
		player.syncVelocity = true;
	}

	private void sound(SoundEvent event, float volume, float pitch) {
		level().playSound(null, getX(), getY(), getZ(), event, SoundSource.HOSTILE, volume, pitch);
	}

	private void impact(ServerLevel level, Vec3 point, int size, SoundEvent noise) {
		level.sendParticles(ParticleTypes.EXPLOSION, point.x, point.y + 0.3, point.z, size, size * 0.3, 0.1, size * 0.3, 0);
		level.sendParticles(ParticleTypes.FLAME, point.x, point.y + 0.2, point.z, size * 25, size * 0.5, 0.2, size * 0.5, 0.08);
		level.playSound(null, point.x, point.y, point.z, noise, SoundSource.HOSTILE, 2.5F, 1.0F);
	}

	private void attackTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		BossAnim anim = anim();
		int t = animTicks;
		getNavigation().stop();

		switch (anim) {
			case KICK -> {
				if (t < 14) {
					face(target.position());
				}

				if (t == 20) {
					for (ServerPlayer player : players) {
						if (inFront(player, 5.0 * SCALE) && strike(level, player, KICK_DAMAGE)) {
							launch(player, 0.5, 0.3);
							sound(ModEntities.KICK_HIT, 1.8F, 1.0F);
						}
					}
				}
			}
			case HAMMER -> {
				if (t < 16) {
					face(target.position());
				}

				if (t == 23) {
					Vec3 point = ahead(3.6, 0.8);
					impact(level, point, 2, ModEntities.HAMMER_HIT);

					for (ServerPlayer player : players) {
						if ((player.position().distanceTo(point) <= 2.8 * SCALE || inFront(player, 3.5 * SCALE))
								&& strike(level, player, HAMMER_DAMAGE)) {
							player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), this);
						}
					}
				}
			}
			case SLAM -> {
				if (t < 14) {
					face(target.position());
				}

				if (t == 22) {
					Vec3 point = ahead(3.8, 0.6);
					impact(level, point, 5, ModEntities.SLAM_HIT);

					for (ServerPlayer player : players) {
						if (player.position().distanceTo(point) <= 5.0 * SCALE && strike(level, player, SLAM_DAMAGE)) {
							launch(player, 0.5, 0.45);
						}
					}
				}
			}
			case SPIN -> {
				if (t >= 30 && t <= 66) {
					level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 1.6, getZ(), 14, 2.8, 0.3, 2.8, 0.02);

					if (t == 32) {
						sound(ModEntities.SPIN_WIND, 2.0F, 1.0F);
					}
				}

				// duas voltas: cada jogador leva o dano uma vez
				if (t >= 36 && t <= 66) {
					for (ServerPlayer player : players) {
						if (player.distanceTo(this) <= CLOSE && strike(level, player, SPIN_DAMAGE)) {
							launch(player, 1.1, 0.6);
						}
					}
				}
			}
			case PULL -> pullTick(level, t);
			case INTRO -> introTick(level, t);
			case EMBER -> emberTick(level, players, t);
			case CHARGE_AIM, CHARGE_TURN -> {
				aimCharge(level, players, t);

				if (t >= anim.length) {
					launchCharge(level);
				}

				return;
			}
			case CHARGE_RUN -> {
				runCharge(level, players);
				return;
			}
			case DIZZY -> {
				if (t % 40 == 12 && t < 120) {
					sound(ModEntities.DAZED, 1.6F, 1.0F);
				}
			}
			case ROAR -> {
				if (t == 6) {
					sound(ModEntities.ROAR, 3.0F, 1.0F);
				}

				// o rangido começa antes: o estalo cai no instante em que a corrente some
				if (t == 14) {
					sound(ModEntities.CHAIN_BREAK, 2.5F, 1.0F);
				}

				if (t == 25) {
					entityData.set(CHAINED, false);
					level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.5, getZ(), 80, 1.5, 0.8, 1.5, 0.5);
				}
			}
			default -> {
			}
		}

		holdChain();

		if (t >= anim.length) {
			cooldown = anim == BossAnim.ROAR ? 20 : anim == BossAnim.INTRO || anim == BossAnim.DIZZY ? 30 : interval();
			entityData.set(PULLED, 0);
			pulled = null;
			play(BossAnim.IDLE);
		}
	}

	// ---------- apresentação

	/** Pisou no chão da arena? */
	private boolean onFloor(ServerPlayer player) {
		Vec3 offset = player.position().subtract(Vec3.atBottomCenterOf(anchor()));
		return Math.max(Math.abs(offset.x), Math.abs(offset.z)) <= 24.8 && Math.abs(offset.y) <= 3;
	}

	/** Começa a cena: todos vão para o lado de quem encontrou o Ferreiro e assistem juntos. */
	private void introduce(ServerLevel level, ServerPlayer finder) {
		introduced = true;
		Vec3 home = Vec3.atBottomCenterOf(anchor());
		Vec3 toFinder = finder.position().subtract(home).multiply(1, 0, 1);
		toFinder = toFinder.lengthSqr() < 1 ? new Vec3(0, 0, 1) : toFinder.normalize();
		Vec3 spot = home.add(toFinder.scale(4));
		float yaw = (float) (Mth.atan2(toFinder.z, toFinder.x) * Mth.RAD_TO_DEG) - 90;
		teleportTo(spot.x, spot.y, spot.z);
		turnTo(yaw);
		getNavigation().stop();
		gather(level, finder, toFinder, yaw);
		shutGate(level);
		play(BossAnim.INTRO);
	}

	/** Traz os outros jogadores para o lado de quem encontrou o chefe, virados para ele. */
	static void gather(ServerLevel level, ServerPlayer finder, Vec3 away, float yaw) {
		Vec3 toFinder = away.lengthSqr() < 1 ? new Vec3(0, 0, 1) : away.normalize();
		int place = 0;

		for (ServerPlayer player : level.players()) {
			if (player == finder || player.isSpectator() || !player.isAlive()
					|| player.distanceTo(finder) > GATHER_RANGE) {
				continue;
			}

			place++;
			double side = (place % 2 == 0 ? -1 : 1) * 1.5 * ((place + 1) / 2);
			Vec3 at = finder.position().add(-toFinder.z * side, 0, toFinder.x * side);

			if (!level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(at))) {
				at = finder.position();
			}

			player.stopRiding();
			player.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw + 180, 0, true);
		}
	}

	private void turnTo(float yaw) {
		setYRot(yaw);
		yBodyRot = yaw;
		yHeadRot = yaw;
	}

	private void introTick(ServerLevel level, int t) {
		if (t == 38) {
			sound(ModEntities.HAMMER_SWING, 1.2F, 0.8F);
		}

		if (t == 47) {
			Vec3 point = ahead(2.5, -1.4);
			crash(level, point, 1.2, ModEntities.SLAM_HIT);
			debris(level, point, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 60, 1.0);
		}

		if (t == 82) {
			sound(ModEntities.ROAR, 3.5F, 0.95F);
		}

		if (t == 115) {
			entityData.set(SONG, 1);
			sound(ModEntities.HAMMER_HIT, 2.0F, 0.6F);
		}

		if (t > 82 && t < 148) {
			level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.3, getZ(), 6, 3, 0.2, 3, 0.05);
		}
	}

	/** Pancada das cenas: poeira baixa e brasas, sem o clarão que tamparia a câmera. */
	private void crash(ServerLevel level, Vec3 point, double size, SoundEvent noise) {
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, point.x, point.y + 0.2, point.z, 16, size, 0.1, size, 0.02);
		level.sendParticles(ParticleTypes.LAVA, point.x, point.y + 0.2, point.z, 24, size * 0.6, 0.1, size * 0.6, 0);
		level.playSound(null, point.x, point.y, point.z, noise, SoundSource.HOSTILE, 2.5F, 1.0F);
	}

	private void debris(ServerLevel level, Vec3 at, BlockState state, int count, double spread) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y + 0.5, at.z, count, spread,
				0.5, spread, 0.25);
	}

	// ---------- portão e escada

	private void shutGate(ServerLevel level) {
		gateShut = true;

		if (com.steelandblood.world.ForgeGate.shut(level, anchor())) {
			sound(ModEntities.CHAIN_THROW, 2.0F, 0.7F);
		}
	}

	private void openGate() {
		gateShut = false;

		if (level() instanceof ServerLevel level) {
			com.steelandblood.world.ForgeGate.open(level, anchor());
		}
	}

	// ---------- brasas

	public void throwEmbers(ServerPlayer player) {
		begin(BossAnim.EMBER, player);
		chargeTarget = player;
	}

	private void emberTick(ServerLevel level, List<ServerPlayer> players, int t) {
		ServerPlayer target = chargeTarget;

		if (target != null && target.isAlive() && t < BossAnim.EMBER_THROW) {
			face(target.position());

			if (t == BossAnim.EMBER_THROW - 1) {
				// mira onde o jogador está agora: quem andar desvia
				Vec3 at = new Vec3(target.getX(), anchor().getY(), target.getZ());
				entityData.set(EMBER_AT, at.toVector3f());
			}
		}

		if (t == 30) {
			sound(SoundEvents.LAVA_AMBIENT, 2.0F, 0.7F);
			Vec3 grab = ahead(1.9, -1.4);
			level.sendParticles(ParticleTypes.LAVA, grab.x, grab.y + 0.2, grab.z, 14, 0.3, 0.1, 0.3, 0);
		}

		if (t == BossAnim.EMBER_THROW) {
			sound(SoundEvents.FIRECHARGE_USE, 2.0F, 0.6F);
		}

		if (t == BossAnim.EMBER_LAND) {
			Vec3 at = emberAt();
			impact(level, at, 2, SoundEvents.GENERIC_EXPLODE.value());
			entityData.set(EMBER_FLOOR, true);
			emberFloor = EMBER_FLOOR_TICKS;

			for (ServerPlayer player : players) {
				if (inEmbers(player) && strike(level, player, EMBER_DAMAGE)) {
					player.igniteForSeconds(1);
				}
			}
		}
	}

	private boolean inEmbers(ServerPlayer player) {
		Vec3 offset = player.position().subtract(emberAt());
		return offset.horizontalDistance() <= EMBER_RADIUS && offset.y > -1 && offset.y < 1.2;
	}

	private void emberFloorTick(ServerLevel level, List<ServerPlayer> players) {
		if (emberFloor <= 0) {
			return;
		}

		if (--emberFloor == 0) {
			clearEmbers();
			return;
		}

		Vec3 at = emberAt();
		level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.2, at.z, 3, 1.3, 0.1, 1.3, 0.02);

		if (emberFloor % 20 == 0) {
			level.playSound(null, at.x, at.y, at.z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.HOSTILE, 1.5F, 0.8F);

			for (ServerPlayer player : players) {
				if (inEmbers(player)) {
					player.hurtServer(level, new DamageSource(level.registryAccess()
							.lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ATTACK), this), EMBER_FLOOR_DAMAGE);
				}
			}
		}
	}

	private void clearEmbers() {
		emberFloor = 0;
		entityData.set(EMBER_FLOOR, false);
	}

	// ---------- investidas

	/** De 4 a 8 investidas; metade mira num jogador, em linha reta. */
	public void startCharges() {
		chargeNext = false;
		chargesMade = 0;
		charges.clear();
		int count = random.nextIntBetweenInclusive(4, 8);
		List<Boolean> plan = new ArrayList<>();

		for (int i = 0; i < count; i++) {
			plan.add(i < count / 2);
		}

		Collections.shuffle(plan, new Random(random.nextLong()));
		charges.addAll(plan);
		getNavigation().stop();
		sound(ModEntities.ROAR, 1.5F, 1.3F);
		play(BossAnim.CHARGE_AIM);
	}

	private void aimCharge(ServerLevel level, List<ServerPlayer> players, int t) {
		getNavigation().stop();
		boolean aimed = Boolean.TRUE.equals(charges.peek());

		if (t == 1) {
			chargeTarget = players.get(random.nextInt(players.size()));
			chargeDirection = aimed ? toward(chargeTarget) : randomDirection(level, players);
		}

		// a mira trava 8 ticks antes de correr: dá tempo de sair para o lado
		if (aimed && t <= 12 && chargeTarget != null && chargeTarget.isAlive()) {
			chargeDirection = toward(chargeTarget);
		}

		if (t >= 4) {
			float yaw = (float) (Mth.atan2(chargeDirection.z, chargeDirection.x) * Mth.RAD_TO_DEG) - 90;
			turnTo(Mth.approachDegrees(getYRot(), yaw, 24));
		}

		if (t % 6 == 0 && t >= 10) {
			sound(ModEntities.STEP, 1.2F, 1.2F);
			debris(level, position(), Blocks.BLACKSTONE.defaultBlockState(), 8, 0.6);
		}
	}

	private Vec3 toward(ServerPlayer player) {
		Vec3 to = player.position().subtract(position()).multiply(1, 0, 1);
		return to.lengthSqr() < 0.25 ? look() : to.normalize();
	}

	private Vec3 randomDirection(ServerLevel level, List<ServerPlayer> players) {
		Vec3 best = null;
		double longest = 0;

		for (int i = 0; i < 40; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			Vec3 way = new Vec3(Math.cos(angle), 0, Math.sin(angle));
			double length = freePath(level, way);
			boolean clear = players.stream().noneMatch(p -> distanceToPath(p.position(), position(), way, length) < 3.5);

			if (clear && length > 14) {
				return way;
			}

			if (length > longest) {
				longest = length;
				best = way;
			}
		}

		return best == null ? look() : best;
	}

	private static double distanceToPath(Vec3 point, Vec3 from, Vec3 way, double length) {
		double along = Math.clamp(point.subtract(from).multiply(1, 0, 1).dot(way), 0.0, Math.max(0, length));
		return point.subtract(from.add(way.scale(along))).horizontalDistance();
	}

	/** Quanto dá para correr nessa direção até bater numa parede. */
	private double freePath(ServerLevel level, Vec3 way) {
		AABB box = getBoundingBox().deflate(0.15, 0, 0.15).setMinY(getY() + 0.7);
		Vec3 home = Vec3.atBottomCenterOf(anchor());
		boolean free = false;

		for (double s = 0.5; s <= 60; s += 0.5) {
			Vec3 step = way.scale(s);
			Vec3 at = position().add(step);

			if (Math.max(Math.abs(at.x - home.x), Math.abs(at.z - home.z)) > 24.2) {
				return s - 0.5;
			}

			// o poste do meio não segura ele
			boolean open = at.subtract(home).horizontalDistance() < 2.8 || level.noCollision(this, box.move(step));

			if (open) {
				free = true;
			} else if (free || s > 3) {
				return s - 0.5;
			}
		}

		return 60;
	}

	private void launchCharge(ServerLevel level) {
		turnTo((float) (Mth.atan2(chargeDirection.z, chargeDirection.x) * Mth.RAD_TO_DEG) - 90);
		chargeFrom = position();
		chargeLength = Math.max(1, freePath(level, chargeDirection));
		chargeDone = 0;
		play(BossAnim.CHARGE_RUN);
		sound(ModEntities.HAMMER_SWING, 1.6F, 0.7F);
	}

	private void runCharge(ServerLevel level, List<ServerPlayer> players) {
		Vec3 before = position();
		double step = Math.min(CHARGE_SPEED, chargeLength - chargeDone);
		chargeDone += step;
		Vec3 now = chargeFrom.add(chargeDirection.scale(chargeDone));
		setPos(now.x, chargeFrom.y, now.z);
		setDeltaMovement(Vec3.ZERO);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, before.x, before.y + 0.3, before.z, 2, 0.6, 0.1, 0.6, 0.01);

		if (animTicks % 3 == 0) {
			sound(ModEntities.STEP, 1.4F, 1.1F);
		}

		for (ServerPlayer player : players) {
			if (Math.abs(player.getY() - getY()) < 3
					&& distanceToPath(player.position(), before, chargeDirection, step) <= 1.8 * SCALE
					&& strike(level, player, CHARGE_DAMAGE)) {
				// joga para o lado, para fora do caminho
				Vec3 offset = player.position().subtract(now);
				double side = offset.x * -chargeDirection.z + offset.z * chargeDirection.x >= 0 ? 1 : -1;
				player.setDeltaMovement(-chargeDirection.z * side * 0.9 + chargeDirection.x * 0.4, 0.45,
						chargeDirection.x * side * 0.9 + chargeDirection.z * 0.4);
				player.syncVelocity = true;
				sound(ModEntities.KICK_HIT, 2.0F, 0.8F);
			}
		}

		if (chargeDone >= chargeLength - 0.01) {
			Vec3 wall = now.add(chargeDirection.scale(1.6)).add(0, 1.4, 0);
			debris(level, wall, com.steelandblood.block.ModBlocks.FORGE_BRICKS.defaultBlockState(), 90, 0.7);
			level.sendParticles(ParticleTypes.EXPLOSION, wall.x, wall.y, wall.z, 3, 0.6, 0.6, 0.6, 0);
			sound(ModEntities.WALL, 3.0F, 1.0F);
			chargesMade++;
			charges.poll();
			play(charges.isEmpty() ? BossAnim.DIZZY : BossAnim.CHARGE_TURN);
		}
	}

	private void pullTick(ServerLevel level, int t) {
		if (pulled == null || !pulled.isAlive() || pulled.level() != level) {
			return;
		}

		face(pulled.position());

		if (t == 16) {
			sound(ModEntities.CHAIN_THROW, 2.0F, 1.0F);
		}

		if (t == 34) {
			sound(ModEntities.CHAIN_PULL, 2.5F, 1.0F);
		}

		if (t >= 36 && t <= 48) {
			if (t == 36) {
				pullFrom = pulled.position();
			}

			float r = (t - 36) / 12.0F;
			Vec3 end = ahead(3.2, 0);
			Vec3 at = pullFrom.lerp(end, Math.clamp(r, 0.0F, 1.0F));
			pulled.teleportTo(at.x, at.y + 2.4 * 4 * r * (1 - r), at.z);
			pulled.setDeltaMovement(Vec3.ZERO);
			pulled.fallDistance = 0;
		}

		if (t == 48) {
			strike(level, pulled, PULL_DAMAGE);
		}

		if (t == 52) {
			entityData.set(PULLED, 0);
		}
	}

	// ---------- morte e recompensas

	@Override
	public void die(DamageSource source) {
		if (level() instanceof ServerLevel server) {
			com.steelandblood.world.ForgeData.silence(server);
		}

		super.die(source);

		if (level() instanceof ServerLevel level) {
			entityData.set(PULLED, 0);
			entityData.set(CHAINED, false);
			clearEmbers();
			breakPost(level);
			play(BossAnim.DEATH_LOW);

			if (song() != 0) {
				entityData.set(SONG, 3);
			}
		}
	}

	/** O poste da corrente se desfaz: ele vai morrer no meio da arena. */
	private void breakPost(ServerLevel level) {
		if (!com.steelandblood.world.ForgeGate.isArena(level, anchor())) {
			return;
		}

		for (BlockPos pos : BlockPos.betweenClosed(anchor().offset(-1, 0, -1), anchor().offset(1, 2, 1))) {
			if (!level.getBlockState(pos).isAir()) {
				debris(level, Vec3.atCenterOf(pos), level.getBlockState(pos), 12, 0.3);
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			}
		}
	}

	private void reward(ServerLevel level) {
		if (dropped) {
			return;
		}

		dropped = true;
		scatter(level, new ItemStack(Items.DIAMOND), random.nextIntBetweenInclusive(15, 25));
		scatter(level, new ItemStack(Items.IRON_INGOT), random.nextIntBetweenInclusive(10, 40));
		scatter(level, new ItemStack(Items.GOLD_INGOT), random.nextIntBetweenInclusive(1, 5));
		scatter(level, new ItemStack(ModItems.FORGE_EYE), participants); // um por jogador

		// XP de 20 esqueletos, jogado do meio para fora, até uns 5 blocos
		Vec3 middle = ahead(2.1, 0).add(0, 0.8, 0);

		for (int i = 0; i < 40; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = 0.12 + random.nextDouble() * 0.28;
			ExperienceOrb orb = new ExperienceOrb(level, middle.x, middle.y, middle.z, i % 2 == 0 ? 3 : 2);
			orb.setDeltaMovement(Math.cos(angle) * speed, 0.3 + random.nextDouble() * 0.15, Math.sin(angle) * speed);
			level.addFreshEntity(orb);
		}

		// libera as espadas das paredes
		for (BlockPos pos : BlockPos.betweenClosed(anchor().offset(-28, -1, -28), anchor().offset(28, 8, 28))) {
			BlockState state = level.getBlockState(pos);

			if (state.getBlock() instanceof SwordStandBlock && state.getValue(SwordStandBlock.LOCKED)) {
				level.setBlock(pos, state.setValue(SwordStandBlock.LOCKED, false), 3);
			}
		}
	}

	private void scatter(ServerLevel level, ItemStack stack, int count) {
		int stacks = Math.min(count, 6);

		for (int i = 0; i < stacks; i++) {
			ItemStack part = stack.copyWithCount(count / stacks + (i < count % stacks ? 1 : 0));
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = 0.1 + random.nextDouble() * 0.2;
			Vec3 middle = ahead(2.1, 0);
			ItemEntity item = new ItemEntity(level, middle.x, middle.y + 1.2, middle.z, part,
					Math.cos(angle) * speed, 0.35, Math.sin(angle) * speed);
			item.setDefaultPickUpDelay();
			item.setGlowingTag(part.is(ModItems.FORGE_EYE));
			level.addFreshEntity(item);
		}
	}

	/**
	 * A morte: abaixa o martelo, caminha até o meio, bate no chão, a estalactite cai,
	 * a cabeça vai para um lado e o corpo tomba para a frente.
	 */
	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}

		if (!anim().isDeath()) {
			play(BossAnim.DEATH_LOW); // o mundo foi reaberto no meio da cena
		}

		animTicks++;
		setDeltaMovement(Vec3.ZERO);
		int t = animTicks;

		switch (anim()) {
			case DEATH_LOW -> {
				if (t >= BossAnim.DEATH_LOW.length) {
					chargeLength = position().subtract(Vec3.atBottomCenterOf(anchor())).horizontalDistance();
					play(BossAnim.DEATH_WALK);
				}
			}
			case DEATH_WALK -> deathWalk(level, t);
			default -> deathScene(level, t);
		}
	}

	private void deathWalk(ServerLevel level, int t) {
		Vec3 home = Vec3.atBottomCenterOf(anchor());
		Vec3 left = home.subtract(position()).multiply(1, 0, 1);
		// devagar; se estiver muito longe, no máximo 8 segundos
		double speed = Math.max(0.12, chargeLength / 160);

		if (left.horizontalDistance() <= speed) {
			setPos(home.x, home.y, home.z);
			play(BossAnim.DEATH_END);
			return;
		}

		Vec3 way = left.normalize();
		turnTo(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, 10));
		setPos(getX() + way.x * speed, home.y, getZ() + way.z * speed);

		// o martelo vem arrastando e soltando faíscas
		Vec3 tip = ahead(1.2, 1.4);
		level.sendParticles(ParticleTypes.LAVA, tip.x, tip.y + 0.1, tip.z, 1, 0.1, 0, 0.1, 0);
		level.sendParticles(ParticleTypes.CRIT, tip.x, tip.y + 0.1, tip.z, 3, 0.2, 0.05, 0.2, 0.1);

		if (t % 10 == 0) {
			sound(ModEntities.STEP, 1.0F, 0.8F);
		}

		if (t % 25 == 1) {
			sound(SoundEvents.GRINDSTONE_USE, 0.8F, 0.5F);
		}
	}

	private void deathScene(ServerLevel level, int t) {
		Vec3 neck = ahead(1.0, 0);
		BlockState stone = Blocks.DRIPSTONE_BLOCK.defaultBlockState();

		if (t == 28) {
			sound(ModEntities.ROAR, 2.0F, 0.8F);
		}

		if (t == BossAnim.DEATH_SLAM) {
			Vec3 point = ahead(4, 0.6);
			crash(level, point, 2, ModEntities.SLAM_HIT);
			debris(level, point, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 80, 1.4);
		}

		if (t == BossAnim.DEATH_SHAKE) {
			sound(ModEntities.STALACTITE, 3.0F, 1.0F);
		}

		if (t > BossAnim.DEATH_SHAKE && t < BossAnim.DEATH_FALL) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, stone), neck.x, neck.y + 9, neck.z, 6,
					2.0, 0.6, 2.0, 0);
		}

		if (t == BossAnim.DEATH_HIT) {
			debris(level, neck.add(0, 1.2, 0), stone, 220, 0.8);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, neck.x, neck.y + 1.4, neck.z, 14, 0.8, 0.4, 0.8, 0.03);
			sound(ModEntities.HAMMER_HIT, 3.0F, 0.6F);
			sound(ModEntities.DEATH, 2.5F, 1.0F);
		}

		if (t == BossAnim.DEATH_DOWN) {
			Vec3 chest = ahead(2.4, 0);
			debris(level, chest, Blocks.BLACKSTONE.defaultBlockState(), 60, 1.2);
			sound(ModEntities.WALL, 1.5F, 0.7F);
		}

		if (t == BossAnim.DEATH_DROP) {
			reward(level);
		}

		// a escada desce da varanda, degrau por degrau
		if (t >= 146 && t < 146 + 7 * 6 && (t - 146) % 6 == 0) {
			com.steelandblood.world.ForgeGate.lowerLadder(level, anchor(), (t - 146) / 6);
		}

		if (t >= BossAnim.DEATH_END.length) {
			Vec3 chest = ahead(2.1, 0);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, chest.x, chest.y + 0.6, chest.z, 90, 1.4, 0.5, 1.4, 0.02);
			reward(level);

			// a cena acabou e a escada desceu: o Metre Mei dá os parabéns
			for (ServerPlayer player : level.players()) {
				if (!player.isSpectator() && player.position().distanceTo(Vec3.atBottomCenterOf(anchor())) <= 40) {
					com.steelandblood.world.MeiCalls.callOnce(player, com.steelandblood.world.MeiCalls.VICTORY);
				}
			}

			remove(RemovalReason.KILLED);
		}
	}

	// ---------- salvar

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Anchor", BlockPos.CODEC, anchor());
		output.putBoolean("PhaseTwo", phaseTwo);
		output.putInt("Participants", participants);
		output.putBoolean("Introduced", introduced);
		output.putBoolean("Dropped", dropped);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		Optional<BlockPos> anchor = input.read("Anchor", BlockPos.CODEC);
		setAnchor(anchor.orElse(blockPosition()));
		phaseTwo = input.getBooleanOr("PhaseTwo", false);
		participants = input.getIntOr("Participants", 1);
		introduced = input.getBooleanOr("Introduced", false);
		dropped = input.getBooleanOr("Dropped", false);
		entityData.set(CHAINED, !phaseTwo);
	}
}
