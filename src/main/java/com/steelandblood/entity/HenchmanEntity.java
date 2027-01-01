package com.steelandblood.entity;

import java.util.Comparator;
import java.util.List;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Os três capangas do Castelo Esquecido, brinquedos de praia que esperam o Metre Mei voltar: o Tampa protege,
 * o Anzol puxa e o Ancinho sai da areia nas costas de quem foi puxado.
 */
public class HenchmanEntity extends AnimatedMob {
	public static final int LID = 0;
	public static final int HOOK = 1;
	public static final int RAKE = 2;
	public static final float HEALTH = 100;
	public static final float LID_DAMAGE = 8 * FilmedBoss.FORCE;
	public static final float HOOK_DAMAGE = 4 * FilmedBoss.FORCE;
	public static final float RAKE_DAMAGE = 10 * FilmedBoss.FORCE;
	public static final float THROWN_DAMAGE = 8 * FilmedBoss.FORCE;

	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int RISE = 2;
	public static final int SPEAK = 3;
	public static final int FLINCH = 4;
	public static final int STRIKE = 5;
	public static final int DEATH = 6;
	public static final int DIG = 7;
	public static final int UNDER = 8;
	public static final int FLY = 9;
	public static final int STUCK = 10;
	private static final List<String> COMMON = List.of("idle", "walk", "nasce", "fala", "dor", "bate", "morre");
	private static final List<String> DIGGER = List.of("idle", "walk", "nasce", "fala", "dor", "bate", "morre", "cava", "sob", "voa",
			"entalado");
	public static final String[] MODELS = { "capanga_tampa", "capanga_anzol", "capanga_ancinho" };
	private static final String[] NAMES = { "tampa", "anzol", "ancinho" };
	/** Estocada do Tampa; depois dela o escudo fica aberto. */
	public static final int THRUST = 12;
	public static final int GUARD_BACK = 40;
	/** O anzol sai da vara, e quanto tempo voa. */
	public static final int CAST = 11;
	public static final int CAST_FLIGHT = 7;
	public static final int REEL = 14;
	/** O Ancinho já está fora da areia quando bate. */
	public static final int RAKE_HIT = 8;

	private static final EntityDataAccessor<Integer> KIND =
			SynchedEntityData.defineId(HenchmanEntity.class, EntityDataSerializers.INT);
	/** Onde o anzol está preso ou caindo; zero quando a linha está recolhida. */
	private static final EntityDataAccessor<Vector3fc> LINE =
			SynchedEntityData.defineId(HenchmanEntity.class, EntityDataSerializers.VECTOR3);

	private int cooldown = 40;
	private int stay;
	private float speed = 1;
	private java.util.UUID caught;
	private Vec3 castAt = Vec3.ZERO;
	private Vec3 flyFrom;
	private Vec3 flyTo;
	private int flyTicks;
	private int orphan;
	/** Dentro do balde do castelo. */
	boolean carried;

