package com.steelandblood.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.BossAreas;
import com.steelandblood.world.KeeperArena;

/**
 * O Faroleiro Afogado, mini chefe do Lago Fundo. As pedras do espaço dele protegem da luz e da âncora,
 * mas quebram; a âncora que acerta uma pedra fica presa e deixa ele aberto por 3 segundos.
 */
public class KeeperEntity extends AnimatedMob {
	/** Tamanho em relação ao modelo original: 2 blocos mais alto. */
	public static final float SCALE = 1.31F;
	public static final float LIGHT_DAMAGE = 2 * FilmedBoss.FORCE;
	public static final float ANCHOR_DAMAGE = 6 * FilmedBoss.FORCE;
	public static final float PINCH_DAMAGE = 4 * FilmedBoss.FORCE;
	public static final double RADIUS = 13;
	/** Metade da largura do facho, em graus. */
	public static final float BEAM_WIDTH = 9;
	public static final float BEAM_REACH = 17;
	/** Quanto tempo uma pedra aguenta a luz. */
	public static final int ROCK_TICKS = 60;

	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int WAKE = 2;
	public static final int BEAM = 3;
	public static final int SMASH = 4;
	public static final int STUCK = 5;
	public static final int AIM = 6;
	public static final int HOLD = 7;
	public static final int PINCH = 8;
	public static final int DEATH = 9;
	public static final List<String> FILES =
			List.of("idle", "walk", "wake", "beam", "smash", "stuck", "aim", "hold", "pinch", "death");

	public static final int BEAM_TICKS = 120;
	public static final int SMASH_HIT = 24;
	public static final int STUCK_TICKS = 60;
	/** A âncora chega, segura um instante e volta. */
	public static final int THROW_OUT = 5;
	public static final int THROW_BACK = 8;
	public static final int THROW_END = 20;
	private static final int TIDE_TICKS = 300;

