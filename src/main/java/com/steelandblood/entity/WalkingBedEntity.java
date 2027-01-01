package com.steelandblood.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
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
import com.steelandblood.item.ModItems;
import com.steelandblood.world.BedArena;
import com.steelandblood.world.Morning;

/**
 * A Cama Andante, chefe da Noite sem Fim. Fase 1: pula em cima do jogador e se fecha para soltar
 * mãos do chão. Fase 2 (metade da vida): a cama quebra; porretes, cobertor e bocão.
 * Danos em pontos de vida (2 pontos = 1 coração).
 */
public class WalkingBedEntity extends PathfinderMob implements FilmedBoss {
	public static final float JUMP_DAMAGE = 8 * FilmedBoss.FORCE;
	public static final float HAND_DAMAGE = 4 * FilmedBoss.FORCE;
	public static final float CLUB_DAMAGE = 6 * FilmedBoss.FORCE;
	/** O bocão tira 5 corações: três mordidas e a cuspida. */
	public static final float CHEW_DAMAGE = 2 * FilmedBoss.FORCE;
	public static final float SPIT_DAMAGE = 4 * FilmedBoss.FORCE;
	/** A onda que corre pelo tapete depois de uma pancada forte: só pulando. */
	public static final float RING_DAMAGE = 4 * FilmedBoss.FORCE;
	public static final double RING_REACH = 10;
	private static final double RING_SPEED = 0.55;
	public static final float HEAD_MULTIPLIER = 1.5F;
	/** Raio do tapete onde a luta acontece. */
	public static final double RADIUS = 21;
	private static final double FIGHT_RANGE = 27;
	/** Quem fica além disto é arrastado pela sombra até a cama: não dá para lutar só de arco. */
	public static final double FAR = 8;
	private static final int SHADE_FIRST = 30;
	private static final int DARK_TICKS = 60;
	private static final int CHEW_TICKS = 48;
	private static final int[] CLUB_HITS = { 14, 31, 51 };
	private static final int[] WAVES = { 10, 30, 50, 70, 90 };
	private static final int HIDDEN_TICKS = 116;
	private static final String[] WOOL = { "blue", "cyan", "yellow", "purple", "red", "white" };

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(WalkingBedEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<BlockPos> ANCHOR =
			SynchedEntityData.defineId(WalkingBedEntity.class, EntityDataSerializers.BLOCK_POS);
	/** Onde ele vai cair, ou onde o cobertor vai chegar. */
	private static final EntityDataAccessor<Vector3fc> LAND =
			SynchedEntityData.defineId(WalkingBedEntity.class, EntityDataSerializers.VECTOR3);
	/** Jogador debaixo do cobertor. */
	private static final EntityDataAccessor<Integer> COVERED =
			SynchedEntityData.defineId(WalkingBedEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> SECOND =
			SynchedEntityData.defineId(WalkingBedEntity.class, EntityDataSerializers.BOOLEAN);

	/** Com um quarto da vida ele perde a cabeça: tudo mais rápido, e uma poça junto com os golpes. */
	private static final EntityDataAccessor<Boolean> FURY =
			SynchedEntityData.defineId(WalkingBedEntity.class, EntityDataSerializers.BOOLEAN);
	private static final float FURY_PACE = 1.2F;

	private static final ResourceKey<DamageType> ATTACK =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("cama_andante"));

	private static HeadTrack heads;

	// servidor
	private int animTicks;
	/** Sobra de tempo: os golpes andam mais de um tick de animação por tick do jogo. */
	private float beats;
	/** Espera até a próxima vez que a sombra ajuda. */
	private int shade = SHADE_FIRST;
	/** Pulos seguidos que faltam, um para cada jogador. */
	private int leaps;
	private ServerPlayer leapt;
	/** Pulos a mais no mesmo jogador, e botes a mais quando o bocão erra. */
	private int again;
	/** Neste golpe ele mira onde o jogador está, ou para onde está correndo? */
	private boolean guessing;
	private final List<Ring> rings = new ArrayList<>();
	private final java.util.Map<UUID, Vec3> lastSeen = new java.util.HashMap<>();
	private final java.util.Map<UUID, Vec3> running = new java.util.HashMap<>();
	private int cooldown = 30;
	private int participants = 1;
	private int alone;
	private boolean introduced;
	/** A apresentação já passou: quem morre e volta entra direto na luta. */
	private boolean seen;
	private boolean dropped;
	private boolean hidLast;
	/** Só para os testes: não escolhe ataques sozinho. */
	private boolean passive;
	private int headshots;
	private int lastGroan = -100;
	private final Set<UUID> hit = new HashSet<>();
	private Vec3 jumpFrom = Vec3.ZERO;
	private ServerPlayer covered;
	private int dark;
	private ServerPlayer swallowed;
	private boolean rescued;

	// cliente
	private int clientAnimStart;

	public WalkingBedEntity(EntityType<? extends WalkingBedEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 800)
				.add(Attributes.MOVEMENT_SPEED, 0.27)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 48);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, 0);
		builder.define(ANCHOR, BlockPos.ZERO);
		builder.define(LAND, new Vector3f());
		builder.define(COVERED, 0);
		builder.define(SECOND, false);
		builder.define(FURY, false);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			clientAnimStart = tickCount;
		}
	}

	// ---------- estado visível

	public BedAnim anim() {
		return BedAnim.values()[entityData.get(ANIM) & 0xFF];
	}

	@Override
	public float animTime(float partial) {
		return level().isClientSide() ? (tickCount - clientAnimStart + partial) * pace() : animTicks + partial;
	}

	private float pace() {
		return anim().pace * (isFurious() ? FURY_PACE : 1);
	}

	public boolean isFurious() {
		return entityData.get(FURY) && anim() != BedAnim.DEATH;
	}

	public BlockPos anchor() {
		return entityData.get(ANCHOR);
	}

	public void setAnchor(BlockPos pos) {
		entityData.set(ANCHOR, pos);
	}

	public Vec3 land() {
		return new Vec3(entityData.get(LAND));
	}

	public int coveredId() {
		return entityData.get(COVERED);
	}

	/** Trecho da música: 0 nada, 1 fase 1 (a caixinha já toca na cena de entrada), 2 fase 2, 3 final. */
	public int song() {
		return anim() == BedAnim.DEATH ? 3 : anim() == BedAnim.SLEEP ? 0 : isSecondPhase() ? 2 : 1;
	}

	public boolean isSecondPhase() {
		return entityData.get(SECOND);
	}

	public boolean isIntroduced() {
		return introduced;
	}

	public int headshots() {
		return headshots;
	}

	public void setPassive(boolean value) {
		passive = value;
	}

	@Override
	public boolean inIntro() {
		return anim() == BedAnim.INTRO;
	}

	@Override
	public boolean isShowing(Entity viewer, float partial) {
		return anim().isCutscene(animTime(partial)) && viewer.level() == level() && !viewer.isSpectator()
				&& viewer.position().distanceTo(Vec3.atBottomCenterOf(anchor())) <= 40;
	}

	/** Durante as cenas ninguém se machuca. */
	public static boolean isWatching(ServerPlayer player) {
		return !player.level().getEntities(ModEntities.WALKING_BED, boss -> boss.isShowing(player, 0)).isEmpty();
	}

	public void play(BedAnim anim) {
		if (anim.loop && anim() == anim) {
			return;
		}

		// o contador faz o cliente perceber quando a mesma animação recomeça
		entityData.set(ANIM, ((entityData.get(ANIM) >> 8) + 1 << 8) | anim.ordinal());
		animTicks = 0;
		beats = 0;
		hit.clear();
	}

	private BedAnim resting() {
		return !introduced && !passive ? BedAnim.SLEEP : isSecondPhase() ? BedAnim.IDLE2 : BedAnim.IDLE;
	}

	// ---------- dano recebido

	/** O trecho (no mundo) passa pela cabeça? */
	public boolean hitsHead(Vec3 from, Vec3 to) {
		if (heads == null) {
			heads = new HeadTrack("/sab_boss/cama_cabeca.txt", BedAnim.FILES);
		}

		AABB head = heads.box(anim().ordinal(), animTicks);

		if (head == null) {
			return false;
		}

		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 a = from.subtract(position()).yRot(yaw);
		Vec3 b = to.subtract(position()).yRot(yaw);
		return head.contains(a) || head.clip(a, b).isPresent();
	}

	private boolean isHeadshot(DamageSource source) {
		Entity direct = source.getDirectEntity();

		if (direct instanceof Projectile projectile) {
			Vec3 step = projectile.getDeltaMovement();
			return hitsHead(projectile.position().subtract(step), projectile.position().add(step.scale(1.5)));
		}

		if (direct instanceof ServerPlayer player && player != swallowed) {
			Vec3 eye = player.getEyePosition();
			return hitsHead(eye, eye.add(player.getLookAngle().scale(7)));
		}

		return false;
	}

	/** Fechado embaixo da cama, só a madeira leva a pancada. */
	public boolean isClosed() {
		return anim() == BedAnim.HIDDEN || anim() == BedAnim.HIDE && animTicks >= 14;
	}

	public boolean isInvulnerablePhase() {
		return isClosed() || anim() == BedAnim.INTRO || anim() == BedAnim.BREAK || anim() == BedAnim.DEATH;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean command = source.getEntity() == null && source.getDirectEntity() == null;

		if (isInvulnerablePhase() && !command) {
			if (isClosed() && source.getEntity() instanceof ServerPlayer) {
				sound(SoundEvents.SHIELD_BLOCK.value(), 1.0F, 0.7F);
				debris(level, position().add(0, 1, 0), Blocks.DARK_OAK_PLANKS.defaultBlockState(), 8, 0.8);
			}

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
			Vec3 face = ahead(2.6, 0);
			level.sendParticles(ParticleTypes.CRIT, face.x, face.y + 2, face.z, 24, 0.6, 0.4, 0.6, 0.4);
			sound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.5F, 1.6F);

			if (source.getEntity() instanceof ServerPlayer player) {
				player.sendOverlayMessage(Component.translatable("message.sab.headshot"));
			}
		}

		// quem está na boca é solto quando um amigo acerta ele
		if (damaged && swallowed != null && anim() == BedAnim.CHEW && source.getEntity() instanceof ServerPlayer friend
				&& friend != swallowed) {
			rescued = true;
		}

		return damaged;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if (tickCount - lastGroan < 40) {
			return null;
		}

		lastGroan = tickCount;
		return ModEntities.BED_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return null; // o som vem na cena final
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == BedAnim.SLEEP ? ModEntities.BED_LULLABY : anim() == resting() ? ModEntities.BED_CREAK : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 200;
	}

	@Override
	protected float getSoundVolume() {
		return 1.4F;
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

	List<ServerPlayer> fighters(ServerLevel level) {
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
			case 1 -> 800;
			case 2 -> 1200;
			case 3 -> 1600;
			default -> 2000;
		};
	}

	private int interval() {
		int wait = participants >= 3 ? 14 : participants == 2 ? 16 : 19;
		return isFurious() ? wait / 2 : wait;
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
		release();
		uncover();
		participants = 1;
		cooldown = 30;
		shade = SHADE_FIRST;
		leaps = 0;
		introduced = false;
		entityData.set(SECOND, false);
		entityData.set(FURY, false);
		again = 0;
		rings.clear();
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());
		removeAllEffects();
		Vec3 home = Vec3.atBottomCenterOf(anchor());
		teleportTo(home.x, home.y, home.z);
		play(BedAnim.SLEEP);

		if (level() instanceof ServerLevel level) {
			BedArena.lowerCrib(level, anchor());
		}
	}

	private void turnTo(float yaw) {
		setYRot(yaw);
		yBodyRot = yaw;
		yHeadRot = yaw;
	}

	private float yawTo(Vec3 target) {
		return (float) (Mth.atan2(target.z - getZ(), target.x - getX()) * Mth.RAD_TO_DEG) - 90;
	}

	private void face(Vec3 target, float step) {
		turnTo(Mth.approachDegrees(getYRot(), yawTo(target), step));
	}

	/** Ponto no chão a certa distância à frente e ao lado. */
	private Vec3 ahead(double forward, double side) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		return position().add(-Mth.sin(yaw) * forward + Mth.cos(yaw) * side, 0,
				Mth.cos(yaw) * forward + Mth.sin(yaw) * side);
	}

	/** Não deixa o ponto sair do tapete. */
	private Vec3 onRug(Vec3 point, double radius) {
		Vec3 home = Vec3.atBottomCenterOf(anchor());
		Vec3 offset = point.subtract(home).multiply(1, 0, 1);
		double length = offset.length();
		Vec3 flat = length > radius ? home.add(offset.scale(radius / length)) : home.add(offset);
		return new Vec3(flat.x, home.y, flat.z);
	}

	boolean damage(ServerLevel level, ServerPlayer player, float amount) {
		return player.hurtServer(level, new DamageSource(level.registryAccess()
				.lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ATTACK), this), amount);
	}

	/** Cada golpe pega cada jogador uma vez só. */
	private boolean strike(ServerLevel level, ServerPlayer player, float amount) {
		return !hit.contains(player.getUUID()) && hit.add(player.getUUID()) && damage(level, player, amount);
	}

	private void launch(ServerPlayer player, double speed, double up) {
		Vec3 away = player.position().subtract(position()).multiply(1, 0, 1);
		away = away.lengthSqr() < 0.01 ? ahead(1, 0).subtract(position()) : away.normalize();
		player.setDeltaMovement(away.x * speed, up, away.z * speed);
		player.syncVelocity = true;
	}

	private void sound(SoundEvent event, float volume, float pitch) {
		level().playSound(null, getX(), getY(), getZ(), event, SoundSource.HOSTILE, volume, pitch);
	}

	private void debris(ServerLevel level, Vec3 at, BlockState state, int count, double spread) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y + 0.3, at.z, count, spread, 0.3,
				spread, 0.2);
	}

	private void impact(ServerLevel level, Vec3 at, int count, double spread, SoundEvent noise, float volume) {
		debris(level, at, Blocks.DARK_OAK_PLANKS.defaultBlockState(), count, spread);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.2, at.z, count / 6, spread, 0.1, spread, 0.02);
		level.playSound(null, at.x, at.y, at.z, noise, SoundSource.HOSTILE, volume, 1.0F);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (isDeadOrDying()) {
			return;
		}

		List<ServerPlayer> players = fighters(level);

		if (introduced) {
			scale(players.size());
		}

		blanketTick();
		players.forEach(this::watchRun);

		if (players.isEmpty()) {
			animTicks++;
			getNavigation().stop();

			if (anim() != BedAnim.INTRO || animTicks >= BedAnim.INTRO.length) {
				release();
				play(resting());
			}

			// todos morreram ou saíram: depois de 5 s a grade abre e a luta recomeça
			if (++alone == 100 && introduced) {
				reset();
			}

			return;
		}

		alone = 0;

		if (!introduced && !passive) {
			animTicks++;
			play(BedAnim.SLEEP);
			players.stream().filter(this::nearBed).findFirst().ifPresent(player -> introduce(level, player));
			return;
		}

		if (anim() == BedAnim.SLEEP) {
			play(resting()); // o mundo foi reaberto no meio da luta
		}

		ServerPlayer target = players.stream().filter(player -> player != swallowed)
				.min(Comparator.comparingDouble(this::distanceTo)).orElse(players.get(0));

		if (!passive) {
			shadeTick(level, players, target);
		}

		ringTick(level, players);
		beats += pace();

		while (beats >= 1) {
			beats--;
			animTicks++;

			switch (anim()) {
				case IDLE, WALK, IDLE2, WALK2 -> chase(level, players, target);
				default -> attackTick(level, players, target);
			}
		}
	}

	/**
	 * A sombra trabalha junto com ele, seja qual for o golpe: arrasta para perto todos os que ficam longe e,
	 * quando há mais gente, abre poças debaixo dos amigos de quem ele está atacando.
	 */
	private void shadeTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		boolean busy = switch (anim()) {
			case INTRO, BREAK, HIDE, HIDDEN, SLEEP, DEATH -> true;
			default -> false;
		};

		if (busy || shade > 0 && --shade > 0) {
			return;
		}

		boolean attacking = anim() != BedAnim.WALK && anim() != BedAnim.WALK2 && anim() != resting();
		int opened = 0;

		for (ServerPlayer player : players) {
			if (player.isPassenger() || player == swallowed) {
				continue;
			}

			if (player.position().subtract(position()).horizontalDistance() > FAR) {
				drag(level, player);
				opened++;
			} else if (attacking && player != target) {
				hands(level, onRug(player.position(), RADIUS));
				opened++;
			}
		}

		if (opened > 0) {
			sound(ModEntities.BED_PUDDLE, 1.8F, 0.8F);
			shade = participants >= 2 ? 60 : 75;
		} else {
			shade = 5;
		}
	}

	/** A poça persegue o jogador, agarra e traz até a frente da cama. */
	public void drag(ServerLevel level, ServerPlayer player) {
		ShadowHandsEntity hands = ModEntities.SHADOW_HANDS.create(level, EntitySpawnReason.MOB_SUMMONED);
		hands.setBoss(this);
		hands.chase(player);
		hands.snapTo(player.getX(), player.getY(), player.getZ(), getYRot(), 0);
		level.addFreshEntity(hands);
	}

	/** Lugar no chão bem na frente dele, onde a sombra entrega quem arrastou. */
	Vec3 doorstep(Vec3 from) {
		Vec3 way = from.subtract(position()).multiply(1, 0, 1);
		way = way.lengthSqr() < 0.01 ? ahead(1, 0).subtract(position()) : way.normalize();
		return onRug(position().add(way.scale(3.6)), RADIUS - 1);
	}

	/** Chegou alguém arrastado: o próximo golpe vem logo. */
	void delivered() {
		cooldown = Math.min(cooldown, 4);
	}

	private void chase(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		if (!isSecondPhase() && getHealth() <= getMaxHealth() / 2) {
			getNavigation().stop();
			play(BedAnim.BREAK);
			return;
		}

		if (isSecondPhase() && !entityData.get(FURY) && getHealth() <= getMaxHealth() / 4) {
			entityData.set(FURY, true);
			play(BedAnim.IDLE);
			play(resting());
			sound(ModEntities.BED_ROAR, 3.5F, 1.25F);
			level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.2, getZ(), 90, 1.6, 0.8, 1.6, 0.25);
			cooldown = 14;
			return;
		}

		if (isFurious() && tickCount % 3 == 0) {
			level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.6, getZ(), 3, 1.3, 0.4, 1.3, 0.02);
		}

		if ((anim() == BedAnim.WALK || anim() == BedAnim.WALK2) && animTicks % 6 == 0) {
			sound(ModEntities.BED_STEP, 0.7F, 0.9F + random.nextFloat() * 0.25F);
		}

		double distance = distanceTo(target);

		if (cooldown > 0) {
			cooldown--;
		} else if (!passive && choose(players, target, distance)) {
			return;
		}

		face(target.position(), 12);

		if (distance > 4.6) {
			if (tickCount % 5 == 0 || getNavigation().isDone()) {
				Vec3 goal = onRug(target.position(), RADIUS - 3);
				// longe, ele dispara
				getNavigation().moveTo(goal.x, goal.y, goal.z, distance > FAR ? 1.9 : 1.25);
			}

			play(isSecondPhase() ? BedAnim.WALK2 : BedAnim.WALK);
		} else {
			getNavigation().stop();
			play(resting());
		}
	}

	/** Sorteio: não dá para saber qual ataque vem. */
	private boolean choose(List<ServerPlayer> players, ServerPlayer target, double distance) {
		int roll = random.nextInt(100);
		ServerPlayer anyone = players.get(random.nextInt(players.size()));

		if (!isSecondPhase()) {
			hidLast = !hidLast && roll < 45;
			ServerPlayer farthest = players.stream().max(Comparator.comparingDouble(this::distanceTo)).orElse(target);
			// pula em quem está mais longe, e depois em cada um dos outros
			leapt = distanceTo(farthest) > FAR ? farthest : anyone;
			leaps = Math.min(2, players.size() - 1);
			again = getHealth() < getMaxHealth() * 0.75F ? 1 + random.nextInt(2) : random.nextInt(2) + random.nextInt(2);
			begin(hidLast ? BedAnim.HIDE : BedAnim.JUMP, leapt);
			return true;
		}

		boolean canCover = dark <= 0;

		if (distance <= 6.5) {
			again = 1;
			begin(roll < 45 ? BedAnim.CLUBS : roll < 75 || !canCover ? BedAnim.BITE_AIM : BedAnim.BLANKET, target);
			return true;
		}

		if (canCover && roll < 6) {
			begin(BedAnim.BLANKET, anyone);
			return true;
		}

		if (distance <= 9 && roll < 14) {
			begin(BedAnim.BITE_AIM, target);
			return true;
		}

		return false;
	}

	/** Começa um ataque agora (usado pela própria IA e pelos testes). */
	public void begin(BedAnim attack, ServerPlayer target) {
		leapt = attack == BedAnim.JUMP ? target : leapt;
		guessing = !passive && random.nextInt(5) < 2;
		getNavigation().stop();

		if (target != null && attack != BedAnim.HIDE) {
			turnTo(yawTo(target.position()));
			aimAt(target);
		}

		play(attack);

		switch (attack) {
			case JUMP, BLANKET -> sound(ModEntities.BED_CREAK, 1.4F, 1.1F);
			case HIDE -> sound(ModEntities.BED_CREAK, 1.6F, 0.8F);
			case BITE_AIM -> sound(ModEntities.BED_GROWL, 1.8F, 1.2F);
			default -> {
			}
		}
	}

	private void aimAt(ServerPlayer target) {
		entityData.set(LAND, onRug(guessing ? lead(target, 13) : target.position(), RADIUS - 2.5).toVector3f());
	}

	private void attackTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		BedAnim anim = anim();
		int t = animTicks;
		getNavigation().stop();

		switch (anim) {
			case INTRO -> introTick(level, t);
			case JUMP -> jumpTick(level, players, leapt != null && players.contains(leapt) ? leapt : target, t);
			case HIDE -> {
				if (t == 14) {
					impact(level, position(), 50, 1.8, ModEntities.BED_SLAM, 1.6F);
				}

				if (t >= anim.length) {
					play(BedAnim.HIDDEN);
					return;
				}
			}
			case HIDDEN -> {
				hiddenTick(level, players, t);

				if (t >= HIDDEN_TICKS) {
					play(BedAnim.SHOW);
					sound(ModEntities.BED_CREAK, 1.6F, 1.0F);
				}

				return;
			}
			case BREAK -> breakTick(level, players, t);
			case CLUBS -> clubsTick(level, players, target, t);
			case BLANKET -> throwTick(level, players, target, t);
			case BITE_AIM -> {
				if (t < 12) {
					face(guessing ? lead(target, 7) : target.position(), 20);
				}

				if (t >= anim.length) {
					play(BedAnim.BITE);
					jumpFrom = position();
					return;
				}
			}
			case BITE -> {
				biteTick(level, players, t);

				if (anim() == BedAnim.CHEW) {
					return;
				}
			}
			case CHEW -> {
				chewTick(level, t);
				return;
			}
			case SPIT -> spitTick(level, t);
			default -> {
			}
		}

		if (anim == BedAnim.JUMP && t >= BedAnim.JUMP_LAND + 6 && leaps > 0) {
			ServerPlayer next = players.stream().filter(player -> player != leapt && !player.isPassenger()).findFirst().orElse(null);
			leaps--;

			if (next != null) {
				leapt = next;
				begin(BedAnim.JUMP, next);
				return;
			}
		}

		// sem mais ninguém para pular: cai outra vez em cima do mesmo
		if (anim == BedAnim.JUMP && t >= BedAnim.JUMP_LAND + 9 && leaps <= 0 && again > 0 && !passive && !target.isPassenger()) {
			again--;
			begin(BedAnim.JUMP, target);
			return;
		}

		if (t >= anim.length && isSecondPhase() && !passive && again > 0 && distanceTo(target) < 8.5) {
			// o fim das batidas engana: pode vir o bocão, e o bocão que erra tenta de novo
			if (anim == BedAnim.BITE || anim == BedAnim.CLUBS && random.nextInt(100) < (isFurious() ? 75 : 50)) {
				again--;
				begin(BedAnim.BITE_AIM, target);
				return;
			}
		}

		if (t >= anim.length) {
			// depois de sair do esconderijo ele fica um tempo aberto: é a hora de bater
			cooldown = switch (anim) {
				case INTRO, BREAK -> 25;
				case SHOW -> 45;
				default -> interval();
			};
			play(resting());
		}
	}

	private void jumpTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t < 9) {
			face(target.position(), 16);
			aimAt(target); // a sombra acompanha até ele sair do chão
		}

		if (t == BedAnim.JUMP_UP) {
			jumpFrom = position();
			sound(ModEntities.BED_JUMP, 1.8F, 1.0F);
		}

		if (t >= BedAnim.JUMP_UP && t <= BedAnim.JUMP_LAND) {
			float r = (t - BedAnim.JUMP_UP) / (float) (BedAnim.JUMP_LAND - BedAnim.JUMP_UP);
			Vec3 at = jumpFrom.lerp(land(), r * r * (3 - 2 * r));
			setPos(at.x, anchor().getY() + 3.7 * 4 * r * (1 - r), at.z);
			setDeltaMovement(Vec3.ZERO);
		}

		if (t == BedAnim.JUMP_LAND) {
			impact(level, position(), 130, 2.6, ModEntities.BED_SLAM, 3.0F);

			for (ServerPlayer player : players) {
				if (player.position().subtract(position()).horizontalDistance() <= 4.4
						&& Math.abs(player.getY() - getY()) < 2.5 && strike(level, player, JUMP_DAMAGE)) {
					launch(player, 1.0, 0.5);
				}
			}

			ring(position(), 3.5);
		}
	}

	private void hiddenTick(ServerLevel level, List<ServerPlayer> players, int t) {
		for (int wave : WAVES) {
			if (t == wave) {
				sound(ModEntities.BED_PUDDLE, 1.6F, 1.0F);

				for (ServerPlayer player : players) {
					if (!player.isPassenger()) {
						Vec3 here = onRug(player.position(), RADIUS);
						Vec3 there = onRug(lead(player, ShadowHandsEntity.WARNING), RADIUS);
						hands(level, here);

						// outra poça espera no caminho de quem corre em linha reta
						if (there.distanceTo(here) > 2.2) {
							hands(level, there);
						}
					}
				}
			}
		}

		if (t % 50 == 5) {
			sound(ModEntities.BED_LULLABY, 0.8F, 0.8F);
		}
	}

	/** Abre uma poça de sombra neste ponto. */
	public void hands(ServerLevel level, Vec3 at) {
		ShadowHandsEntity hands = ModEntities.SHADOW_HANDS.create(level, EntitySpawnReason.MOB_SUMMONED);
		hands.setBoss(this);
		hands.snapTo(at.x, at.y, at.z, getYRot(), 0);
		level.addFreshEntity(hands);
	}

	private void breakTick(ServerLevel level, List<ServerPlayer> players, int t) {
		if (t == 4 || t == 14) {
			sound(ModEntities.BED_CREAK, 2.0F, t == 4 ? 1.0F : 1.4F);
		}

		if (t == BedAnim.BREAK_SNAP) {
			entityData.set(SECOND, true);
			impact(level, position().add(0, 1.6, 0), 260, 2.0, ModEntities.BED_BREAK, 3.0F);
			debris(level, position().add(0, 2.2, 0), wool("blue"), 80, 1.6);
			debris(level, position().add(0, 2.2, 0), wool("white"), 80, 1.6);

			// os pedaços empurram quem está colado, sem machucar
			for (ServerPlayer player : players) {
				if (player.distanceTo(this) < 5) {
					launch(player, 0.7, 0.35);
				}
			}
		}

		if (t == BedAnim.BREAK_SNAP + 6) {
			sound(ModEntities.BED_ROAR, 3.0F, 1.0F);
		}
	}

	private static BlockState wool(String color) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(color + "_wool")).defaultBlockState();
	}

	private void clubsTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		// segue o jogador entre as batidas e trava um instante antes de cada uma
		if (t < 9 || t > 17 && t < 26 || t > 34 && t < 45) {
			face(guessing ? lead(target, 6) : target.position(), 10);
		}

		if (t == 20 && isFurious() && !passive) {
			hands(level, onRug(lead(target, ShadowHandsEntity.WARNING), RADIUS));
		}

		for (int i = 0; i < CLUB_HITS.length; i++) {
			if (t == CLUB_HITS[i] - 5) {
				sound(ModEntities.BED_SWING, 1.4F, i == 2 ? 0.8F : 1.0F);
			}

			if (t == CLUB_HITS[i]) {
				Vec3 point = ahead(5.1, i == 0 ? 0.4 : i == 1 ? -0.4 : 0);
				double reach = i == 2 ? 3.3 : 2.2;
				impact(level, point, i == 2 ? 90 : 45, reach * 0.4, ModEntities.BED_SLAM, i == 2 ? 2.4F : 1.6F);

				for (ServerPlayer player : players) {
					boolean under = distanceToPath(player.position(), ahead(1.5, 0), point) <= 1.1;

					if ((player.position().distanceTo(point) <= reach || under) && strike(level, player, CLUB_DAMAGE)) {
						launch(player, 0.8, 0.4);
					}
				}

				if (i == 2) {
					ring(point, 2.8);
				}
			}
		}
	}

	private static double distanceToPath(Vec3 point, Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1);
		double r = Math.clamp(point.subtract(from).multiply(1, 0, 1).dot(way) / Math.max(0.01, way.lengthSqr()), 0.0, 1.0);
		return point.subtract(from.add(way.scale(r))).horizontalDistance();
	}

	// ---------- a onda, e para onde o jogador corre

	/** Uma onda que abre no tapete: a altura dela é de um bloco. */
	private static final class Ring {
		private final Vec3 center;
		private double radius;
		private final Set<UUID> spared;

		private Ring(Vec3 center, double radius, Set<UUID> spared) {
			this.center = center;
			this.radius = radius;
			this.spared = spared;
		}
	}

	/** Quem já levou a pancada não leva a onda dela. */
	private void ring(Vec3 center, double from) {
		rings.add(new Ring(new Vec3(center.x, anchor().getY(), center.z), from, new HashSet<>(hit)));
	}

	private void ringTick(ServerLevel level, List<ServerPlayer> players) {
		for (Ring ring : rings) {
			ring.radius += RING_SPEED;
			int points = (int) (ring.radius * 4.5);

			for (int i = 0; i < points; i++) {
				double angle = Math.PI * 2 * i / points;
				double x = ring.center.x + Math.cos(angle) * ring.radius;
				double z = ring.center.z + Math.sin(angle) * ring.radius;
				// fogo na crista para a onda aparecer no tapete escuro, sombra no pé
				level.sendParticles(ParticleTypes.FLAME, x, ring.center.y + 0.55, z, 1, 0.03, 0.1, 0.03, 0.005);

				if (i % 2 == 0) {
					level.sendParticles(ParticleTypes.SQUID_INK, x, ring.center.y + 0.15, z, 1, 0.05, 0.05, 0.05, 0.01);
				}

				if (i % 4 == tickCount % 4) {
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wool(WOOL[i % WOOL.length])), x, ring.center.y + 0.3, z, 2, 0.1,
							0.15, 0.1, 0.1);
				}
			}

			for (ServerPlayer player : players) {
				double away = player.position().subtract(ring.center).horizontalDistance();

				if (Math.abs(away - ring.radius) <= 0.55 && player.getY() - ring.center.y < 0.55 && player.getY() - ring.center.y > -1
						&& !player.isPassenger() && ring.spared.add(player.getUUID()) && damage(level, player, RING_DAMAGE)) {
					launch(player, 0.45, 0.35);
				}
			}
		}

		rings.removeIf(ring -> ring.radius > RING_REACH);
	}

	/** Só para os testes. */
	public int ringCount() {
		return rings.size();
	}

	private void watchRun(ServerPlayer player) {
		Vec3 last = lastSeen.put(player.getUUID(), player.position());
		Vec3 step = last == null ? Vec3.ZERO : player.position().subtract(last).multiply(1, 0, 1);
		step = step.lengthSqr() > 1 ? Vec3.ZERO : step; // teleporte não é corrida
		running.merge(player.getUUID(), step, (old, now) -> old.scale(0.6).add(now.scale(0.4)));
	}

	/** Onde o jogador vai estar daqui a tantos ticks, se continuar correndo igual. */
	private Vec3 lead(ServerPlayer player, int ticks) {
		Vec3 way = running.getOrDefault(player.getUUID(), Vec3.ZERO).scale(ticks);
		return player.position().add(way.lengthSqr() > 25 ? way.normalize().scale(5) : way);
	}

	// ---------- cobertor

	private void throwTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t < BedAnim.BLANKET_THROW) {
			face(target.position(), 14);

			// mira onde o jogador está quando solta: quem andar desvia
			if (t == BedAnim.BLANKET_THROW - 1) {
				entityData.set(LAND, target.position().toVector3f());
			}
		}

		if (t == BedAnim.BLANKET_THROW) {
			sound(ModEntities.BED_BLANKET, 2.0F, 1.0F);
		}

		if (t == BedAnim.BLANKET_LAND) {
			for (ServerPlayer player : players) {
				if (player.position().distanceTo(land()) <= 1.9) {
					cover(player);
					break;
				}
			}
		}
	}

	/** Joga o cobertor em cima do jogador: 3 segundos no escuro. */
	public void cover(ServerPlayer player) {
		covered = player;
		dark = DARK_TICKS;
		entityData.set(COVERED, player.getId());
		level().playSound(null, player.getX(), player.getY(), player.getZ(), ModEntities.BED_BLANKET, SoundSource.HOSTILE,
				2.0F, 0.6F);
	}

	private void blanketTick() {
		if (dark > 0 && (--dark == 0 || covered == null || !covered.isAlive() || covered.level() != level())) {
			uncover();
		}
	}

	private void uncover() {
		dark = 0;
		covered = null;
		entityData.set(COVERED, 0);
	}

	// ---------- bocão

	private void biteTick(ServerLevel level, List<ServerPlayer> players, int t) {
		if (t == 1) {
			sound(ModEntities.BED_JUMP, 1.4F, 0.8F);
		}

		if (t <= 6) {
			Vec3 way = ahead(1, 0).subtract(position());
			Vec3 at = onRug(jumpFrom.add(way.scale(5.4 * t / 6.0)), RADIUS - 2);
			setPos(at.x, at.y, at.z);
			setDeltaMovement(Vec3.ZERO);
			Vec3 mouth = ahead(2.8, 0);

			for (ServerPlayer player : players) {
				if (Math.abs(player.getY() - getY()) < 2.2 && distanceToPath(player.position(), position(), mouth) <= 1.5) {
					swallow(player);
					return;
				}
			}
		}
	}

	public void swallow(ServerPlayer player) {
		swallowed = player;
		rescued = false;
		player.startRiding(this, true, false);
		play(BedAnim.CHEW);
		sound(ModEntities.BED_CHEW, 2.0F, 0.7F);
	}

	private void chewTick(ServerLevel level, int t) {
		if (swallowed == null || !swallowed.isAlive() || swallowed.level() != level) {
			swallowed = null;
			play(BedAnim.SPIT);
			return;
		}

		// agachar não solta: só o amigo ou o fim da mastigada
		if (swallowed.getVehicle() != this) {
			swallowed.startRiding(this, true, false);
		}

		// vira para o meio do tapete enquanto mastiga: é para lá que ele cospe
		Vec3 middle = Vec3.atBottomCenterOf(anchor());

		if (position().distanceTo(middle) > 5) {
			face(middle, 7);
		}

		if (t % 12 == 4) {
			sound(ModEntities.BED_CHEW, 1.6F, 0.9F + random.nextFloat() * 0.2F);
		}

		if (t == 10 || t == 22 || t == 34) {
			damage(level, swallowed, CHEW_DAMAGE);
		}

		if (rescued || t >= CHEW_TICKS) {
			play(BedAnim.SPIT);
		}
	}

	private void spitTick(ServerLevel level, int t) {
		if (t != 6 || swallowed == null) {
			return;
		}

		ServerPlayer player = swallowed;
		release();
		sound(ModEntities.BED_SPIT, 2.0F, 1.0F);
		Vec3 mouth = onRug(ahead(3.6, 0), RADIUS - 1);
		player.teleportTo(mouth.x, mouth.y + 1.4, mouth.z);

		if (!rescued) {
			damage(level, player, SPIT_DAMAGE);
		}

		launch(player, rescued ? 0.7 : 1.5, 0.5);
	}

	/** Solta quem estiver na boca. */
	private void release() {
		if (swallowed != null) {
			ServerPlayer player = swallowed;
			swallowed = null;

			if (player.getVehicle() == this) {
				player.stopRiding();
			}
		}
	}

	public boolean isSwallowing(Entity entity) {
		return hasPassenger(entity);
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		Vec3 mouth = ahead(2.2, 0);
		move.accept(passenger, mouth.x, mouth.y + 1.1, mouth.z);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		Vec3 mouth = onRug(ahead(3.6, 0), RADIUS - 1);
		return new Vec3(mouth.x, mouth.y + 0.2, mouth.z);
	}

	// ---------- apresentação

	private boolean nearBed(ServerPlayer player) {
		Vec3 offset = player.position().subtract(Vec3.atBottomCenterOf(anchor()));
		return offset.horizontalDistance() <= 15 && Math.abs(offset.y) <= 4;
	}

	private void introduce(ServerLevel level, ServerPlayer finder) {
		if (com.steelandblood.world.ToyTower.isAsleep(level, anchor())) {
			return;
		}

		introduced = true;
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());

		if (seen) {
			BedArena.raiseCrib(level, anchor());
			turnTo(yawTo(finder.position()));
			sound(ModEntities.BED_ROAR, 3.0F, 1.0F);
			play(BedAnim.SHOW);
			return;
		}

		seen = true;
		Vec3 home = Vec3.atBottomCenterOf(anchor());
		teleportTo(home.x, home.y, home.z);
		float yaw = yawTo(finder.position());
		turnTo(yaw);
		getNavigation().stop();
		FerreiroEntity.gather(level, finder, finder.position().subtract(home).multiply(1, 0, 1), yaw);
		BedArena.raiseCrib(level, anchor());
		play(BedAnim.INTRO);
	}

	private void introTick(ServerLevel level, int t) {
		switch (t) {
			case 3 -> sound(ModEntities.BED_LULLABY, 1.6F, 1.0F);
			case 40 -> sound(ModEntities.BED_GROWL, 1.0F, 0.7F);
			case 62 -> sound(ModEntities.BED_CREAK, 1.2F, 0.8F);
			case 66, 72, 79, 84, 90, 94, 98, 101 -> sound(ModEntities.BED_HAND, 1.6F, 0.85F + (t - 66) * 0.008F);
			case 106 -> sound(ModEntities.BED_CREAK, 2.4F, 1.1F);
			case 125 -> impact(level, ahead(1.8, 0), 50, 1.2, ModEntities.BED_SLAM, 1.4F);
			case 135 -> sound(ModEntities.BED_ROAR, 3.5F, 1.0F);
			case 152 -> sound(ModEntities.BED_SLAM, 2.0F, 0.6F);
			default -> {
			}
		}
	}

	// ---------- morte e recompensas

	@Override
	public void die(DamageSource source) {
		super.die(source);

		if (level() instanceof ServerLevel level) {
			release();
			uncover();
			ejectPassengers();
			level.getEntities(ModEntities.SHADOW_HANDS, hands -> hands.distanceTo(this) < 60).forEach(Entity::discard);
			setPos(getX(), anchor().getY(), getZ());
			play(BedAnim.DEATH);
			sound(ModEntities.BED_ROAR, 2.5F, 1.25F);
		}
	}

	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}

		if (anim() != BedAnim.DEATH) {
			play(BedAnim.DEATH); // o mundo foi reaberto no meio da cena
		}

		animTicks++;
		setDeltaMovement(Vec3.ZERO);
		int t = animTicks;

		if (t == 27 || t == 46) {
			impact(level, position(), 60, 1.8, ModEntities.BED_SLAM, t == 46 ? 2.4F : 1.4F);
		}

		burn(level, t);

		if (t >= BedAnim.DEATH.length) {
			reward(level);
			level.sendParticles(ParticleTypes.ASH, getX(), getY() + 0.6, getZ(), 60, 1.2, 0.8, 1.2, 0.02);
			BedArena.lowerCrib(level, anchor());
			Morning.rise(level);
			remove(RemovalReason.KILLED);
		}
	}

	/** A porta do quarto se escancara, a luz bate, e o medo queima até virar cinza. */
	private void burn(ServerLevel level, int t) {
		switch (t) {
			case 50 -> sound(ModEntities.BED_GROWL, 0.9F, 1.3F);
			case BedAnim.DEATH_DOOR -> sound(ModEntities.BED_DOOR, 3.0F, 1.0F);
			case 67 -> {
				sound(ModEntities.BED_FIRE, 3.0F, 1.0F);
				level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 2, getZ(), 40, 1.4, 1.2, 1.4, 0);
			}
			case 68 -> sound(ModEntities.BED_SCREAM, 4.0F, 1.0F);
			case 106 -> impact(level, ahead(1, 0), 60, 1.8, ModEntities.BED_SLAM, 1.8F);
			case 114 -> sound(ModEntities.BED_GROAN, 2.6F, 1.0F);
			case 126, 134 -> sound(ModEntities.BED_ASH, 1.8F, 1.1F);
			case 146 -> impact(level, ahead(2.2, 0), 30, 0.7, ModEntities.BED_SLAM, 1.0F);
			case 161 -> {
				sound(ModEntities.BED_ASH, 2.4F, 0.85F);
				Vec3 at = ahead(2.2, 0);
				level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.6, at.z, 40, 0.7, 0.4, 0.7, 0.03);
			}
			// o olho do ursinho pula da cinza e rola pelo tapete
			case 178 -> sound(ModEntities.BED_BUTTON, 1.8F, 1.0F);
			case 196 -> sound(ModEntities.BED_DOOR, 2.4F, 0.8F);
			case 211 -> {
				level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.6, getZ(), 40, 1.0, 0.4, 1.0, 0.03);
				reward(level);
			}
			default -> {
			}
		}

		if (t > 67 && t < 136) {
			Vec3 at = t < 100 ? position() : ahead(1, 0);
			double height = t < 100 ? 2.6 : 1.4;
			level.sendParticles(ParticleTypes.FLAME, at.x, at.y + height, at.z, 5, 1.5, height * 0.5, 1.5, 0.03);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + height + 1.4, at.z, 3, 1.1, 0.5, 1.1, 0.03);
		} else if (t >= 136 && t < 205 && t % 3 == 0) {
			Vec3 at = ahead(0.8, 0);
			level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.8, at.z, 3, 0.7, 0.2, 0.7, 0.01);
			level.sendParticles(ParticleTypes.ASH, at.x, at.y + 1.5, at.z, 12, 1.6, 1.0, 1.6, 0.02);
		}
	}

	private void reward(ServerLevel level) {
		if (dropped) {
			return;
		}

		dropped = true;

		// lã do cobertor, de várias cores, e a madeira da cama
		for (String color : WOOL) {
			scatter(level, new ItemStack(wool(color).getBlock()), random.nextIntBetweenInclusive(3, 6), false);
		}

		scatter(level, new ItemStack(Items.DARK_OAK_LOG), random.nextIntBetweenInclusive(12, 24), false);
		scatter(level, new ItemStack(ModItems.TEDDY_BUTTON), participants, true);
		scatter(level, new ItemStack(ModItems.PATCHWORK_BLANKET), participants, true);

		for (int i = 0; i < 50; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = 0.12 + random.nextDouble() * 0.28;
			ExperienceOrb orb = new ExperienceOrb(level, getX(), getY() + 0.8, getZ(), 3);
			orb.setDeltaMovement(Math.cos(angle) * speed, 0.3 + random.nextDouble() * 0.15, Math.sin(angle) * speed);
			level.addFreshEntity(orb);
		}
	}

	private void scatter(ServerLevel level, ItemStack stack, int count, boolean special) {
		int stacks = Math.min(count, stack.getMaxStackSize() == 1 ? count : special ? count : 2);

		for (int i = 0; i < stacks; i++) {
			ItemStack part = stack.copyWithCount(count / stacks + (i < count % stacks ? 1 : 0));
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = 0.1 + random.nextDouble() * 0.2;
			ItemEntity item = new ItemEntity(level, getX(), getY() + 1.2, getZ(), part, Math.cos(angle) * speed, 0.35,
					Math.sin(angle) * speed);
			item.setDefaultPickUpDelay();
			item.setGlowingTag(special);
			level.addFreshEntity(item);
		}
	}

	// ---------- salvar

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Anchor", BlockPos.CODEC, anchor());
		output.putBoolean("Second", isSecondPhase());
		output.putBoolean("Fury", entityData.get(FURY));
		output.putInt("Participants", participants);
		output.putBoolean("Introduced", introduced);
		output.putBoolean("Seen", seen);
		output.putBoolean("Dropped", dropped);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setAnchor(input.read("Anchor", BlockPos.CODEC).orElse(blockPosition()));
		entityData.set(SECOND, input.getBooleanOr("Second", false));
		entityData.set(FURY, input.getBooleanOr("Fury", false));
		participants = input.getIntOr("Participants", 1);
		introduced = input.getBooleanOr("Introduced", false);
		seen = input.getBooleanOr("Seen", introduced);
		dropped = input.getBooleanOr("Dropped", false);
	}
}
