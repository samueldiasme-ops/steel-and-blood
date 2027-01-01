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
import com.steelandblood.world.CastleArena;
import com.steelandblood.world.MeiCalls;

/**
 * O Castelo Esquecido, chefe das Areias Vazias. Na primeira fase ele chama três capangas e só leva dano quando eles
 * caem; na segunda vira uma fortaleza, e é preciso devolver as bolas que ela joga. Danos em pontos de vida
 * (2 pontos = 1 coração).
 */
public class CastleEntity extends AnimatedMob implements FilmedBoss {
	public static final float SCALE = 1.1F;
	public static final float HEALTH = 1000;
	/** Vezes em que os capangas aparecem. */
	public static final int ROUNDS = 3;
	public static final float WAVE_DAMAGE = 6 * FilmedBoss.FORCE;
	public static final float SLAM_DAMAGE = 10 * FilmedBoss.FORCE;
	public static final float TOWER_DAMAGE = 8 * FilmedBoss.FORCE;
	public static final float BITE_DAMAGE = 12 * FilmedBoss.FORCE;
	public static final float SLIDE_DAMAGE = 10 * FilmedBoss.FORCE;
	public static final float BALL_DAMAGE = 8 * FilmedBoss.FORCE;
	public static final float URCHIN_DAMAGE = 16;
	public static final float URCHIN_CHANCE = 0.2F;
	/** Tacadas que cada torre pede: sorteadas entre estes dois números. */
	public static final int MIN_HITS = 3;
	public static final int MAX_HITS = 8;
	/** O último capanga vivo reconstrói os outros depois deste tempo. */
	public static final int REBUILD_TICKS = 400;
	public static final double FIGHT_RANGE = 41;
	private static final double ROAM = 24;
	/** Onde a fortaleza se ergue, em relação ao meio da arena, e para onde olha (leste). */
	public static final double FORT_X = -25;
	public static final float FORT_YAW = -90;
	private static final int[] TOWER_ORDER = { 1, 0, 2 };
	/** Alvos na fortaleza: lado, altura e frente, em blocos. */
	private static final double[][] TARGETS = { { -6.2, 9.9, 0.8 }, { 6.2, 9.9, 0.8 }, { 0, 17, 0.2 } };
	private static final byte FLASH = 70;
	static final ResourceKey<DamageType> ATTACK = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("castelo"));

	private static final EntityDataAccessor<BlockPos> ANCHOR =
			SynchedEntityData.defineId(CastleEntity.class, EntityDataSerializers.BLOCK_POS);
	private static final EntityDataAccessor<Boolean> SHIELD =
			SynchedEntityData.defineId(CastleEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> SECOND =
			SynchedEntityData.defineId(CastleEntity.class, EntityDataSerializers.BOOLEAN);
	/** Torres de pé, um bit para cada. */
	private static final EntityDataAccessor<Integer> TOWERS =
			SynchedEntityData.defineId(CastleEntity.class, EntityDataSerializers.INT);
	/** Os capangas estão falando juntos. */
	private static final EntityDataAccessor<Boolean> SPEAKING =
			SynchedEntityData.defineId(CastleEntity.class, EntityDataSerializers.BOOLEAN);
	/** Meio da onda de areia. */
	private static final EntityDataAccessor<Vector3fc> WAVE_AT =
			SynchedEntityData.defineId(CastleEntity.class, EntityDataSerializers.VECTOR3);

	private int cooldown = 30;
	private int participants = 1;
	private int alone;
	private int round;
	private int lonely;
	private int need;
	private int hits;
	private int lastGroan = -100;
	private boolean introduced;
	private boolean seen;
	private boolean dropped;
	private boolean turning;
	private boolean bitten;
	/** Só para os testes: não escolhe ataques sozinho. */
	private boolean passive;
	/** Só para os testes: -1 sorteia, 0 nunca solta ouriço, 1 sempre. */
	private int urchin = -1;
	private CastleAnim last = CastleAnim.IDLE;
	private Vec3 slideFrom = Vec3.ZERO;
	private Vec3 slideTo = Vec3.ZERO;
	private BeachBallEntity incoming;
	private int incomingIn = -1;
	private final Set<UUID> hit = new HashSet<>();

	// só no cliente
	private int flashed = -100;
	private int spokeAt;
	private final int[] fellAt = { -1000, -1000, -1000 };
	private int shieldAt = -1000;

	public CastleEntity(EntityType<? extends CastleEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, HEALTH)
				.add(Attributes.MOVEMENT_SPEED, 0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.FOLLOW_RANGE, 64);
	}

	@Override
	protected float size() {
		return SCALE;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANCHOR, BlockPos.ZERO);
		builder.define(SHIELD, false);
		builder.define(SECOND, false);
		builder.define(TOWERS, 7);
		builder.define(SPEAKING, false);
		builder.define(WAVE_AT, new Vector3f());
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		int before = level().isClientSide() && TOWERS.equals(key) ? shownTowers : 0;
		super.onSyncedDataUpdated(key);

		if (!level().isClientSide()) {
			return;
		}

		if (TOWERS.equals(key)) {
			for (int i = 0; i < 3; i++) {
				if ((before >> i & 1) != 0 && !hasTower(i)) {
					fellAt[i] = tickCount;
				}
			}

			shownTowers = entityData.get(TOWERS);
		} else if (SPEAKING.equals(key)) {
			spokeAt = tickCount;
		} else if (SHIELD.equals(key)) {
			shieldAt = tickCount;
		}
	}

	private int shownTowers = 7;

	@Override
	public void handleEntityEvent(byte id) {
		if (id == FLASH) {
			flashed = tickCount;
		} else {
			super.handleEntityEvent(id);
		}
	}

	// ---------- estado visível

	public CastleAnim anim() {
		return CastleAnim.values()[animId()];
	}

	public BlockPos anchor() {
		return entityData.get(ANCHOR);
	}

	public void setAnchor(BlockPos pos) {
		entityData.set(ANCHOR, pos);
	}

	/** Meio da arena, no chão. */
	public Vec3 home() {
		return Vec3.atBottomCenterOf(anchor());
	}

	/** Lugar da fortaleza. */
	public Vec3 fort() {
		return home().add(FORT_X, 0, 0);
	}

	public boolean isShielded() {
		return entityData.get(SHIELD);
	}

	public boolean isSecondPhase() {
		return entityData.get(SECOND);
	}

	public boolean hasTower(int index) {
		return (entityData.get(TOWERS) >> index & 1) != 0;
	}

	public int towers() {
		return Integer.bitCount(entityData.get(TOWERS));
	}

	public boolean isSpeaking() {
		return entityData.get(SPEAKING);
	}

	public Vec3 waveAt() {
		return new Vec3(entityData.get(WAVE_AT));
	}

	public boolean isIntroduced() {
		return introduced;
	}

	public int round() {
		return round;
	}

	public int hits() {
		return hits;
	}

	public int need() {
		return need;
	}

	public void setNeed(int value) {
		need = value;
	}

	public void setPassive(boolean value) {
		passive = value;
	}

	public void setUrchin(int value) {
		urchin = value;
	}

	/** Cliente: ticks desde que a redoma brilhou com um golpe. */
	public float sinceFlash(float partial) {
		return tickCount - flashed + partial;
	}

	public float sinceSpoke(float partial) {
		return tickCount - spokeAt + partial;
	}

	public float sinceShield(float partial) {
		return tickCount - shieldAt + partial;
	}

	public float sinceFall(int tower, float partial) {
		return tickCount - fellAt[tower] + partial;
	}

	/** A ponte está puxando quem estiver na frente? */
	public boolean isSucking() {
		float t = animTime(0);
		return anim() == CastleAnim.BRIDGE && t >= CastleAnim.BRIDGE_FIRST && t <= CastleAnim.BRIDGE_LAST;
	}

	public Vec3 mouth() {
		return ahead(2.7, 0).add(0, 2.4, 0);
	}

	/** Alguma parede entre a boca e este ponto segura o vento. */
	public boolean isSheltered(Entity entity) {
		Vec3 chest = entity.position().add(0, 0.9, 0);
		Vec3 to = new Vec3(mouth().x, chest.y, mouth().z);
		var clip = level().clip(new net.minecraft.world.level.ClipContext(chest, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
				net.minecraft.world.level.ClipContext.Fluid.NONE, entity));
		return clip.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
	}

	@Override
	public boolean inIntro() {
		return anim() != CastleAnim.DEATH;
	}

	@Override
	public boolean isShowing(Entity viewer, float partial) {
		boolean scene = anim() == CastleAnim.INTRO || anim() == CastleAnim.FORT_RISE || anim() == CastleAnim.DEATH;
		return scene && viewer.level() == level() && !viewer.isSpectator() && viewer.position().distanceTo(home()) <= 52;
	}

	/** Durante as cenas ninguém se machuca. */
	public static boolean isWatching(ServerPlayer player) {
		return !player.level().getEntities(ModEntities.CASTLE, boss -> boss.isShowing(player, 0)).isEmpty();
	}

	public void play(CastleAnim anim) {
		if (anim.loop && anim() == anim) {
			return;
		}

		start(anim.ordinal());
		hit.clear();
	}

	private CastleAnim resting() {
		return isSecondPhase() ? CastleAnim.FORT_IDLE : introduced || passive ? CastleAnim.IDLE : CastleAnim.SLEEP;
	}

	// ---------- dano recebido

	public boolean isInvulnerablePhase() {
		return switch (anim()) {
			case SLEEP, INTRO, SUMMON, SCREAM, CRUMBLE, SLIDE -> true;
			default -> isSecondPhase();
		};
	}

	/** Vida em que esta rodada acaba. */
	private float floor() {
		return Math.max(1, getMaxHealth() * (ROUNDS - round) / ROUNDS);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() == null && source.getDirectEntity() == null) {
			return super.hurtServer(level, source, amount); // comando
		}

		if (!introduced && !passive) {
			if (source.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
				introduce(level, player);
			}

			return false;
		}

		if (isShielded()) {
			if (tickCount - lastGroan > 8) {
				lastGroan = tickCount;
				level.broadcastEntityEvent(this, FLASH);
				sound(ModEntities.CASTLE_ZERO, 1.6F, 0.9F + random.nextFloat() * 0.2F);

				if (source.getEntity() instanceof ServerPlayer player) {
					player.sendOverlayMessage(Component.translatable("message.sab.castle_shield"));
				}
			}

			return false;
		}

		if (isInvulnerablePhase() || getHealth() <= floor()) {
			return false;
		}

		return super.hurtServer(level, source, Math.min(amount, getHealth() - floor() + 0.01F));
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if (tickCount - lastGroan < 24) {
			return null;
		}

		lastGroan = tickCount;
		return ModEntities.CASTLE_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return null; // o som vem na cena final
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == CastleAnim.SLEEP ? ModEntities.CASTLE_TUNE : anim() == CastleAnim.IDLE ? ModEntities.CASTLE_GRUMBLE : null;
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
		return anim() != CastleAnim.SLIDE && anim() != CastleAnim.CRUMBLE && !isSecondPhase() && super.isPickable();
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
		setDeltaMovement(Vec3.ZERO); // quem anda é a própria luta
	}

	// ---------- luta

	public List<ServerPlayer> fighters(ServerLevel level) {
		Vec3 center = home();
		List<ServerPlayer> list = new ArrayList<>();

		for (ServerPlayer player : level.players()) {
			Vec3 offset = player.position().subtract(center);

			if (player.isAlive() && !player.isSpectator() && !player.isCreative()
					&& offset.horizontalDistance() <= FIGHT_RANGE && Math.abs(offset.y) < 16) {
				list.add(player);
			}
		}

		return list;
	}

	public List<HenchmanEntity> henchmen(ServerLevel level) {
		return new ArrayList<>(level.getEntities(ModEntities.HENCHMAN,
				mob -> mob.isAlive() && mob.position().distanceTo(home()) < 64));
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

	private void clear(ServerLevel level) {
		level.getEntities(ModEntities.HENCHMAN, mob -> mob.position().distanceTo(home()) < 80).forEach(Entity::discard);
		level.getEntities(ModEntities.BEACH_BALL, ball -> ball.position().distanceTo(home()) < 80).forEach(Entity::discard);
		level.getEntities(ModEntities.CASTLE_PROP, prop -> prop.position().distanceTo(home()) < 80 && prop.kind() != CastlePropEntity.MINI)
				.forEach(Entity::discard);
		incoming = null;
	}

	private void reset(ServerLevel level) {
		clear(level);
		participants = 1;
		cooldown = 30;
		round = 0;
		hits = 0;
		introduced = false;
		turning = false;
		entityData.set(SECOND, false);
		entityData.set(SHIELD, false);
		entityData.set(SPEAKING, false);
		entityData.set(TOWERS, 7);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());
		removeAllEffects();
		CastleArena.wall(level, anchor(), false);
		setPos(home());
		play(CastleAnim.SLEEP);
		CastleArena.openGate(level, anchor());
	}

	private boolean strike(ServerLevel level, ServerPlayer player, float amount) {
		return !hit.contains(player.getUUID()) && hit.add(player.getUUID()) && damage(level, player, ATTACK, amount);
	}

	/** Quem já apanhou desta chuva de torres, e quando. */
	private final java.util.Map<UUID, Long> crushed = new java.util.HashMap<>();

	/** Cada chuva de torres machuca o mesmo jogador uma vez só. */
	void crush(ServerLevel level, ServerPlayer player, float amount) {
		long now = level.getGameTime();
		Long before = crushed.get(player.getUUID());

		if (before == null || now - before > 60) {
			crushed.put(player.getUUID(), now);
			hurt(level, player, amount);
		}
	}

	void hurt(ServerLevel level, ServerPlayer player, float amount) {
		damage(level, player, ATTACK, amount);
	}

	private double reach(Entity entity) {
		return entity.position().subtract(position()).horizontalDistance();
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

		if (players.isEmpty()) {
			animTicks++;

			if (anim() != CastleAnim.SLIDE && animTicks >= anim().length) {
				if (anim() == CastleAnim.CRUMBLE && turning) {
					riseFortress(level);
				} else {
					play(resting());
				}
			}

			// todos morreram ou saíram: depois de 5 s a luta recomeça do zero
			if (++alone == 100 && introduced) {
				reset(level);
			}

			return;
		}

		alone = 0;

		if (!introduced && !passive) {
			animTicks++;
			play(CastleAnim.SLEEP);
			players.stream().filter(player -> reach(player) < 15).findFirst().ifPresent(player -> introduce(level, player));
			return;
		}

		if (anim() == CastleAnim.SLEEP) {
			play(resting());
		}

		ServerPlayer target = players.stream().min(Comparator.comparingDouble(this::reach)).orElseThrow();
		animTicks++;
		guard(level);
		repel(players);

		if (isSecondPhase()) {
			fortressTick(level, players);
		} else if (anim() == CastleAnim.IDLE || anim() == CastleAnim.WALK) {
			waiting(level, players, target);
		} else {
			attackTick(level, players, target);
		}
	}

	/** Conta os capangas: sem nenhum, a redoma cai; com um só por muito tempo, ele reconstrói os outros. */
	private void guard(ServerLevel level) {
		if (!isShielded() || anim() == CastleAnim.SUMMON) {
			return;
		}

		List<HenchmanEntity> alive = henchmen(level);

		if (alive.isEmpty()) {
			entityData.set(SHIELD, false);
			entityData.set(SPEAKING, false);
			sound(ModEntities.CASTLE_SHIELD_DOWN, 2.6F, 1.0F);
			debris(level, position().add(0, 4, 0), Blocks.SAND.defaultBlockState(), 160, 4);

			if (anim() != CastleAnim.SLIDE && anim() != CastleAnim.CRUMBLE && anim() != CastleAnim.RISE) {
				play(CastleAnim.LAMENT);
				sound(ModEntities.CASTLE_LAMENT, 2.4F, 1.0F);
			}

			return;
		}

		lonely = alive.size() == 1 ? lonely + 1 : 0;

		if (lonely == REBUILD_TICKS - 60) {
			for (ServerPlayer player : fighters(level)) {
				player.sendOverlayMessage(Component.translatable("message.sab.rebuild", alive.get(0).getDisplayName()));
			}
		}

		if (lonely >= REBUILD_TICKS) {
			lonely = 0;
			HenchmanEntity builder = alive.get(0);
			builder.act(HenchmanEntity.SPEAK);

			for (int kind = 0; kind < 3; kind++) {
				if (kind != builder.kind()) {
					double angle = kind * 2.1 + 0.6;
					HenchmanEntity mate = summon(level, kind, builder.position().add(Math.cos(angle) * 2.4, 0, Math.sin(angle) * 2.4));
					mate.setHealth(mate.getMaxHealth() / 2);
				}
			}

			sound(ModEntities.CASTLE_LAUGH, 2.2F, 1.0F);
		}
	}

	/** Ninguém fica dentro dos pés dele. */
	private void repel(List<ServerPlayer> players) {
		if (isSecondPhase() || tickCount % 4 != 0 || anim() == CastleAnim.SLIDE || anim() == CastleAnim.CRUMBLE) {
			return;
		}

		for (ServerPlayer player : players) {
			if (reach(player) < 2.7 && player.getY() < getY() + 8 && !player.isPassenger()) {
				Vec3 away = player.position().subtract(position()).multiply(1, 0, 1);
				away = away.lengthSqr() < 0.01 ? ahead(1, 0).subtract(position()).normalize() : away.normalize();
				player.setDeltaMovement(away.x * 0.42, Math.min(0.1, player.getDeltaMovement().y), away.z * 0.42);
				player.syncVelocity = true;
			}
		}
	}

	private void waiting(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		if (!passive && !isShielded() && getHealth() <= floor()) {
			if (round >= ROUNDS) {
				play(CastleAnim.SCREAM);
				sound(ModEntities.CASTLE_ROAR, 3.5F, 0.85F);
			} else {
				callHenchmen();
			}

			return;
		}

		face(target.position(), 2.6F);
		double distance = reach(target);

		if (distance > 9.5 && !passive) {
			Vec3 step = target.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.13);
			Vec3 to = position().add(step);

			if (to.subtract(home()).horizontalDistance() < ROAM) {
				setPos(to.x, getY(), to.z);
				play(CastleAnim.WALK);

				if (animTicks % 16 == 4) {
					sound(ModEntities.CASTLE_STEP, 1.8F, 0.9F + random.nextFloat() * 0.2F);
					debris(level, ahead(1, animTicks % 32 < 16 ? 1.2 : -1.2), Blocks.SAND.defaultBlockState(), 14, 0.8);
				}
			} else {
				play(CastleAnim.IDLE);
			}
		} else {
			play(CastleAnim.IDLE);
		}

		if (cooldown > 0) {
			cooldown--;
		} else if (!passive) {
			begin(choose(level), players.get(random.nextInt(players.size())));
		}
	}

	private CastleAnim choose(ServerLevel level) {
		List<CastleAnim> bag = new ArrayList<>(List.of(CastleAnim.WAVE, CastleAnim.WAVE, CastleAnim.TOWERS, CastleAnim.BRIDGE));

		if (isShielded()) {
			if (rake(level) != null) {
				bag.addAll(List.of(CastleAnim.THROW, CastleAnim.THROW));
			}
		} else {
			bag.addAll(List.of(CastleAnim.BUCKET, CastleAnim.BUCKET, CastleAnim.CRUMBLE, CastleAnim.CRUMBLE, CastleAnim.TOWERS));
		}

		bag.removeIf(anim -> anim == last);
		return bag.get(random.nextInt(bag.size()));
	}

	/** Com os capangas em volta ele ataca mais devagar. */
	private int interval() {
		return (isShielded() ? 90 : 30) - Math.min(3, participants) * 4;
	}

	private HenchmanEntity rake(ServerLevel level) {
		return henchmen(level).stream().filter(mob -> mob.kind() == HenchmanEntity.RAKE && mob.isFree()).findFirst().orElse(null);
	}

	/** Começa um ataque agora (usado pela própria IA e pelos testes). */
	public void begin(CastleAnim attack, ServerPlayer target) {
		last = attack;
		bitten = false;
		turning = false;
		aimed = target.getUUID();
		face(target.position(), 180);
		play(attack);

		switch (attack) {
			case BRIDGE -> sound(ModEntities.CASTLE_GATE, 2.4F, 1.0F);
			case CRUMBLE -> {
				sound(ModEntities.CASTLE_CRUMBLE, 2.6F, 1.1F);
				slideFrom = position();
				Vec3 way = target.position().subtract(position()).multiply(1, 0, 1);
				way = way.lengthSqr() < 1 ? ahead(1, 0).subtract(position()) : way;
				Vec3 to = position().add(way.normalize().scale(way.length() + 9)).subtract(home());

				if (to.horizontalDistance() > ROAM) {
					to = to.normalize().scale(ROAM);
				}

				slideTo = home().add(to.x, 0, to.z);
			}
			case TOWERS -> sound(ModEntities.CASTLE_GRUMBLE, 2.0F, 0.8F);
			default -> {
			}
		}
	}

	private UUID aimed;

	private ServerPlayer aimed(List<ServerPlayer> players, ServerPlayer other) {
		return players.stream().filter(player -> player.getUUID().equals(aimed)).findFirst().orElse(other);
	}

	/** Próxima rodada: a redoma sobe e os três capangas saem da areia. */
	public void callHenchmen() {
		round++;
		lonely = 0;
		play(CastleAnim.SUMMON);
	}

	private HenchmanEntity summon(ServerLevel level, int kind, Vec3 at) {
		HenchmanEntity mob = ModEntities.HENCHMAN.create(level, EntitySpawnReason.MOB_SUMMONED);
		mob.setup(kind, participants, round);
		mob.snapTo(at.x, home().y, at.z, getYRot(), 0);
		mob.act(HenchmanEntity.RISE);
		level.addFreshEntity(mob);
		debris(level, at, Blocks.SAND.defaultBlockState(), 50, 0.7);
		soundAt(at, ModEntities.HENCHMAN_RISE, 1.6F, 0.9F + kind * 0.1F);
		return mob;
	}

	private void attackTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer nearest) {
		CastleAnim anim = anim();
		int t = animTicks;
		ServerPlayer target = aimed(players, nearest);

		switch (anim) {
			case INTRO -> introTick(level, t);
			case SUMMON -> summonTick(level, t);
			case WAVE -> waveTick(level, players, target, t);
			case BUCKET -> bucketTick(level, players, target, t);
			case TOWERS -> towersTick(level, players, target, t);
			case BRIDGE -> bridgeTick(level, players, target, t);
			case THROW -> throwTick(level, target, t);
			case LAUGH -> {
				if (t == 6) {
					sound(ModEntities.CASTLE_GUFFAW, 3.0F, 1.0F);
				}
			}
			case SNEEZE -> {
				if (t == 1) {
					sound(ModEntities.CASTLE_SNEEZE, 2.6F, 1.0F);
				}

				if (t == 22) {
					Vec3 mouth = mouth();
					Vec3 front = ahead(1, 0).subtract(position()).normalize();

					for (int i = 0; i < 90; i++) {
						level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), mouth.x, mouth.y,
								mouth.z, 0, front.x + (random.nextDouble() - 0.5) * 0.8, 0.2 + random.nextDouble() * 0.4,
								front.z + (random.nextDouble() - 0.5) * 0.8, 1);
					}
				}
			}
			case CRUMBLE -> {
				if (turning) {
					if (t % 6 == 0) {
						debris(level, position().add(0, 1, 0), Blocks.SAND.defaultBlockState(), 60, 4);
					}

					if (t >= anim.length) {
						riseFortress(level);
						return;
					}
				} else if (t >= CastleAnim.SLIDE_START) {
					play(CastleAnim.SLIDE);
					sound(ModEntities.CASTLE_AVALANCHE, 3.0F, 1.0F);
					return;
				}
			}
			case SLIDE -> {
				slideTick(level, players, t);
				return;
			}
			case SCREAM -> {
				if (t >= anim.length) {
					turning = true;
					play(CastleAnim.CRUMBLE);
					sound(ModEntities.CASTLE_CRUMBLE, 3.5F, 1.0F);
					clear(level);
					return;
				}
			}
			default -> {
			}
		}

		if (t >= anim.length) {
			rest(anim);
		}
	}

	private void rest(CastleAnim done) {
		if (done == CastleAnim.INTRO && !passive) {
			callHenchmen();
			return;
		}

		cooldown = done == CastleAnim.SUMMON ? 80 : done == CastleAnim.LAMENT ? 40 : interval();

		if (done == CastleAnim.BRIDGE && !bitten && !passive) {
			play(CastleAnim.SNEEZE);
			return;
		}

		play(resting());
	}

	private void summonTick(ServerLevel level, int t) {
		if (t == 18) {
			Vec3 at = ahead(5.3, -2.8);
			soundAt(at, ModEntities.CASTLE_SLAM, 3.0F, 1.0F);
			debris(level, at, Blocks.SAND.defaultBlockState(), 120, 2);
			level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.3, at.z, 40, 1.6, 0.2, 1.6, 0.08);
		}

		if (t == 24) {
			entityData.set(SHIELD, true);
			sound(ModEntities.CASTLE_SHIELD, 2.6F, 1.0F);
		}

		for (int kind = 0; kind < 3; kind++) {
			if (t == 22 + kind * 4) {
				double[][] spots = { { 8.4, 0.6 }, { 7.2, 4.6 }, { 7.4, -4.4 } };
				Vec3 at = ahead(spots[kind][0], spots[kind][1]);
				Vec3 off = at.subtract(home());

				if (off.horizontalDistance() > 34) {
					at = home().add(off.normalize().scale(34));
				}

				summon(level, kind, at);
			}
		}

		if (t == 44) {
			entityData.set(SPEAKING, true);
			henchmen(level).forEach(mob -> mob.act(HenchmanEntity.SPEAK));
			soundAt(ahead(7.5, 0), ModEntities.HENCHMAN_CHORUS, 2.4F, 1.0F);
		}

		if (t == 52) {
			sound(round == 1 ? ModEntities.CASTLE_GUFFAW : ModEntities.CASTLE_LAUGH, 2.2F, 1.0F);
		}
	}

	private void waveTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t < CastleAnim.WAVES[0] - 6) {
			face(target.position(), 5);
		}

		for (int i = 0; i < 2; i++) {
			int since = t - CastleAnim.WAVES[i];

			if (since == 0) {
				Vec3 at = ahead(5.3, -2.8);
				entityData.set(WAVE_AT, at.toVector3f());
				hit.clear();
				soundAt(at, ModEntities.CASTLE_SLAM, 3.2F, 1.0F);
				debris(level, at, Blocks.SAND.defaultBlockState(), 140, 2);
			}
		}

		Vec3 at = waveAt();
		int since = t >= CastleAnim.WAVES[1] ? t - CastleAnim.WAVES[1] : t - CastleAnim.WAVES[0];

		if (since < 0) {
			return;
		}

		float radius = CastleAnim.waveRadius(since);

		for (ServerPlayer player : players) {
			double distance = player.position().subtract(at).horizontalDistance();

			if (Math.abs(distance - radius) < 0.75 && player.getY() < getY() + 0.85 && strike(level, player, WAVE_DAMAGE)) {
				launch(player, 0.7, 0.45);
			}
		}

		if (t >= CastleAnim.WAVE.length - 1) {
			Vec3 none = Vec3.ZERO;
			entityData.set(WAVE_AT, none.toVector3f());
		}
	}

	private void bucketTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t < CastleAnim.BUCKET_THROW - 3) {
			face(target.position(), 6);
		}

		if (t == CastleAnim.BUCKET_THROW) {
			sound(ModEntities.CASTLE_THROW, 2.4F, 1.0F);
			CastlePropEntity.launch(level, this, CastlePropEntity.BUCKET, ahead(4.3, 3.5).add(0, 2.6, 0), ground(target.position()), 13, 0);
		}

		CastlePropEntity trap = level.getEntities(ModEntities.CASTLE_PROP, prop -> prop.kind() == CastlePropEntity.BUCKET && !prop.isRemoved()
				&& prop.position().distanceTo(home()) < 60).stream().findFirst().orElse(null);

		if (t > CastleAnim.BUCKET_THROW + 15 && t < CastleAnim.BUCKET_SLAM - 14 && (trap == null || !trap.isHolding())) {
			// errou, ou a pessoa já saiu: a pancada não vem
			if (t < 60) {
				play(CastleAnim.IDLE);
				cooldown = interval();
				return;
			}
		}

		if (trap != null && t > CastleAnim.BUCKET_THROW + 15 && t < CastleAnim.BUCKET_SLAM - 10) {
			// anda até a pá alcançar o balde
			slamAt = trap.position();
			float yaw = yawTo(slamAt) - 27.8F;
			turnTo(Mth.approachDegrees(getYRot(), yaw, 4));
			double gap = reach(trap) - 6.6;

			if (Math.abs(gap) > 0.15) {
				Vec3 step = slamAt.subtract(position()).multiply(1, 0, 1).normalize().scale(Math.clamp(gap, -0.3, 0.3));
				setPos(getX() + step.x, getY(), getZ() + step.z);

				if (t % 10 == 0) {
					sound(ModEntities.CASTLE_STEP, 1.8F, 1.0F);
				}
			}
		}

		if (t == CastleAnim.BUCKET_SLAM) {
			Vec3 at = ahead(5.3, -2.8);
			soundAt(at, ModEntities.CASTLE_SLAM, 3.4F, 0.9F);
			debris(level, at, Blocks.SAND.defaultBlockState(), 160, 2);

			if (trap != null) {
				trap.shatter(level);
			}

			for (ServerPlayer player : players) {
				if (player.position().subtract(at).horizontalDistance() < 3.4 && player.getY() < getY() + 3 && strike(level, player, SLAM_DAMAGE)) {
					launch(player, 0.9, 0.6);
				}
			}
		}
	}

	private Vec3 slamAt = Vec3.ZERO;

	private Vec3 ground(Vec3 at) {
		Vec3 off = at.subtract(home()).multiply(1, 0, 1);

		if (off.horizontalDistance() > 36) {
			off = off.normalize().scale(36);
		}

		return home().add(off.x, 0, off.z);
	}

	private void towersTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		int count = Math.min(CastleAnim.TOWER_SHOTS.length, 5 + (players.size() - 1));

		for (int i = 0; i < count; i++) {
			if (t == CastleAnim.TOWER_SHOTS[i]) {
				Vec3 to = players.get(i % players.size()).position();

				if (i >= players.size()) {
					double angle = random.nextDouble() * Math.PI * 2;
					double far = 2.5 + random.nextDouble() * 5;
					to = to.add(Math.cos(angle) * far, 0, Math.sin(angle) * far);
				}

				sound(ModEntities.CASTLE_SHOOT, 1.8F, 0.9F + i * 0.06F);
				CastlePropEntity.launch(level, this, CastlePropEntity.TOWER, position().add(0, 9.3, 0), ground(to), 28 + i * 5, TOWER_DAMAGE);
			}
		}
	}

	private void bridgeTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t < CastleAnim.BRIDGE_LAST) {
			face(target.position(), 2.2F);
		}

		if (t == CastleAnim.BRIDGE_FIRST) {
			sound(ModEntities.CASTLE_SUCK, 3.0F, 1.0F);
		}

		if (t >= CastleAnim.BRIDGE_FIRST && t <= CastleAnim.BRIDGE_LAST) {
			Vec3 mouth = mouth();

			for (int i = 0; i < 6; i++) {
				double angle = Math.toRadians(getYRot() + 90) + (random.nextDouble() - 0.5) * 1.8;
				double far = 6 + random.nextDouble() * 14;
				Vec3 from = position().add(Math.cos(angle) * far, 0.3 + random.nextDouble() * 4, Math.sin(angle) * far);
				Vec3 way = mouth.subtract(from).scale(0.09);
				level.sendParticles(i % 2 == 0 ? ParticleTypes.CLOUD : new BlockParticleOption(ParticleTypes.FALLING_DUST,
						Blocks.SAND.defaultBlockState()), from.x, from.y, from.z, 0, way.x, way.y, way.z, 1);
			}
		}

		if (t == CastleAnim.BRIDGE_BITE) {
			sound(ModEntities.CASTLE_BITE, 3.2F, 1.0F);
			Vec3 mouth = ahead(4.2, 0);

			for (ServerPlayer player : players) {
				if (player.position().subtract(mouth).horizontalDistance() < 3.6 && player.getY() < getY() + 4 && strike(level, player, BITE_DAMAGE)) {
					bitten = true;
					launch(player, 1.3, 0.55);
				}
			}

			if (bitten) {
				sound(ModEntities.CASTLE_MOCK, 2.4F, 1.0F);
			}
		}
	}

	private void throwTick(ServerLevel level, ServerPlayer target, int t) {
		if (t < CastleAnim.THROW_RELEASE - 2) {
			face(target.position(), 5);
		}

		HenchmanEntity mate = henchmen(level).stream().filter(mob -> mob.kind() == HenchmanEntity.RAKE).findFirst().orElse(null);

		if (mate == null) {
			return;
		}

		if (t == CastleAnim.THROW_PICK && mate.isFree()) {
			mate.act(HenchmanEntity.UNDER);
			mate.carried = true;
			sound(ModEntities.CASTLE_GRUMBLE, 2.0F, 1.2F);
		}

		if (!mate.carried) {
			return;
		}

		if (t < CastleAnim.THROW_RELEASE) {
			Vec3 hand = ahead(4.2, 3.6);
			mate.setPos(hand.x, getY(), hand.z);
		} else if (t == CastleAnim.THROW_RELEASE) {
			mate.carried = false;
			mate.fly(ahead(4.4, 4).add(0, 6, 0), ground(target.position()), 17);
			sound(ModEntities.CASTLE_THROW, 2.6F, 0.9F);
			soundAt(mate.position(), ModEntities.HENCHMAN_FLY, 2.0F, 1.0F);
		}
	}

	private void slideTick(ServerLevel level, List<ServerPlayer> players, int t) {
		double r = Math.min(1, t / (double) CastleAnim.SLIDE_TICKS);
		Vec3 at = slideFrom.lerp(slideTo, r * r * (3 - 2 * r));
		setPos(at.x, getY(), at.z);
		debris(level, at, Blocks.SAND.defaultBlockState(), 26, 2.6);

		for (ServerPlayer player : players) {
			if (reach(player) < 3.4 && player.getY() < getY() + 2.4 && strike(level, player, SLIDE_DAMAGE)) {
				launch(player, 1.1, 0.6);
			}
		}

		if (t >= CastleAnim.SLIDE_TICKS) {
			ServerPlayer near = players.stream().min(Comparator.comparingDouble(this::reach)).orElseThrow();
			turnTo(yawTo(near.position()));
			sound(ModEntities.CASTLE_RISE, 2.6F, 1.1F);
			debris(level, at, Blocks.SAND.defaultBlockState(), 160, 3);
			play(CastleAnim.RISE);
		}
	}

	// ---------- segunda fase

	private void riseFortress(ServerLevel level) {
		turning = false;
		entityData.set(SECOND, true);
		entityData.set(SHIELD, false);
		entityData.set(SPEAKING, false);
		entityData.set(TOWERS, 7);
		roll();
		Vec3 at = fort();
		int place = 0;

		// todos veem de frente, longe das pedras que sobem
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && player.isAlive() && player.position().distanceTo(home()) < FIGHT_RANGE + 2) {
				double side = (place % 2 == 0 ? 1 : -1) * 2.5 * ((place + 1) / 2);
				place++;
				player.stopRiding();
				player.teleportTo(level, home().x + 6, home().y, home().z + side, Set.of(), 90, -12, true);
			}
		}

		setPos(at.x, at.y, at.z);
		turnTo(FORT_YAW);
		setHealth(1);
		CastleArena.wall(level, anchor(), true);
		play(CastleAnim.FORT_RISE);
		sound(ModEntities.CASTLE_QUAKE, 4.0F, 1.0F);
	}

	private void roll() {
		hits = 0;
		need = towers() == 0 ? 1 : MIN_HITS + random.nextInt(MAX_HITS - MIN_HITS + 1);
	}

	private int nextTower() {
		for (int tower : TOWER_ORDER) {
			if (hasTower(tower)) {
				return tower;
			}
		}

		return -1;
	}

	private void fortressTick(ServerLevel level, List<ServerPlayer> players) {
		CastleAnim anim = anim();
		int t = animTicks;

		switch (anim) {
			case FORT_RISE -> {
				if (t % 5 == 0 && t < 56) {
					for (int i = -2; i <= 2; i++) {
						debris(level, ahead(4, i * 5), Blocks.SAND.defaultBlockState(), 40, 2);
					}
				}

				if (t == 54) {
					sound(ModEntities.CASTLE_GREAT_ROAR, 5.0F, 1.0F);
				}
			}
			case FORT_THROW, FORT_OPEN -> {
				if (t == 1 && anim == CastleAnim.FORT_OPEN) {
					sound(ModEntities.CASTLE_GATE, 3.0F, 0.9F);
				}

				if (t == (anim == CastleAnim.FORT_OPEN ? CastleAnim.FORT_OPEN_RELEASE : CastleAnim.FORT_RELEASE)) {
					release(level, players);
				}
			}
			default -> {
			}
		}

		// a bola está voltando: a pá começa a girar a tempo de encostar nela
		if (incoming != null) {
			if (incoming.isRemoved()) {
				incoming = null;
			} else if (--incomingIn == CastleAnim.PADDLE_HIT) {
				play(towers() == 0 ? CastleAnim.FORT_OPEN_PADDLE : CastleAnim.FORT_PADDLE);
				return;
			} else if (incomingIn <= 0) {
				BeachBallEntity ball = incoming;
				incoming = null;
				soundAt(ball.position(), ModEntities.CASTLE_PADDLE, 3.0F, 0.9F + hits * 0.05F);
				burst(level, ball.center());
				ball.serve(level, players.get(random.nextInt(players.size())), Math.max(13, 27 - hits * 3));
			}
		}

		if (t >= anim.length && !anim.loop) {
			if (anim == CastleAnim.FORT_GULP) {
				finish(level);
				return;
			}

			if (anim == CastleAnim.FORT_RISE) {
				cooldown = 30;
			}

			play(CastleAnim.FORT_IDLE);
		}

		if (anim() != CastleAnim.FORT_IDLE || passive) {
			return;
		}

		boolean playing = !level.getEntities(ModEntities.BEACH_BALL, ball -> ball.position().distanceTo(home()) < 80).isEmpty();

		if (playing || incoming != null) {
			cooldown = Math.max(cooldown, 14);
		} else if (cooldown > 0) {
			cooldown--;
		} else {
			serve();
		}
	}

	/** A mão pega impulso para jogar mais uma. */
	public void serve() {
		play(towers() == 0 ? CastleAnim.FORT_OPEN : CastleAnim.FORT_THROW);
	}

	private void release(ServerLevel level, List<ServerPlayer> players) {
		boolean spiky = urchin == 1 || urchin != 0 && random.nextFloat() < URCHIN_CHANCE;
		ServerPlayer target = players.get(random.nextInt(players.size()));
		BeachBallEntity ball = ModEntities.BEACH_BALL.create(level, EntitySpawnReason.MOB_SUMMONED);
		Vec3 hand = ahead(8.76, 9.97).add(0, 8.2, 0);
		ball.setup(this, spiky);
		ball.snapTo(hand.x, hand.y - BeachBallEntity.RADIUS, hand.z, 0, 0);
		level.addFreshEntity(ball);
		ball.serve(level, target, spiky ? 26 : Math.max(15, 27 - hits * 2));
		sound(ModEntities.CASTLE_THROW, 3.0F, 1.0F);

		if (spiky) {
			soundAt(hand, ModEntities.CASTLE_URCHIN_FLY, 3.0F, 1.0F);

			for (ServerPlayer player : players) {
				player.sendOverlayMessage(Component.translatable("message.sab.urchin"));
			}
		}
	}

	private void burst(ServerLevel level, Vec3 at) {
		level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 36, 0.6, 0.6, 0.6, 0.5);
		level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 10, 0.4, 0.4, 0.4, 0.05);
	}

	/** O jogador acertou a bola: ou ela derruba a torre, ou a pá devolve mais rápido. */
	void returned(ServerLevel level, BeachBallEntity ball, ServerPlayer player) {
		hits++;
		burst(level, ball.center());
		soundAt(ball.position(), ModEntities.CASTLE_REBOUND, 2.4F, (float) Math.min(2, Math.pow(1.12, hits - 1)));

		if (hits >= need) {
			int tower = nextTower();
			Vec3 to = tower < 0 ? ahead(2.3, 0).add(0, 3.1, 0)
					: ahead(TARGETS[tower][2] / SCALE, TARGETS[tower][0] / SCALE).add(0, TARGETS[tower][1], 0);
			ball.strikeCastle(to, 15, tower);
			return;
		}

		int flight = Math.max(13, 24 - hits * 2);
		// ponto em que a pá encontra a bola
		ball.fly(ahead(11.15, -4.41).add(0, 12.7, 0), flight, 2.4F, BeachBallEntity.TO_PADDLE);
		incoming = ball;
		incomingIn = flight;
	}

	/** A bola chegou no alvo da torre (ou na boca). */
	void struck(ServerLevel level, int tower) {
		if (tower < 0) {
			play(CastleAnim.FORT_GULP);
			sound(ModEntities.CASTLE_GULP, 4.0F, 1.0F);
			sound(ModEntities.CASTLE_CRACK, 3.5F, 1.0F);
			return;
		}

		entityData.set(TOWERS, entityData.get(TOWERS) & ~(1 << tower));
		Vec3 at = ahead(0, TARGETS[tower][0] / SCALE).add(0, TARGETS[tower][1], 0);
		soundAt(at, ModEntities.CASTLE_TOWER, 4.0F, 1.0F);
		level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 8, 1.6, 1.6, 1.6, 0);
		debris(level, at, Blocks.SAND.defaultBlockState(), 160, 2);
		play(CastleAnim.FORT_HURT);
		cooldown = 45;
		roll();
	}

	/** Ninguém rebateu: a próxima vem logo. */
	void missed() {
		cooldown = 22;
	}

	/** Vai direto para a segunda fase (testes e comando). */
	public void skipToFortress(ServerLevel level) {
		introduced = true;
		seen = true;
		round = ROUNDS;
		clear(level);
		riseFortress(level);
	}

	/** Só para os testes: deixa de pé apenas estas torres. */
	public void setTowers(int bits) {
		entityData.set(TOWERS, bits);
		roll();
	}

	// ---------- apresentação

	private void introduce(ServerLevel level, ServerPlayer finder) {
		introduced = true;
		clear(level);
		level.getEntities(ModEntities.CASTLE_PROP, prop -> prop.position().distanceTo(home()) < 60).forEach(Entity::discard);
		float yaw = yawTo(finder.position());
		turnTo(yaw);
		CastleArena.closeGate(level, anchor());

		if (seen) {
			play(CastleAnim.RISE);
			sound(ModEntities.CASTLE_RISE, 3.0F, 1.0F);
			sound(ModEntities.CASTLE_ROAR, 3.5F, 1.0F);
			debris(level, position(), Blocks.SAND.defaultBlockState(), 200, 3);
			return;
		}

		seen = true;
		FerreiroEntity.gather(level, finder, finder.position().subtract(home()).multiply(1, 0, 1), yaw);
		play(CastleAnim.INTRO);
	}

	private void introTick(ServerLevel level, int t) {
		if (t == 1) {
			sound(ModEntities.CASTLE_RISE, 3.5F, 1.0F);
		}

		if (t < 32 && t % 4 == 0) {
			debris(level, position(), Blocks.SAND.defaultBlockState(), 60, 3);
		}

		if (t == 34) {
			sound(ModEntities.CASTLE_ROAR, 4.0F, 1.0F);
		}

		if (t == 78) {
			sound(ModEntities.CASTLE_LAUGH, 3.0F, 0.9F);
		}
	}

	// ---------- morte e recompensas

	private void finish(ServerLevel level) {
		setHealth(0);
		die(level.damageSources().generic());
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);

		if (level() instanceof ServerLevel level) {
			clear(level);
			entityData.set(SHIELD, false);
			entityData.set(SPEAKING, false);

			if (!isSecondPhase()) {
				// morto por comando na primeira fase: a cena acontece no lugar da fortaleza do mesmo jeito
				entityData.set(SECOND, true);
				setPos(fort());
				turnTo(FORT_YAW);
			}

			entityData.set(TOWERS, 0);
			play(CastleAnim.DEATH);
			sound(ModEntities.CASTLE_EXPLODE, 5.0F, 1.0F);
			Vec3 mouth = ahead(3, 0).add(0, 3, 0);
			level.sendParticles(ParticleTypes.EXPLOSION, mouth.x, mouth.y, mouth.z, 16, 5, 3, 5, 0);
		}
	}

	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}

		if (anim() != CastleAnim.DEATH) {
			play(CastleAnim.DEATH); // o mundo foi reaberto no meio da cena
		}

		animTicks++;
		int t = animTicks;

		if (t < 60 && t % 4 == 0) {
			Vec3 at = ahead(random.nextDouble() * 6, (random.nextDouble() - 0.5) * 24);
			debris(level, at.add(0, random.nextDouble() * 8, 0), Blocks.SAND.defaultBlockState(), 60, 2);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 1, at.z, 5, 1.5, 0.6, 1.5, 0.02);
		}

		if (t == 30) {
			CastleArena.wall(level, anchor(), false);
		}

		if (t == 72) {
			// o que sobra é o castelinho que ele sempre foi
			Vec3 at = fort().add(12.9, 0, 0);
			CastlePropEntity.mini(level, at, FORT_YAW);
			debris(level, at, Blocks.SAND.defaultBlockState(), 60, 1);
			reward(level);
		}

		if (t >= CastleAnim.DEATH.length) {
			reward(level);
			CastleArena.wall(level, anchor(), false);
			CastleArena.openGate(level, anchor());
			com.steelandblood.world.DesertSun.set(level, true);

			for (ServerPlayer player : level.players()) {
				if (player.position().distanceTo(home()) < 60 && !player.isSpectator()) {
					MeiCalls.callOnce(player, MeiCalls.CONFESSION);
				}
			}

			remove(RemovalReason.KILLED);
		}
	}

	private void reward(ServerLevel level) {
		if (dropped) {
			return;
		}

		dropped = true;
		Vec3 at = fort().add(18, 0, 0);
		Vec3 now = position();
		setPos(at);
		scatter(level, new ItemStack(ModItems.CASTLE_FLAG), participants, 1);
		scatter(level, new ItemStack(ModItems.SAND_BUCKET), participants, 1);

		for (int i = 0; i < 70; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			ExperienceOrb orb = new ExperienceOrb(level, getX(), getY() + 1, getZ(), 3);
			orb.setDeltaMovement(Math.cos(angle) * 0.2, 0.3, Math.sin(angle) * 0.2);
			level.addFreshEntity(orb);
		}

		setPos(now);
	}

	// ---------- salvar

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Anchor", BlockPos.CODEC, anchor());
		output.putBoolean("Second", isSecondPhase());
		output.putBoolean("Shield", isShielded());
		output.putInt("Towers", entityData.get(TOWERS));
		output.putInt("Round", round);
		output.putInt("Hits", hits);
		output.putInt("Need", need);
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
		entityData.set(SHIELD, input.getBooleanOr("Shield", false));
		entityData.set(TOWERS, input.getIntOr("Towers", 7));
		shownTowers = entityData.get(TOWERS);
		round = input.getIntOr("Round", 0);
		hits = input.getIntOr("Hits", 0);
		need = input.getIntOr("Need", MIN_HITS);
		participants = input.getIntOr("Participants", 1);
		introduced = input.getBooleanOr("Introduced", false);
		seen = input.getBooleanOr("Seen", introduced);
		dropped = input.getBooleanOr("Dropped", false);
		play(resting());
	}
}