	private static final ResourceKey<DamageType> ATTACK =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("faroleiro"));

	private static final EntityDataAccessor<BlockPos> ANCHOR =
			SynchedEntityData.defineId(KeeperEntity.class, EntityDataSerializers.BLOCK_POS);
	/** Onde a âncora vai cair. */
	private static final EntityDataAccessor<Vector3fc> LAND =
			SynchedEntityData.defineId(KeeperEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Boolean> LIT =
			SynchedEntityData.defineId(KeeperEntity.class, EntityDataSerializers.BOOLEAN);

	private int cooldown = 20;
	private int participants = 1;
	private int alone;
	private int tide;
	private int lastGroan = -100;
	/** Ataque escolhido que precisa chegar perto primeiro. */
	private int approach;
	private int last;
	private boolean dropped;
	private boolean passive;
	private ServerPlayer caught;
	private int caughtRock = -1;
	private final int[] cracks = new int[KeeperArena.ROCKS];
	private final Map<UUID, Integer> burning = new HashMap<>();

	public KeeperEntity(EntityType<? extends KeeperEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 250)
				.add(Attributes.MOVEMENT_SPEED, 0.23)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 32);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANCHOR, BlockPos.ZERO);
		builder.define(LAND, new Vector3f());
		builder.define(LIT, false);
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

	/** A lanterna está acesa: ele já viu alguém. */
	public boolean isLit() {
		return entityData.get(LIT);
	}

	public void setPassive(boolean value) {
		passive = value;
	}

	/** De onde sai a luz. */
	public Vec3 lamp() {
		return ahead(0.5, 0).add(0, 4.75 * SCALE, 0);
	}

	@Override
	protected float size() {
		return SCALE;
	}

	public void play(int anim) {
		if ((anim == IDLE || anim == WALK) && animId() == anim) {
			return;
		}

		start(anim);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean command = source.getEntity() == null && source.getDirectEntity() == null;

		if (!command && (animId() == WAKE || animId() == DEATH)) {
			return false;
		}

		if (!isLit() && !passive && !command) {
			wake();
			return false;
		}

		return super.hurtServer(level, source, amount);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if (tickCount - lastGroan < 30) {
			return null;
		}

		lastGroan = tickCount;
		return ModEntities.KEEPER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.KEEPER_DEATH;
	}

	@Override
	protected float getSoundVolume() {
		return 1.4F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		// os passos seguem a animação
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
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

	private Vec3 home() {
		return Vec3.atBottomCenterOf(anchor());
	}

	private List<ServerPlayer> fighters(ServerLevel level) {
		List<ServerPlayer> list = new ArrayList<>();

		for (ServerPlayer player : level.players()) {
			Vec3 offset = player.position().subtract(home());

			if (player.isAlive() && !player.isSpectator() && !player.isCreative() && offset.horizontalDistance() <= 16
					&& Math.abs(offset.y) < 9) {
				list.add(player);
			}
		}

		return list;
	}

	public static float healthFor(int players) {
		return 250 * (1 + 0.5F * (Math.clamp(players, 1, 4) - 1));
	}

	private void scale(int players) {
		if (players > participants) {
			float extra = healthFor(players) - healthFor(participants);
			participants = players;
			getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(players));
			setHealth(getHealth() + extra);
		}
	}

	private void wake() {
		entityData.set(LIT, true);
		getNavigation().stop();
		play(WAKE);
		sound(ModEntities.KEEPER_LIGHT, 2.0F, 1.0F);
	}

	private void reset(ServerLevel level) {
		participants = 1;
		entityData.set(LIT, false);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());
		Vec3 home = home();
		teleportTo(home.x, home.y, home.z);
		play(IDLE);
		uncrack(level);
		KeeperArena.restore(level, anchor());
	}

	private void uncrack(ServerLevel level) {
		for (int i = 0; i < cracks.length; i++) {
			if (cracks[i] > 0) {
				cracks[i] = 0;
				KeeperArena.crack(level, anchor(), i, 0);
			}
		}
	}

	private void shatter(ServerLevel level, int rock) {
		cracks[rock] = 0;
		KeeperArena.shatter(level, anchor(), rock);
	}

	private Vec3 inside(Vec3 point, double radius) {
		Vec3 offset = point.subtract(home()).multiply(1, 0, 1);
		double length = offset.length();
		return home().add(length > radius ? offset.scale(radius / length) : offset);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (isDeadOrDying()) {
			return;
		}

		animTicks++;
		List<ServerPlayer> players = fighters(level);

		if (players.isEmpty()) {
			getNavigation().stop();
			play(IDLE);
			caught = null;

			if (++alone == 100 && isLit()) {
				reset(level);
			}

			return;
		}

		alone = 0;

		if (!isLit() && !passive) {
			if (players.stream().anyMatch(player -> player.position().distanceTo(home()) < 14)) {
				wake();
			}

			return;
		}

		scale(players.size());
		tideTick(level);
		ServerPlayer target = players.stream().min(Comparator.comparingDouble(this::distanceTo)).orElseThrow();

		switch (animId()) {
			case IDLE, WALK -> roam(level, players, target);
			case WAKE -> {
				face(target.position(), 8);

				if (animTicks == 8) {
					sound(ModEntities.KEEPER_ROAR, 2.4F, 1.0F);
				}

				rest(40, 20);
			}
			case BEAM -> beamTick(level, players, target);
			case SMASH -> smashTick(level, players, target);
			case STUCK -> {
				if (animTicks % 14 == 0) {
					sound(ModEntities.KEEPER_CHAIN, 0.8F, 0.7F);
				}

				rest(STUCK_TICKS, 14);
			}
			case AIM -> {
				if (animTicks < 15) {
					face(target.position(), 14);
				}

				if (animTicks == 15) {
					release(level, target);
				}

				if (animTicks >= 18) {
					play(HOLD);
				}
			}
			case HOLD -> holdTick(level, players);
			case PINCH -> pinchTick(level);
			default -> {
			}
		}
	}

	private void rest(int length, int pause) {
		if (animTicks >= length) {
			cooldown = participants > 1 ? pause * 3 / 4 : pause;
			play(IDLE);
		}
	}

	/** O mar traz uma pedra nova de tempos em tempos; sem nenhuma de pé, traz logo duas. */
	private void tideTick(ServerLevel level) {
		if (!BossAreas.contains(level, anchor())) {
			return;
		}

		int standing = KeeperArena.standing(level, anchor());

		if (standing == KeeperArena.ROCKS) {
			tide = 0;
			return;
		}

		if (++tide < (standing == 0 ? 60 : TIDE_TICKS)) {
			return;
		}

		tide = 0;
		int wanted = standing == 0 ? 2 : 1;
		int first = random.nextInt(KeeperArena.ROCKS);
		sound(ModEntities.KEEPER_TIDE, 2.0F, 1.0F);

		for (int i = 0; i < KeeperArena.ROCKS && wanted > 0; i++) {
			if (KeeperArena.raise(level, anchor(), (first + i) % KeeperArena.ROCKS, true)) {
				wanted--;
			}
		}
	}

	private void roam(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		double distance = distanceTo(target);

		if (animId() == WALK && animTicks % 10 == 5) {
			sound(ModEntities.KEEPER_STEP, 0.9F, 0.9F + random.nextFloat() * 0.2F);
		}

		if (approach > 0) {
			// vai até o jogador para bater com a âncora
			if (distance < 4.4 * SCALE || --approach == 0) {
				approach = 0;
				begin(SMASH, target);
				return;
			}
		} else if (cooldown > 0) {
			cooldown--;
		} else if (!passive) {
			int roll = random.nextInt(100);

			if (roll < 38 && last != BEAM) {
				begin(BEAM, players.get(random.nextInt(players.size())));
				return;
			}

			if (roll < 66 && last != AIM && distance > 4.5 * SCALE) {
				begin(AIM, target);
				return;
			}

			approach = 90;
		}

		face(target.position(), 10);

		if (distance > (approach > 0 ? 3.6 * SCALE : 7)) {
			if (tickCount % 6 == 0 || getNavigation().isDone()) {
				Vec3 goal = inside(target.position(), RADIUS - 1.5);
				getNavigation().moveTo(goal.x, goal.y, goal.z, approach > 0 ? 1.25 : 0.9);
			}

			play(WALK);
		} else {
			getNavigation().stop();
			play(IDLE);
		}
	}

	/** Começa um ataque agora (usado pela própria IA e pelos testes). */
	public void begin(int attack, ServerPlayer target) {
		last = attack;
		approach = 0;
		getNavigation().stop();
		burning.clear();
		caught = null;
		caughtRock = -1;

		// a luz começa ao lado do jogador e vem chegando
		turnTo(yawTo(target.position()) + (attack == BEAM ? random.nextBoolean() ? 50 : -50 : 0));
		play(attack);

		switch (attack) {
			case BEAM -> sound(ModEntities.KEEPER_LIGHT, 2.0F, 0.9F);
			case SMASH -> sound(ModEntities.KEEPER_HURT, 1.4F, 0.8F);
			case AIM -> sound(ModEntities.KEEPER_CHAIN, 1.4F, 1.0F);
			default -> {
			}
		}
	}

	private BlockHitResult ray(Vec3 from, Vec3 to) {
		return level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
	}

	private void beamTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		face(target.position(), 1.7F);

		if (animTicks % 24 == 0) {
			sound(ModEntities.KEEPER_LIGHT, 0.8F, 0.6F);
		}

		if (animTicks < 10 || animTicks > BEAM_TICKS - 10) {
			if (animTicks >= BEAM_TICKS) {
				uncrack(level);
				rest(BEAM_TICKS, 34);
			}

			return;
		}

		boolean[] lit = new boolean[KeeperArena.ROCKS];

		for (ServerPlayer player : players) {
			float off = Math.abs(Mth.wrapDegrees(yawTo(player.position()) - getYRot()));
			double distance = player.position().subtract(position()).horizontalDistance();

			if (off > BEAM_WIDTH + 1 || distance > BEAM_REACH) {
				burning.remove(player.getUUID());
				continue;
			}

			BlockHitResult hit = ray(lamp(), player.getEyePosition());

			if (hit.getType() == HitResult.Type.BLOCK) {
				burning.remove(player.getUUID());
				int rock = KeeperArena.rockAt(level, anchor(), hit.getBlockPos());

				if (rock >= 0) {
					lit[rock] = true;
				}

				continue;
			}

			// um coração por segundo, começando logo que a luz encosta
			int time = burning.merge(player.getUUID(), 1, Integer::sum);

			if (time % 20 == 4) {
				damage(level, player, ATTACK, LIGHT_DAMAGE);
				soundAt(player.position(), ModEntities.KEEPER_BURN, 1.0F, 1.0F);
				level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1, player.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
			}
		}

		for (int i = 0; i < lit.length; i++) {
			if (!lit[i]) {
				continue;
			}

			// a pedra que protege alguém vai rachando
			if (++cracks[i] >= ROCK_TICKS) {
				shatter(level, i);
			} else if (cracks[i] % 6 == 0) {
				KeeperArena.crack(level, anchor(), i, cracks[i] / (float) ROCK_TICKS);
				Vec3 center = KeeperArena.center(anchor(), i);
				level.sendParticles(ParticleTypes.WAX_ON, center.x, center.y + 1.5, center.z, 6, 0.8, 0.9, 0.8, 0);
			}
		}
	}

	private void smashTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		if (animTicks < 17) {
			face(target.position(), 9);
		}

		if (animTicks == SMASH_HIT - 4) {
			sound(ModEntities.BED_SWING, 1.6F, 0.7F);
		}

		if (animTicks == SMASH_HIT) {
			Vec3 at = ahead(3.7, 0);
			debris(level, at, Blocks.SANDSTONE.defaultBlockState(), 90, 1.0);
			soundAt(at, ModEntities.KEEPER_ANCHOR, 2.4F, 1.0F);

			for (ServerPlayer player : players) {
				if (player.position().distanceTo(at) <= 2.5 * SCALE && damage(level, player, ATTACK, ANCHOR_DAMAGE)) {
					launch(player, 0.9, 0.45);
				}
			}

			int rock = KeeperArena.near(level, anchor(), at, 2.6 * SCALE);

			if (rock >= 0) {
				shatter(level, rock);
				play(STUCK);
				return;
			}
		}

		rest(50, 26);
	}

	/** Solta a âncora: ela vai em linha reta até onde o jogador está agora, ou até a pedra no caminho. */
	private void release(ServerLevel level, ServerPlayer target) {
		Vec3 from = position().add(0, 3 * SCALE, 0);
		Vec3 to = target.position().add(0, 0.9, 0);
		BlockHitResult hit = ray(from, to);
		int rock = hit.getType() == HitResult.Type.BLOCK ? KeeperArena.rockAt(level, anchor(), hit.getBlockPos()) : -1;
		caughtRock = rock;
		entityData.set(LAND, (hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to).toVector3f());
		sound(ModEntities.KEEPER_THROW, 1.8F, 1.0F);
	}

	private void holdTick(ServerLevel level, List<ServerPlayer> players) {
		int t = animTicks;

		if (t == THROW_OUT) {
			if (caughtRock >= 0 && KeeperArena.stands(level, anchor(), caughtRock)) {
				// levou a pedra no lugar do jogador
				shatter(level, caughtRock);
				soundAt(land(), ModEntities.KEEPER_CHAIN, 1.6F, 1.0F);
			} else {
				caughtRock = -1;

				for (ServerPlayer player : players) {
					if (player.position().add(0, 0.9, 0).distanceTo(land()) <= 1.5) {
						caught = player;
						sound(ModEntities.KEEPER_CHAIN, 1.8F, 1.0F);
						break;
					}
				}
			}
		}

		if (caught != null && t > THROW_OUT) {
			if (!caught.isAlive() || caught.level() != level) {
				caught = null;
			} else {
				Vec3 way = ahead(2.2, 0).subtract(caught.position());
				double distance = way.horizontalDistance();

				if (distance > 1) {
					Vec3 pull = way.multiply(1, 0, 1).normalize().scale(Math.min(1.1, distance / 3));
					caught.setDeltaMovement(pull.x, 0.12, pull.z);
					caught.syncVelocity = true;
				}
			}
		}

		if (t >= THROW_END) {
			if (caughtRock >= 0) {
				Vec3 at = ahead(1.6, 0);
				debris(level, at.add(0, 1, 0), Blocks.STONE.defaultBlockState(), 60, 0.7);
				soundAt(at, ModEntities.KEEPER_ROCK, 1.4F, 1.2F);
			}

			if (caught != null && distanceTo(caught) < 5 * SCALE) {
				play(PINCH);
			} else {
				cooldown = 24;
				play(IDLE);
			}

			caughtRock = -1;
		}
	}

	private void pinchTick(ServerLevel level) {
		if (animTicks == 9 && caught != null && caught.isAlive() && distanceTo(caught) < 4.2 * SCALE) {
			sound(ModEntities.KEEPER_PINCH, 1.8F, 1.0F);

			if (damage(level, caught, ATTACK, PINCH_DAMAGE)) {
				launch(caught, 0.9, 0.4);
			}

			caught = null;
		}

		rest(22, 24);
	}

	// ---------- morte e recompensa

	@Override
	public void die(DamageSource source) {
		super.die(source);

		if (level() instanceof ServerLevel level) {
			caught = null;
			uncrack(level);
			getNavigation().stop();
			play(DEATH);
		}
	}

	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}

		if (animId() != DEATH) {
			play(DEATH);
		}

		animTicks++;
		setDeltaMovement(Vec3.ZERO);

		if (animTicks > 24 && animTicks < 44) {
			splash(level, position(), 16, 0.9);
			level.sendParticles(ParticleTypes.BUBBLE_POP, getX(), getY() + 1.4, getZ(), 5, 0.8, 1, 0.8, 0.02);
		}

		if (animTicks == 40 && !dropped) {
			dropped = true;
			KeeperArena.light(level, true);
			// uma lanterna para cada jogador que lutou
			scatter(level, new ItemStack(ModItems.KEEPER_LANTERN), participants, 1);

			for (int i = 0; i < 20; i++) {
				level.addFreshEntity(new ExperienceOrb(level, getX(), getY() + 1, getZ(), 4));
			}
		}

		if (animTicks >= 48) {
			KeeperArena.restore(level, anchor());
			remove(RemovalReason.KILLED);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Anchor", BlockPos.CODEC, anchor());
		output.putBoolean("Lit", isLit());
		output.putInt("Participants", participants);
		output.putBoolean("Dropped", dropped);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setAnchor(input.read("Anchor", BlockPos.CODEC).orElse(blockPosition()));
		entityData.set(LIT, input.getBooleanOr("Lit", false));
		participants = input.getIntOr("Participants", 1);
		dropped = input.getBooleanOr("Dropped", false);
	}
}
