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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.item.ModItems;
import com.steelandblood.world.DrainArena;
import com.steelandblood.world.Storm;

/**
 * O Polvo do Ralo, chefe do Lago Fundo. Fica preso no ralo no meio de uma arena de água cuja corrente
 * leva todos em espiral até ele. Danos em pontos de vida (2 pontos = 1 coração).
 */
public class OctopusEntity extends AnimatedMob implements FilmedBoss {
	/** O dobro do modelo original. */
	public static final float SCALE = 2;
	public static final float LID_DAMAGE = 6 * FilmedBoss.FORCE;
	public static final float BOAT_DAMAGE = 8 * FilmedBoss.FORCE;
	public static final float INK_DAMAGE = 2 * FilmedBoss.FORCE;
	public static final float BITE_DAMAGE = 10 * FilmedBoss.FORCE;
	public static final float WAVE_DAMAGE = 6 * FilmedBoss.FORCE;
	public static final float HEAD_MULTIPLIER = 1.5F;
	/** Quem chega a essa distância do ralo no redemoinho é mordido. */
	public static final double MOUTH = 7.2;
	/** A água envenenada: Veneno II, por 5 segundos a cada contato. */
	public static final int POISON_TICKS = 100;
	private static final int GRACE_TICKS = 80;
	private static final double BOAT_RADIUS = 3.4;
	private static final double FIGHT_RANGE = 24.5;
	private static final int[] INK_SHOTS = { 20, 24, 29, 33, 38 };
	/** Na morte, os tentáculos escorregam um por um. */
	private static final int[] SLIPS = { 79, 84, 88, 92, 96, 100, 104, 115 };
	static final ResourceKey<DamageType> ATTACK =
			ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("polvo"));

	private static final EntityDataAccessor<BlockPos> ANCHOR =
			SynchedEntityData.defineId(OctopusEntity.class, EntityDataSerializers.BLOCK_POS);
	/** Onde o barco vai cair. */
	private static final EntityDataAccessor<Vector3fc> LAND =
			SynchedEntityData.defineId(OctopusEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Boolean> SECOND =
			SynchedEntityData.defineId(OctopusEntity.class, EntityDataSerializers.BOOLEAN);

	private static HeadTrack heads;

	@Override
	protected float size() {
		return SCALE;
	}

	@Override
	protected float pace() {
		return anim().pace;
	}

	private int cooldown = 30;
	private int participants = 1;
	private int alone;
	private int boats;
	/** Tempo para sair da água antes de o veneno começar. */
	private int grace;
	private int lastGroan = -100;
	private int headshots;
	private boolean introduced;
	/** A apresentação já passou: quem morre e volta entra direto na luta. */
	private boolean seen;
	private boolean dropped;
	/** Só para os testes: não escolhe ataques sozinho. */
	private boolean passive;
	private OctoAnim last = OctoAnim.IDLE;
	private final Set<UUID> hit = new HashSet<>();

	public OctopusEntity(EntityType<? extends OctopusEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		setNoGravity(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 800)
				.add(Attributes.MOVEMENT_SPEED, 0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.FOLLOW_RANGE, 48);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANCHOR, BlockPos.ZERO);
		builder.define(LAND, new Vector3f());
		builder.define(SECOND, false);
	}

	// ---------- estado visível

	public OctoAnim anim() {
		return OctoAnim.values()[animId()];
	}

	public BlockPos anchor() {
		return entityData.get(ANCHOR);
	}

	public void setAnchor(BlockPos pos) {
		entityData.set(ANCHOR, pos);
	}

	/** Meio do ralo, na altura da água. */
	public Vec3 home() {
		return Vec3.atBottomCenterOf(anchor());
	}

	public Vec3 land() {
		return new Vec3(entityData.get(LAND));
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

	/** Força da corrente da arena agora: 1 é a normal. */
	public float current() {
		return switch (anim()) {
			case SLEEP -> 0.35F;
			case INTRO, DEATH -> 0;
			default -> isDeadOrDying() ? 0 : isSecondPhase() ? 1.25F : 1;
		};
	}

	/** Redemoinho puxando para a boca. */
	public boolean isWhirling() {
		float t = animTime(0);
		return anim() == OctoAnim.WHIRL && t >= OctoAnim.WHIRL_FIRST && t <= OctoAnim.WHIRL_LAST;
	}

	@Override
	public boolean inIntro() {
		return anim() == OctoAnim.INTRO;
	}

	@Override
	public boolean isShowing(Entity viewer, float partial) {
		boolean scene = anim() == OctoAnim.INTRO || anim() == OctoAnim.DEATH;
		return scene && viewer.level() == level() && !viewer.isSpectator() && viewer.position().distanceTo(home()) <= 42;
	}

	/** Durante as cenas ninguém se machuca. */
	public static boolean isWatching(ServerPlayer player) {
		return !player.level().getEntities(ModEntities.OCTOPUS, boss -> boss.isShowing(player, 0)).isEmpty();
	}

	public void play(OctoAnim anim) {
		if (anim.loop && anim() == anim) {
			return;
		}

		start(anim.ordinal());
		hit.clear();
	}

	private OctoAnim resting() {
		return introduced || passive ? OctoAnim.IDLE : OctoAnim.SLEEP;
	}

	// ---------- dano recebido

	private boolean hitsHead(Vec3 from, Vec3 to) {
		if (heads == null) {
			heads = new HeadTrack("/sab_boss/polvo_cabeca.txt", OctoAnim.FILES);
		}

		AABB head = heads.box(animId(), animTicks);

		if (head == null) {
			return false;
		}

		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 a = from.subtract(position()).yRot(yaw).scale(1 / SCALE);
		Vec3 b = to.subtract(position()).yRot(yaw).scale(1 / SCALE);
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

	public boolean isInvulnerablePhase() {
		return anim() == OctoAnim.INTRO || anim() == OctoAnim.HALF || anim() == OctoAnim.DEATH || anim() == OctoAnim.SLEEP;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean command = source.getEntity() == null && source.getDirectEntity() == null;

		if (!command && isInvulnerablePhase()) {
			// mexer na tampa acorda o bicho
			if (!introduced && !passive && source.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
				introduce(level, player);
			}

			return false;
		}

		boolean head = isHeadshot(source);
		boolean damaged = super.hurtServer(level, source, head ? amount * HEAD_MULTIPLIER : amount);

		if (damaged && head) {
			headshots++;
			Vec3 face = ahead(1.2, 0);
			level.sendParticles(ParticleTypes.CRIT, face.x, face.y + 6, face.z, 24, 1.2, 0.8, 1.2, 0.4);

			if (source.getEntity() instanceof ServerPlayer player) {
				player.sendOverlayMessage(Component.translatable("message.sab.headshot"));
			}
		}

		return damaged;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if (tickCount - lastGroan < 40) {
			return null;
		}

		lastGroan = tickCount;
		return ModEntities.OCTO_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return null; // o som vem na cena final
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return anim() == OctoAnim.SLEEP || anim() == OctoAnim.IDLE ? ModEntities.OCTO_BUBBLES : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 120;
	}

	@Override
	protected float getSoundVolume() {
		return 1.6F;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	/** O corpo tampa o ralo: ninguém passa por ele. */
	@Override
	public boolean canBeCollidedWith(Entity other) {
		return !isDeadOrDying();
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	public boolean isPushedByFluid() {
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

	@Override
	public void travel(Vec3 input) {
		setDeltaMovement(Vec3.ZERO); // preso no ralo
	}

	// ---------- luta

	private List<ServerPlayer> fighters(ServerLevel level) {
		Vec3 center = home();
		List<ServerPlayer> list = new ArrayList<>();

		for (ServerPlayer player : level.players()) {
			Vec3 offset = player.position().subtract(center);

			if (player.isAlive() && !player.isSpectator() && !player.isCreative()
					&& offset.horizontalDistance() <= FIGHT_RANGE && Math.abs(offset.y) < 14) {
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
		return participants >= 3 ? 16 : participants == 2 ? 20 : 26;
	}

	private void scale(int players) {
		if (players > participants) {
			float extra = healthFor(players) - healthFor(participants);
			participants = players;
			getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(players));
			setHealth(getHealth() + extra);
		}
	}

	private void reset(ServerLevel level) {
		participants = 1;
		cooldown = 30;
		introduced = false;
		entityData.set(SECOND, false);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(healthFor(1));
		setHealth(getMaxHealth());
		removeAllEffects();
		play(OctoAnim.SLEEP);
		DrainArena.taint(level, anchor(), false);
		DrainArena.openGate(level, anchor());
	}

	/** Cada golpe pega cada jogador uma vez só. */
	private boolean strike(ServerLevel level, ServerPlayer player, float amount) {
		return !hit.contains(player.getUUID()) && hit.add(player.getUUID()) && damage(level, player, ATTACK, amount);
	}

	/** O golpe passa rente à água: pega quem está na superfície; pular ou mergulhar livra. */
	private boolean atSurface(ServerPlayer player, double jump) {
		double water = anchor().getY();
		return player.getY() < water + jump && player.getBoundingBox().maxY > water - 0.35;
	}

	private double reach(Entity entity) {
		return entity.position().subtract(home()).horizontalDistance();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		if (isDeadOrDying()) {
			return;
		}

		Vec3 home = home();

		if (position().distanceToSqr(home) > 1.0E-4 && anchor().getY() != 0) {
			setPos(home.x, home.y, home.z);
		}

		hole(level);
		List<ServerPlayer> players = fighters(level);

		if (introduced) {
			scale(players.size());
		}

		if (players.isEmpty()) {
			animTicks++;

			if (anim() != OctoAnim.INTRO && anim() != OctoAnim.HALF || animTicks >= anim().length) {
				play(resting());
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
			play(OctoAnim.SLEEP);
			players.stream().filter(player -> reach(player) < 18 && player.getY() < anchor().getY() + 3).findFirst()
					.ifPresent(player -> introduce(level, player));
			return;
		}

		if (anim() == OctoAnim.SLEEP) {
			play(OctoAnim.IDLE); // o mundo foi reaberto no meio da luta
		}

		ServerPlayer target = players.stream().min(Comparator.comparingDouble(this::reach)).orElseThrow();

		if (anim() != OctoAnim.INTRO) {
			venom(level, players);
		}

		beats += pace();

		while (beats >= 1) {
			beats--;
			animTicks++;

			if (anim() == OctoAnim.IDLE) {
				waiting(players, target);
			} else {
				attackTick(level, players, target);
			}
		}
	}

	/** Durante a luta a água fica roxa: quem encosta nela leva Veneno II; de pé nas tábuas ou com a lanterna, não. */
	private void venom(ServerLevel level, List<ServerPlayer> players) {
		if (level.getGameTime() % 20 == 0) {
			DrainArena.taint(level, anchor(), true);
		}

		if (grace > 0) {
			grace--;
			return;
		}

		for (ServerPlayer player : players) {
			if (!player.isInWater()) {
				continue;
			}

			MobEffectInstance now = player.getEffect(MobEffects.POISON);

			// só renova quando está acabando: renovar todo tick impediria o veneno de agir
			if (now == null || now.getAmplifier() < 1 || now.getDuration() <= 5) {
				if (now == null) {
					soundAt(player.position(), ModEntities.OCTO_SPLAT, 1.2F, 0.7F);
					level.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 0.8, player.getZ(), 30, 0.5, 0.6, 0.5, 0.1);
					player.sendOverlayMessage(Component.translatable("message.sab.poison_water"));
				}

				player.removeEffect(MobEffects.POISON);
				player.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, 1), this);
			}
		}
	}

	/** Quem cair dentro do ralo volta para a borda. */
	private void hole(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && reach(player) < 5.6 && player.getY() < anchor().getY() - 1.3
					&& player.getY() > anchor().getY() - 14) {
				Vec3 side = player.position().subtract(home()).multiply(1, 0, 1);
				side = side.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : side.normalize();
				Vec3 rim = home().add(side.scale(7.4));
				player.teleportTo(rim.x, rim.y + 0.4, rim.z);
				launch(player, 0.5, 0.35);
				sound(ModEntities.OCTO_POP, 1.2F, 1.2F);
			}
		}
	}

	private void waiting(List<ServerPlayer> players, ServerPlayer target) {
		if (!isSecondPhase() && getHealth() <= getMaxHealth() / 2) {
			play(OctoAnim.HALF);
			return;
		}

		face(target.position(), 2.5F);

		if (cooldown > 0) {
			cooldown--;
		} else if (!passive) {
			begin(choose(), players.get(random.nextInt(players.size())));
		}
	}

	/** Sorteio sem repetir o golpe anterior. */
	private OctoAnim choose() {
		List<OctoAnim> bag = new ArrayList<>(List.of(OctoAnim.LID, OctoAnim.LID, OctoAnim.BOAT_NEAR, OctoAnim.BOAT_NEAR, OctoAnim.INK));

		if (isSecondPhase()) {
			bag.addAll(List.of(OctoAnim.WHIRL, OctoAnim.WHIRL, OctoAnim.WAVE, OctoAnim.WAVE));
		}

		bag.removeIf(anim -> anim == last);
		return bag.get(random.nextInt(bag.size()));
	}

	/** Começa um ataque agora (usado pela própria IA e pelos testes). */
	public void begin(OctoAnim attack, ServerPlayer target) {
		last = attack.isBoat() ? OctoAnim.BOAT_NEAR : attack;

		if (attack.isBoat()) {
			boats = isSecondPhase() ? 3 : 2;
			boat(target);
			return;
		}

		play(attack);

		switch (attack) {
			case LID -> sound(ModEntities.OCTO_CHAIN, 1.8F, 1.0F);
			case INK -> sound(ModEntities.OCTO_BUBBLES, 2.0F, 0.8F);
			case WHIRL -> {
				sound(ModEntities.OCTO_WHIRL, 3.0F, 1.0F);
				sound(ModEntities.OCTO_ROAR, 1.4F, 0.8F);
			}
			case WAVE -> sound(ModEntities.OCTO_ROAR, 1.2F, 1.2F);
			default -> {
			}
		}
	}

	private void boat(ServerPlayer target) {
		boats--;
		double distance = reach(target);
		OctoAnim best = distance < 11 ? OctoAnim.BOAT_CLOSE : distance < 14.5 ? OctoAnim.BOAT_NEAR
				: distance < 18 ? OctoAnim.BOAT_FAR : OctoAnim.BOAT_EDGE;
		play(best);
		aim(best, target, 180);
	}

	private void aim(OctoAnim anim, ServerPlayer target, float step) {
		face(target.position(), step);
		entityData.set(LAND, ahead(anim.boatReach() / SCALE, 0).toVector3f());
	}

	private void attackTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target) {
		OctoAnim anim = anim();
		int t = animTicks;

		switch (anim) {
			case INTRO -> introTick(level, t);
			case LID -> lidTick(level, players, t);
			case BOAT_CLOSE, BOAT_NEAR, BOAT_FAR, BOAT_EDGE -> {
				if (t < 8) {
					aim(anim, target, 6);
				}

				if (t == OctoAnim.BOAT_HIT) {
					slam(level, players);
				}

				if (t >= 30 && boats > 0) {
					boat(players.get(random.nextInt(players.size())));
					return;
				}
			}
			case INK -> inkTick(level, players, target, t);
			case HALF -> halfTick(level, t);
			case WHIRL -> whirlTick(level, players, t);
			case WAVE -> waveTick(level, players, t);
			default -> {
			}
		}

		if (t >= anim.length) {
			cooldown = anim == OctoAnim.INTRO || anim == OctoAnim.HALF ? 25 : interval();
			play(resting());
		}
	}

	/** Ângulo do jogador visto do Polvo, na mesma conta da tampa. */
	private float angleOf(ServerPlayer player) {
		Vec3 offset = player.position().subtract(home());
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		double front = -Mth.sin(yaw) * offset.x + Mth.cos(yaw) * offset.z;
		double side = Mth.cos(yaw) * offset.x + Mth.sin(yaw) * offset.z;
		return (float) (Mth.atan2(side, front) * Mth.RAD_TO_DEG);
	}

	private void lidTick(ServerLevel level, List<ServerPlayer> players, int t) {
		if (t < OctoAnim.LID_FIRST || t > OctoAnim.LID_LAST) {
			return;
		}

		// uma volta por segundo: em cada volta, cada jogador pode ser atingido uma vez
		if ((t - OctoAnim.LID_FIRST) % 20 == 0) {
			hit.clear();
		}

		if (t % 10 == 7) {
			sound(ModEntities.OCTO_SWEEP, 1.8F, t < 50 ? 1.0F : 0.85F);
		}

		float from = OctoAnim.lidAngle(t - 1);
		float reach = OctoAnim.lidReach(t);
		double angle = Math.toRadians(OctoAnim.lidAngle(t));
		Vec3 lid = ahead(Math.cos(angle) * reach / SCALE, Math.sin(angle) * reach / SCALE);
		splash(level, lid, 14, 0.8);

		for (ServerPlayer player : players) {
			float ahead = Mth.positiveModulo(angleOf(player) - from + 5, 360);

			if (ahead < 23 && reach(player) <= reach + 1.3 && atSurface(player, 0.6) && strike(level, player, LID_DAMAGE)) {
				launch(player, 0.9, 0.4);
				soundAt(player.position(), ModEntities.OCTO_BITE, 1.2F, 1.2F);
			}
		}
	}

	private void slam(ServerLevel level, List<ServerPlayer> players) {
		Vec3 at = land();
		splash(level, at, 220, 2.2);
		debris(level, at, Blocks.SPRUCE_PLANKS.defaultBlockState(), 60, 1.8);
		soundAt(at, ModEntities.OCTO_SLAM, 3.0F, 1.0F);

		for (ServerPlayer player : players) {
			Vec3 offset = player.position().subtract(at);

			if (offset.horizontalDistance() <= BOAT_RADIUS && Math.abs(offset.y) < 2.6 && strike(level, player, BOAT_DAMAGE)) {
				launch(player, 0.9, 0.5);
			}
		}
	}

	private void inkTick(ServerLevel level, List<ServerPlayer> players, ServerPlayer target, int t) {
		if (t < 18) {
			face(target.position(), 5);
		}

		for (int i = 0; i < INK_SHOTS.length; i++) {
			if (t == INK_SHOTS[i]) {
				ServerPlayer victim = players.get(i % players.size());
				double spread = i == 0 ? 0 : 1.6 + i * 0.6;
				double angle = random.nextDouble() * Math.PI * 2;
				Vec3 to = victim.position().add(Math.cos(angle) * spread, 0, Math.sin(angle) * spread);
				LakeShotEntity.shoot(level, this, LakeShotEntity.INK, ahead(1.8, 0).add(0, 3.6, 0),
						new Vec3(to.x, anchor().getY(), to.z), 15, INK_DAMAGE);
				sound(ModEntities.OCTO_INK, 1.8F, 0.9F + random.nextFloat() * 0.2F);
			}
		}
	}

	private void halfTick(ServerLevel level, int t) {
		if (t == 3) {
			sound(ModEntities.OCTO_HURT, 2.0F, 0.8F);
		}

		if (t == OctoAnim.HALF_SNAP) {
			entityData.set(SECOND, true);
			sound(ModEntities.OCTO_GRATE, 2.5F, 1.0F);
			splash(level, home(), 340, 5);
		}

		if (t == OctoAnim.HALF_SNAP + 4) {
			sound(ModEntities.OCTO_ROAR, 3.5F, 1.0F);
		}
	}

	private void whirlTick(ServerLevel level, List<ServerPlayer> players, int t) {
		if (t < OctoAnim.WHIRL_FIRST || t > OctoAnim.WHIRL_LAST) {
			return;
		}

		if (t % 3 == 0) {
			for (int i = 0; i < 5; i++) {
				double r = 7.5 + random.nextDouble() * 15;
				double a = i * Math.PI * 2 / 5 + t * 0.08 * (20 / r);
				level.sendParticles(ParticleTypes.SPLASH, getX() + Math.cos(a) * r, getY(), getZ() + Math.sin(a) * r, 5, 0.5, 0.05,
						0.5, 0.05);
			}
		}

		for (ServerPlayer player : players) {
			if (reach(player) < MOUTH && Math.abs(player.getY() - getY()) < 5 && !hit.contains(player.getUUID())) {
				hit.add(player.getUUID());
				sound(ModEntities.OCTO_BITE, 2.0F, 0.9F);
				damage(level, player, ATTACK, BITE_DAMAGE);
				Vec3 side = player.position().subtract(home()).multiply(1, 0, 1).normalize();
				Vec3 out = home().add(side.scale(11));
				player.teleportTo(out.x, out.y + 0.6, out.z);
				launch(player, 1.5, 0.6);
				splash(level, home(), 120, 4);
			}
		}
	}

	private void waveTick(ServerLevel level, List<ServerPlayer> players, int t) {
		if (t == OctoAnim.WAVE_HIT) {
			sound(ModEntities.OCTO_WAVE, 3.5F, 1.0F);
			splash(level, home(), 380, 6);
		}

		if (t < OctoAnim.WAVE_HIT) {
			return;
		}

		float radius = OctoAnim.waveRadius(t);

		for (ServerPlayer player : players) {
			if (Math.abs(reach(player) - radius) < 1 && atSurface(player, 0.45) && strike(level, player, WAVE_DAMAGE)) {
				launch(player, 0.8, 0.55);
			}
		}
	}

	// ---------- apresentação

	private void introduce(ServerLevel level, ServerPlayer finder) {
		introduced = true;
		grace = GRACE_TICKS;
		float yaw = yawTo(finder.position());
		turnTo(yaw);

		if (seen) {
			DrainArena.closeGate(level, anchor());
			splash(level, home(), 340, 4.4);
			sound(ModEntities.OCTO_POP, 3.0F, 1.0F);
			sound(ModEntities.OCTO_ROAR, 3.5F, 1.0F);
			cooldown = 30;
			play(OctoAnim.IDLE);
			return;
		}

		seen = true;
		FerreiroEntity.gather(level, finder, finder.position().subtract(home()).multiply(1, 0, 1), yaw);
		DrainArena.closeGate(level, anchor());
		play(OctoAnim.INTRO);
	}

	private void introTick(ServerLevel level, int t) {
		switch (t) {
			case 12 -> sound(ModEntities.OCTO_BUBBLES, 2.0F, 1.0F);
			case 34 -> sound(ModEntities.OCTO_BUBBLES, 2.0F, 0.7F);
			case 52 -> {
				sound(ModEntities.OCTO_POP, 3.0F, 1.0F);
				splash(level, home(), 260, 3.4);
			}
			case 74, 80, 85, 90, 94, 98, 128, 131 -> sound(ModEntities.OCTO_SUCKER, 1.8F, 0.8F + random.nextFloat() * 0.3F);
			case 112 -> sound(ModEntities.OCTO_BUBBLES, 2.0F, 0.5F);
			case 129 -> splash(level, home(), 300, 4.4);
			case 138 -> sound(ModEntities.OCTO_CHAIN, 2.0F, 1.0F);
			case 154 -> {
				sound(ModEntities.OCTO_ROAR, 4.0F, 1.0F);
				DrainArena.taint(level, anchor(), true); // com o rugido, a água fica roxa
			}
			case 170 -> sound(ModEntities.OCTO_SLAM, 2.0F, 0.6F);
			default -> {
			}
		}
	}

	// ---------- morte e recompensas

	@Override
	public void die(DamageSource source) {
		super.die(source);

		if (level() instanceof ServerLevel level) {
			level.getEntities(ModEntities.LAKE_SHOT, shot -> shot.distanceTo(this) < 40).forEach(Entity::discard);
			play(OctoAnim.DEATH);
			sound(ModEntities.OCTO_ROAR, 3.0F, 1.2F);
		}
	}

	@Override
	protected void tickDeath() {
		if (!(level() instanceof ServerLevel level) || isRemoved()) {
			return;
		}

		if (anim() != OctoAnim.DEATH) {
			play(OctoAnim.DEATH); // o mundo foi reaberto no meio da cena
		}

		animTicks++;
		int t = animTicks;
		DrainArena.drain(level, anchor(), t - 66, 13);
		DrainArena.refill(level, anchor(), t - 180, 9);

		if (t == 178) {
			DrainArena.taint(level, anchor(), false); // a água que volta é limpa
		}

		for (int slip : SLIPS) {
			if (t == slip) {
				sound(ModEntities.OCTO_SUCKER, 2.2F, 0.8F + random.nextFloat() * 0.4F);
			}
		}

		switch (t) {
			case 18 -> sound(ModEntities.OCTO_WHIRL, 3.0F, 1.15F);
			case 38 -> splash(level, ahead(2.6, -4.8), 50, 0.6);
			case 49 -> splash(level, ahead(-6.9, 7.6), 70, 1.2);
			case 128 -> {
				sound(ModEntities.OCTO_SPLAT, 2.0F, 0.6F);
				splash(level, home(), 60, 1);
			}
			case 142, 146, 149, 154 -> soundAt(ahead(2.5, -4), ModEntities.OCTO_SUCKER, 1.4F, 1.3F);
			case 156 -> sound(ModEntities.OCTO_CHAIN, 2.0F, 1.0F);
			case 175 -> {
				sound(ModEntities.OCTO_SHUT, 3.5F, 1.0F);
				splash(level, home(), 90, 4.6);
			}
			case 192 -> sound(ModEntities.OCTO_BUBBLES, 2.4F, 0.8F);
			case 208 -> {
				sound(ModEntities.OCTO_POP, 3.0F, 0.9F);
				splash(level, home().add(0, 3, 0), 260, 1.5);
				reward(level);
			}
			case 230, 238 -> soundAt(ahead(4.4, 3.4), ModEntities.DUCK, 1.6F, 1.0F);
			default -> {
			}
		}

		if (t >= OctoAnim.DEATH.length) {
			reward(level);
			DrainArena.refill(level, anchor(), 99, 9);
			DrainArena.plug(level, anchor());
			DrainArena.openGate(level, anchor());
			Storm.clear(level);
			remove(RemovalReason.KILLED);
		}
	}

	/** Um de cada item para cada jogador que lutou, longe do buraco do ralo para nada se perder lá dentro. */
	private void reward(ServerLevel level) {
		if (dropped) {
			return;
		}

		dropped = true;
		scatter(level, new ItemStack(ModItems.DRAIN_PLUG), participants, 4, 0.42);
		scatter(level, new ItemStack(ModItems.DRAIN_CHAIN), participants, 4, 0.42);

		for (int i = 0; i < 60; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double speed = 0.4 + random.nextDouble() * 0.25;
			ExperienceOrb orb = new ExperienceOrb(level, getX(), getY() + 4, getZ(), 3);
			orb.setDeltaMovement(Math.cos(angle) * speed, 0.35, Math.sin(angle) * speed);
			level.addFreshEntity(orb);
		}
	}

	// ---------- salvar

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("Anchor", BlockPos.CODEC, anchor());
		output.putBoolean("Second", isSecondPhase());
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
		participants = input.getIntOr("Participants", 1);
		introduced = input.getBooleanOr("Introduced", false);
		seen = input.getBooleanOr("Seen", introduced);
		dropped = input.getBooleanOr("Dropped", false);
	}
}