	public HenchmanEntity(EntityType<? extends HenchmanEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, HEALTH)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 64);
	}

	/** 100 de vida, e mais 20% para cada jogador além do primeiro. */
	public static float healthFor(int players) {
		return HEALTH * (1 + 0.2F * (Math.max(1, players) - 1));
	}

	void setup(int kind, int players, int round) {
		entityData.set(KIND, kind);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(players));
		setHealth(getMaxHealth());
		speed = 1 + 0.12F * (Math.max(1, round) - 1);
		cooldown = 60 + kind * 24;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(KIND, LID);
		builder.define(LINE, new Vector3f());
	}

	public int kind() {
		return Math.clamp(entityData.get(KIND), 0, 2);
	}

	public void setKind(int kind) {
		entityData.set(KIND, kind);
	}

	public static List<String> files(int kind) {
		return kind == RAKE ? DIGGER : COMMON;
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.sab.capanga." + NAMES[kind()]);
	}

	/** Lugar do anzol no mundo, ou nulo. */
	public Vec3 line() {
		Vec3 at = new Vec3(entityData.get(LINE));
		return at.lengthSqr() < 0.01 ? null : at;
	}

	private void line(Vec3 at) {
		entityData.set(LINE, (at == null ? Vec3.ZERO : at).toVector3f());
	}

	/** Embaixo da areia, voando ou no balde: nada acerta nele. */
	public boolean isAway() {
		return animId() == UNDER || animId() == FLY || carried;
	}

	/** O escudo está na frente. */
	public boolean isGuarding() {
		int t = animTicks;
		return kind() == LID && animId() != STUCK && !(animId() == STRIKE && t >= THRUST - 2 && t < GUARD_BACK);
	}

	/** Pode ser chamado pelo castelo agora? */
	public boolean isFree() {
		return isAlive() && (animId() == IDLE || animId() == WALK) && !carried;
	}

	/** Começa um gesto. */
	public void act(int anim) {
		if (animId() == DEATH || (anim == IDLE || anim == WALK || anim == UNDER) && animId() == anim) {
			return;
		}

		start(anim);
	}

	private CastleEntity castle(ServerLevel level) {
		return level.getEntities(ModEntities.CASTLE, boss -> boss.position().distanceTo(position()) < 80).stream()
				.min(Comparator.comparingDouble(boss -> boss.distanceTo(this))).orElse(null);
	}

	private HenchmanEntity mate(ServerLevel level, int kind) {
		return level.getEntities(ModEntities.HENCHMAN, mob -> mob.kind() == kind && mob.isAlive() && mob.distanceTo(this) < 50).stream()
				.findFirst().orElse(null);
	}

	// ---------- dano recebido

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() == null && source.getDirectEntity() == null) {
			return super.hurtServer(level, source, amount);
		}

		if (isAway() || animId() == RISE || source.getEntity() instanceof CastleEntity) {
			return false;
		}

		Entity from = source.getDirectEntity() == null ? source.getEntity() : source.getDirectEntity();

		if (isGuarding() && from != null) {
			Vec3 way = from.position().subtract(position()).multiply(1, 0, 1).normalize();
			Vec3 front = ahead(1, 0).subtract(position()).normalize();

			if (way.dot(front) > 0.35) {
				if (tickCount - lastBlock > 5) {
					lastBlock = tickCount;
					Vec3 shield = position().add(front.scale(0.8)).add(0, 1, 0);
					level.sendParticles(ParticleTypes.CRIT, shield.x, shield.y, shield.z, 14, 0.25, 0.3, 0.25, 0.3);
					sound(ModEntities.HENCHMAN_BLOCK, 1.4F, 0.9F + random.nextFloat() * 0.2F);
				}

				return false;
			}
		}

		boolean damaged = super.hurtServer(level, source, amount);

		if (damaged && isAlive() && isFree()) {
			act(FLINCH);
		}

		return damaged;
	}

	private int lastBlock = -100;

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.HENCHMAN_HURT;
	}

	@Override
	public float getVoicePitch() {
		return switch (kind()) {
			case LID -> 0.85F;
			case HOOK -> 1.3F;
			default -> 1.08F;
		};
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.HENCHMAN_DEATH;
	}

	@Override
	public boolean isPickable() {
		return !isAway() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return !isAway() && animId() != STUCK && super.isPushable();
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	// ---------- luta

	private static double flat(Vec3 a, Vec3 b) {
		return a.subtract(b).horizontalDistance();
	}

	private boolean strike(ServerLevel level, CastleEntity castle, ServerPlayer player, float amount) {
		return player.hurtServer(level, castle == null ? damageSources().mobAttack(this)
				: new DamageSource(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
						.getOrThrow(CastleEntity.ATTACK), this), amount);
	}

	private void go(Vec3 to, double pace) {
		getNavigation().moveTo(to.x, to.y, to.z, pace * speed);
		act(WALK);
	}

	private void hold() {
		getNavigation().stop();

		if (animId() == WALK) {
			act(IDLE);
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		animTicks++;
		int anim = animId();
		CastleEntity castle = castle(level);

		if (castle == null || castle.isSecondPhase()) {
			// sem castelo não há capanga (a não ser os postos à mão, que ficam por aqui)
			if (castle != null || ++orphan > 1200) {
				discard();
				return;
			}
		}

		if (carried) {
			getNavigation().stop();

			if (castle == null || castle.anim() != CastleAnim.THROW) {
				carried = false; // o castelo mudou de ideia
				start(IDLE);
			}

			return;
		}

		if (flyTo != null) {
			flight(level, castle);
			return;
		}

		List<ServerPlayer> players = castle != null ? castle.fighters(level) : level.players().stream()
				.filter(player -> player.isAlive() && !player.isSpectator() && !player.isCreative() && player.distanceTo(this) < 32).toList();
		ServerPlayer target = players.stream().min(Comparator.comparingDouble(player -> player.distanceTo(this))).orElse(null);

		if (target == null) {
			hold();
			line(null);

			if (animTicks > 60 && anim != IDLE) {
				start(IDLE);
			}

			return;
		}

		int length = switch (anim) {
			case RISE -> 18;
			case SPEAK -> 34;
			case FLINCH -> 7;
			case STRIKE -> 40;
			case DIG -> 10;
			case STUCK -> 70;
			default -> 0;
		};

		if (length > 0) {
			getNavigation().stop();

			if (anim == STRIKE) {
				switch (kind()) {
					case LID -> thrust(level, castle, target);
					case HOOK -> cast(level, castle, target);
					default -> surface(level, castle, players);
				}
			}

			if (anim == STUCK && animTicks % 8 == 0) {
				debris(level, position(), Blocks.SAND.defaultBlockState(), 6, 0.3);
			}

			if (animTicks >= length) {
				line(null);
				caught = null;
				start(anim == DIG ? UNDER : IDLE);
			}

			return;
		}

		if (cooldown > 0) {
			cooldown--;
		}

		switch (kind()) {
			case LID -> protect(level, target);
			case HOOK -> fish(level, target);
			default -> dig(level, castle, target);
		}
	}

	/** O Tampa fica entre o jogador e os outros, sempre de frente. */
	private void protect(ServerLevel level, ServerPlayer target) {
		face(target.position(), 9 * speed);
		double distance = distanceTo(target);

		if (distance < 3.3 && cooldown <= 0) {
			getNavigation().stop();
			act(STRIKE);
			cooldown = (int) (62 / speed);
			return;
		}

		HenchmanEntity friend = mate(level, HOOK);
		Vec3 spot = friend == null || distance < 6 ? target.position()
				: friend.position().lerp(target.position(), 0.62);

		if (flat(spot, position()) > (friend == null || distance < 6 ? 2.4 : 1.2)) {
			go(spot, distance < 6 ? 0.85 : 1.05);
		} else {
			hold();
		}
	}

	private void thrust(ServerLevel level, CastleEntity castle, ServerPlayer target) {
		if (animTicks < THRUST - 3) {
			face(target.position(), 10);
		}

		if (animTicks == THRUST) {
			sound(ModEntities.HENCHMAN_THRUST, 1.4F, 1.0F);
			Vec3 front = ahead(1, 0).subtract(position()).normalize();

			for (ServerPlayer player : level.players()) {
				Vec3 way = player.position().subtract(position());

				if (player.isAlive() && !player.isSpectator() && !player.isCreative() && way.horizontalDistance() < 3.7 && Math.abs(way.y) < 2
						&& way.multiply(1, 0, 1).normalize().dot(front) > 0.72 && strike(level, castle, player, LID_DAMAGE)) {
					launch(player, 0.5, 0.25);
				}
			}
		}
	}

	/** O Anzol guarda distância e arremessa quando tem caminho livre. */
	private void fish(ServerLevel level, ServerPlayer target) {
		face(target.position(), 12);
		double distance = distanceTo(target);

		if (cooldown <= 0 && distance > 4 && distance < 18 && hasLineOfSight(target)) {
			getNavigation().stop();
			act(STRIKE);
			cooldown = (int) (120 / speed);
			return;
		}

		if (distance < 7) {
			Vec3 away = position().subtract(target.position()).multiply(1, 0, 1).normalize();
			Vec3 to = position().add(away.scale(5));
			CastleEntity castle = castle(level);

			// encurralado no muro, escapa de lado
			if (castle != null && flat(to, castle.home()) > 36) {
				to = position().add(-away.z * 5, 0, away.x * 5);
			}

			go(to, 1.1);
		} else if (distance > 14) {
			go(target.position(), 1);
		} else {
			hold();
		}
	}

	private void cast(ServerLevel level, CastleEntity castle, ServerPlayer near) {
		int t = animTicks;

		if (t < CAST) {
			face(near.position(), 14);
			castAt = near.position();
			return;
		}

		if (t == CAST) {
			sound(ModEntities.HENCHMAN_CAST, 1.4F, 1.0F);
		}

		int since = t - CAST;

		if (since <= CAST_FLIGHT) {
			Vec3 tip = ahead(1.2, 0.6).add(0, 1.5, 0);
			line(tip.lerp(castAt.add(0, 1, 0), since / (double) CAST_FLIGHT));
		}

		if (since == CAST_FLIGHT) {
			ServerPlayer hit = level.players().stream().filter(player -> player.isAlive() && !player.isSpectator() && !player.isCreative()
					&& player.position().distanceTo(castAt) < 1.5).findFirst().orElse(null);

			if (hit == null || !hasLineOfSight(hit)) {
				line(null);
				return;
			}

			caught = hit.getUUID();
			strike(level, castle, hit, HOOK_DAMAGE);
			soundAt(hit.position(), ModEntities.HENCHMAN_CATCH, 1.6F, 1.0F);
			// o combinado: assim que ele fisga, o Ancinho mergulha para sair atrás
			HenchmanEntity rake = mate(level, RAKE);

			if (rake != null && rake.isFree()) {
				rake.act(DIG);
				rake.stay = 14;
				rake.cooldown = 0;
			}
		}

		if (caught != null && since > CAST_FLIGHT && since <= CAST_FLIGHT + REEL) {
			ServerPlayer prey = level.getServer().getPlayerList().getPlayer(caught);

			if (prey == null || !prey.isAlive() || prey.level() != level) {
				caught = null;
				line(null);
				return;
			}

			HenchmanEntity lid = mate(level, LID);
			Vec3 to = lid == null ? ahead(3, 0) : lid.ahead(2.2, 0);
			Vec3 way = to.subtract(prey.position()).multiply(1, 0, 1);
			double pull = Math.min(1.05, way.length() * 0.22);

			if (way.length() > 0.8) {
				Vec3 step = way.normalize().scale(pull);
				prey.setDeltaMovement(step.x, prey.onGround() ? 0.12 : prey.getDeltaMovement().y, step.z);
				prey.syncVelocity = true;
			}

			line(prey.position().add(0, 1, 0));
		}

		if (since == CAST_FLIGHT + REEL + 1) {
			caught = null;
			line(null);
		}
	}

	/** O Ancinho cava, corre por baixo da areia e sai nas costas do jogador. */
	private void dig(ServerLevel level, CastleEntity castle, ServerPlayer target) {
		if (animId() == UNDER) {
			float yaw = target.getYRot() * Mth.DEG_TO_RAD;
			Vec3 back = target.position().add(Mth.sin(yaw) * 1.7, 0, -Mth.cos(yaw) * 1.7);
			back = new Vec3(back.x, getY(), back.z);
			Vec3 way = back.subtract(position());
			double step = Math.min(way.horizontalDistance(), 0.62 * speed);

			if (way.horizontalDistance() > 0.05) {
				Vec3 to = position().add(way.multiply(1, 0, 1).normalize().scale(step));
				setPos(to.x, getY(), to.z);
			}

			face(target.position(), 40);

			if (animTicks % 2 == 0) {
				debris(level, position(), Blocks.SAND.defaultBlockState(), 8, 0.4);
			}

			if (stay > 0) {
				stay--;
			} else if (way.horizontalDistance() < 0.9 && target.onGround() || animTicks > 160) {
				face(target.position(), 360);
				act(STRIKE);
				sound(ModEntities.HENCHMAN_SURFACE, 1.6F, 1.0F);
				debris(level, position(), Blocks.SAND.defaultBlockState(), 60, 0.6);
			}

			return;
		}

		face(target.position(), 9);
		double distance = distanceTo(target);

		if (cooldown <= 0) {
			getNavigation().stop();
			act(DIG);
			stay = 24;
			cooldown = (int) (130 / speed);
			sound(ModEntities.HENCHMAN_DIG, 1.3F, 1.0F);
		} else if (distance < 5) {
			Vec3 away = position().subtract(target.position()).multiply(1, 0, 1).normalize();
			go(position().add(away.scale(4)), 0.8);
		} else if (distance > 11) {
			go(target.position(), 0.95);
		} else {
			hold();
		}
	}

	private void surface(ServerLevel level, CastleEntity castle, List<ServerPlayer> players) {
		if (animTicks != RAKE_HIT) {
			return;
		}

		sound(ModEntities.HENCHMAN_RAKE, 1.6F, 1.0F);
		Vec3 at = ahead(1.5, 0);

		for (ServerPlayer player : players) {
			if (flat(player.position(), at) < 2.1 && Math.abs(player.getY() - getY()) < 2 && strike(level, castle, player, RAKE_DAMAGE)) {
				launch(player, 0.65, 0.62);
			}
		}
	}

	// ---------- arremessado pelo castelo

	void fly(Vec3 from, Vec3 to, int ticks) {
		flyFrom = from;
		flyTo = to;
		flyTicks = ticks;
		getNavigation().stop();
		setPos(from);
		start(FLY);
	}

	private void flight(ServerLevel level, CastleEntity castle) {
		double r = Math.min(1, animTicks / (double) flyTicks);
		Vec3 at = flyFrom.lerp(flyTo, r).add(0, 5 * 4 * r * (1 - r), 0);
		setPos(at);
		setDeltaMovement(Vec3.ZERO);
		fallDistance = 0;

		if (r < 1) {
			return;
		}

		flyTo = null;
		boolean hit = false;
		sound(ModEntities.HENCHMAN_STUCK, 2.0F, 1.0F);
		debris(level, position(), Blocks.SAND.defaultBlockState(), 80, 1);

		for (ServerPlayer player : castle == null ? List.<ServerPlayer>of() : castle.fighters(level)) {
			if (flat(player.position(), position()) < 2.2 && Math.abs(player.getY() - getY()) < 2.5
					&& strike(level, castle, player, THROWN_DAMAGE)) {
				hit = true;
				launch(player, 0.8, 0.5);
			}
		}

		// errou: fica de cabeça para baixo, com as pernas para fora
		cooldown = 60;
		start(hit ? RISE : STUCK);

		if (hit && castle != null) {
			castle.sound(ModEntities.CASTLE_MOCK, 2.0F, 1.0F);
		}
	}

	// ---------- morte

	@Override
	public void die(DamageSource source) {
		super.die(source);

		if (level() instanceof ServerLevel level) {
			line(null);
			getNavigation().stop();
			start(DEATH);
			debris(level, position().add(0, 0.8, 0), Blocks.SAND.defaultBlockState(), 40, 0.4);
		}
	}

	@Override
	protected void tickDeath() {
		deathTime++;

		if (deathTime >= 32 && !level().isClientSide() && !isRemoved()) {
			remove(RemovalReason.KILLED);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Kind", kind());
		output.putFloat("Speed", speed);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setKind(input.getIntOr("Kind", LID));
		speed = input.getFloatOr("Speed", 1);
	}
}
