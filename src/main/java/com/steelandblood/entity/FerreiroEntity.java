package com.steelandblood.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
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
public class FerreiroEntity extends PathfinderMob {
	public static final float KICK_DAMAGE = 4;
	public static final float HAMMER_DAMAGE = 6;
	public static final float SLAM_DAMAGE = 6;
	public static final float SPIN_DAMAGE = 14;
	public static final float PULL_DAMAGE = 4;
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

	private static final ResourceKey<DamageType> ATTACK =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("ferreiro"));

	// servidor
	private int animTicks;
	private int cooldown = 40;
	private int attacks;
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

	// cliente
	private int clientAnimStart;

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
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			clientAnimStart = tickCount;
		}
	}

	// ---------- estado visível

	public BossAnim anim() {
		return BossAnim.values()[entityData.get(ANIM) & 0xFF];
	}

	/** Ticks desde o começo da animação atual. */
	public float animTime(float partial) {
		return (level().isClientSide() ? tickCount - clientAnimStart : animTicks) + partial;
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
		Vec3 a = from.subtract(position()).yRot(yaw);
		Vec3 b = to.subtract(position()).yRot(yaw);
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
		return anim() == BossAnim.ROAR || anim() == BossAnim.DEATH;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean command = source.getEntity() == null && source.getDirectEntity() == null;

		if (isInvulnerablePhase() && !command) {
			return false;
		}

		boolean head = isHeadshot(source);
		boolean damaged = super.hurtServer(level, source, head ? amount * HEAD_MULTIPLIER : amount);

		if (damaged && head) {
			headshots++;
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 2.8, getZ(), 24, 0.5, 0.3, 0.5, 0.4);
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
		return ModEntities.DEATH;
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
		return participants >= 3 ? 60 : participants == 2 ? 70 : 80;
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

		animTicks++;
		List<ServerPlayer> players = fighters(level);
		scale(players.size());

		if (anim() == BossAnim.WALK && animTicks % 12 == 0) {
			sound(ModEntities.STEP, 1.0F, 0.95F + random.nextFloat() * 0.1F);

			if (isChained() && animTicks % 24 == 0) {
				sound(ModEntities.CHAIN_DRAG, 1.0F, 1.0F);
			}
		}

		if (players.isEmpty()) {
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

		if (!phaseTwo && getHealth() <= getMaxHealth() / 2) {
			phaseTwo = true;
			entityData.set(PULLED, 0);
			pulled = null;
			play(BossAnim.ROAR);
			entityData.set(SONG, 2);
		} else if (song() == 0 && (getHealth() < getMaxHealth() || players.stream().anyMatch(this::inArena))) {
			// a música começa quando a luta começa
			entityData.set(SONG, phaseTwo ? 2 : 1);
		}

		ServerPlayer target = players.stream().min(Comparator.comparingDouble(this::distanceTo)).orElseThrow();

		switch (anim()) {
			case IDLE, WALK -> chase(level, players, target);
			default -> attackTick(level, players, target);
		}
	}

	private void chase(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		ServerPlayer farthest = players.stream().max(Comparator.comparingDouble(this::distanceTo)).orElseThrow();
		double distance = distanceTo(target);

		if (cooldown > 0) {
			cooldown--;
		} else if (!passive) {
			BossAnim next = null;

			if (phaseTwo && distanceTo(farthest) > 15) {
				pull(farthest);
				return;
			} else if (phaseTwo && distance <= 5.5) {
				next = ++attacks % 3 == 0 ? BossAnim.SPIN : BossAnim.SLAM;
			} else if (!phaseTwo && distance <= 5.5) {
				next = distance <= 4 && ++attacks % 2 == 0 ? BossAnim.KICK : BossAnim.HAMMER;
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

		if (distance > 3.5 && position().distanceTo(goal) > 1.0) {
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
			case KICK -> sound(ModEntities.KICK_SWING, 1.5F, 1.0F);
			case HAMMER, SLAM -> sound(ModEntities.HAMMER_SWING, 1.6F, 1.0F);
			case SPIN -> sound(ModEntities.SPIN_SOUND, 3.0F, 1.0F);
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

	/** Ponto no chão a certa distância à frente e ao lado. */
	private Vec3 ahead(double forward, double side) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		return position().add(-Mth.sin(yaw) * forward + Mth.cos(yaw) * side, 0,
				Mth.cos(yaw) * forward + Mth.sin(yaw) * side);
	}

	private boolean inFront(Entity entity, double range) {
		Vec3 to = entity.position().subtract(position()).multiply(1, 0, 1);
		Vec3 look = ahead(1, 0).subtract(position());
		return to.length() <= range && (to.length() < 1.8 || to.normalize().dot(look) > 0.45);
	}

	private boolean strike(ServerLevel level, ServerPlayer player, float damage) {
		return !hit.contains(player.getUUID()) && hit.add(player.getUUID())
				&& player.hurtServer(level, new DamageSource(level.registryAccess()
						.lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ATTACK), this), damage);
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
						if (inFront(player, 5.0) && strike(level, player, KICK_DAMAGE)) {
							launch(player, 0.75, 0.35);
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
						if ((player.position().distanceTo(point) <= 2.8 || inFront(player, 3.5))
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
						if (player.position().distanceTo(point) <= 5.0 && strike(level, player, SLAM_DAMAGE)) {
							launch(player, 0.5, 0.45);
						}
					}
				}
			}
			case SPIN -> {
				if (t >= 30 && t <= 66) {
					level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 1.4, getZ(), 14, 2.4, 0.3, 2.4, 0.02);

					if (t == 32) {
						sound(ModEntities.SPIN_WIND, 2.0F, 1.0F);
					}
				}

				// duas voltas: cada jogador leva o dano uma vez
				if (t >= 36 && t <= 66) {
					for (ServerPlayer player : players) {
						if (player.distanceTo(this) <= 5.5 && strike(level, player, SPIN_DAMAGE)) {
							launch(player, 1.1, 0.6);
						}
					}
				}
			}
			case PULL -> pullTick(level, t);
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
			cooldown = anim == BossAnim.ROAR ? 20 : interval();
			entityData.set(PULLED, 0);
			pulled = null;
			play(BossAnim.IDLE);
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
			play(BossAnim.DEATH);

			if (song() != 0) {
				entityData.set(SONG, 3);
			}

			reward(level);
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
		scatter(level, new ItemStack(ModItems.FORGE_EYE), participants > 1 ? 2 : 1);

		// XP de 20 esqueletos, do meio para fora
		for (int i = 0; i < 20; i++) {
			ExperienceOrb.award(level, position().add(random.nextGaussian() * 2, 0.5, random.nextGaussian() * 2), 5);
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
			ItemEntity item = new ItemEntity(level, getX(), getY() + 1.5, getZ(), part,
					Math.cos(angle) * speed, 0.35, Math.sin(angle) * speed);
			item.setDefaultPickUpDelay();
			level.addFreshEntity(item);
		}
	}

	@Override
	protected void tickDeath() {
		animTicks++;

		if (++deathTime >= BossAnim.DEATH.length && level() instanceof ServerLevel level && !isRemoved()) {
			level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 60, 1.0, 0.8, 1.0, 0.02);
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
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		Optional<BlockPos> anchor = input.read("Anchor", BlockPos.CODEC);
		setAnchor(anchor.orElse(blockPosition()));
		phaseTwo = input.getBooleanOr("PhaseTwo", false);
		participants = input.getIntOr("Participants", 1);
		entityData.set(CHAINED, !phaseTwo);
	}
}
