package com.steelandblood.entity;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Bigorninha: golem pequeno, pesado e lento que pula e cai com uma pancada (2 corações e meio) ou abre a
 * fornalha e cospe fogo (2 corações), e aí engasga com a própria fumaça.
 * Jogando 15 barras de ferro perto dela, vira aliada de quem jogou: segue, luta junto,
 * senta com o botão direito e se conserta com ferro.
 */
public class BigorninhaEntity extends TamableAnimal {
	public static final float DAMAGE = 5;
	public static final float HEALTH = 16;
	public static final int PRICE = 15;
	public static final float BREATH_DAMAGE = 4;
	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int NOTICE = 2;
	public static final int SLAM = 3;
	public static final int BREATH = 4;
	public static final int COUGH = 5;
	public static final int EAT = 6;
	public static final int JOY = 7;
	public static final int SIT = 8;
	public static final int DEATH = 9;
	public static final List<String> FILES =
			List.of("idle", "walk", "notice", "slam", "breath", "cough", "eat", "joy", "sit", "death");
	/** Duração de cada gesto, em tiques; os que se repetem ficam com zero. */
	private static final int[] LENGTH = { 0, 0, 26, 25, 28, 30, 22, 40, 0, 0 };
	private static final int HIT_TICK = 15;
	private static final int FIRE_FROM = 12;
	private static final int FIRE_TO = 23;
	private static final double FIRE_REACH = 4.0;
	/** Na morte: o fogo apaga, a cabeça-bigorna bate no chão, e tudo some. */
	private static final int LAST_PUFF = 19;
	private static final int CLANG = 39;
	private static final int DEATH_TICKS = 80;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(BigorninhaEntity.class, EntityDataSerializers.INT);

	private int fed;
	private int calm;
	/** Gesto em andamento, ou -1. */
	private int action = -1;
	private int actionTicks;
	private int cooldown;
	private int slams;
	private int unseen = 200;
	private final Set<Integer> burned = new HashSet<>();
	// cliente
	private int clientAnimStart;
	private int current;
	private int previous;
	private float previousTime;

	public BigorninhaEntity(EntityType<? extends BigorninhaEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Animal.createAnimalAttributes()
				.add(Attributes.MAX_HEALTH, HEALTH)
				.add(Attributes.MOVEMENT_SPEED, 0.21)
				.add(Attributes.ATTACK_DAMAGE, DAMAGE)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.FOLLOW_RANGE, 18);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
		goalSelector.addGoal(3, new SlamGoal());
		goalSelector.addGoal(5, new FollowOwnerGoal(this, 1.35, 5.0F, 2.5F));
		goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.7));
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
		targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
		targetSelector.addGoal(3, new HurtByTargetGoal(this));
		// selvagem ataca jogadores; aliada nunca
		targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
				(target, level) -> !isTame() && calm <= 0));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, IDLE);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);

		if (ANIM.equals(key) && level().isClientSide()) {
			previous = current;
			previousTime = tickCount - clientAnimStart;
			current = anim();
			clientAnimStart = tickCount;
		}
	}

	public int anim() {
		return entityData.get(ANIM) & 0xFF;
	}

	public float animTime(float partial) {
		return tickCount - clientAnimStart + partial;
	}

	/** Animação de antes, para o desenho emendar uma na outra. */
	public int previousAnim() {
		return previous;
	}

	public float previousTime() {
		return previousTime;
	}

	/** O contador faz o cliente perceber quando a mesma animação recomeça. */
	private void show(int anim) {
		entityData.set(ANIM, ((entityData.get(ANIM) >> 8) + 1 << 8) | anim);
	}

	/** Começa um gesto que toca inteiro. */
	public void act(int anim) {
		action = anim;
		actionTicks = 0;
		show(anim);

		switch (anim) {
			case NOTICE -> play(ModEntities.ANVIL_NOTICE, 1.1F, 1);
			case SLAM -> slams++;
			case BREATH -> {
				slams = 0;
				burned.clear();
				play(ModEntities.ANVIL_INHALE, 0.9F, 1);
			}
			case COUGH -> play(ModEntities.ANVIL_COUGH, 1, 1);
			case EAT -> play(ModEntities.ANVIL_EAT, 0.9F, 1);
			case JOY -> play(ModEntities.ANVIL_JOY, 1.1F, 1);
			default -> {
			}
		}
	}

	public int fed() {
		return fed;
	}

	@Override
	public void aiStep() {
		super.aiStep();

		if (!(level() instanceof ServerLevel level) || !isAlive()) {
			return;
		}

		if (cooldown > 0) {
			cooldown--;
		}

		if (calm > 0) {
			calm--;
		}

		if (!isTame() && tickCount % 4 == 0) {
			takeIron(level);
		}

		unseen = getTarget() == null ? unseen + 1 : unseen;

		if (action >= 0) {
			perform(level);
			return;
		}

		int next = isOrderedToSit() ? SIT
				: getDeltaMovement().horizontalDistanceSqr() > 2.5E-4 || !getNavigation().isDone() ? WALK : IDLE;

		if (next != anim()) {
			show(next);
		}

		if (next == WALK && tickCount % 10 == 0) {
			play(ModEntities.ANVIL_STEP, 0.4F, 0.95F + random.nextFloat() * 0.1F);
		}

		if (next == SIT && tickCount % 30 == 0) {
			Vec3 pipe = back(0.33, -0.22);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pipe.x, getY() + 1.0, pipe.z, 0, 0, 0.4, 0, 0.1);
		}
	}

	/** Ponto atrás e ao lado do corpo, onde fica a chaminé. */
	private Vec3 back(double behind, double side) {
		Vec3 look = Vec3.directionFromRotation(0, getYRot());
		return position().subtract(look.scale(behind)).add(look.z * side, 0, -look.x * side);
	}

	private void perform(ServerLevel level) {
		actionTicks++;
		getNavigation().stop();
		LivingEntity target = getTarget();

		switch (action) {
			case NOTICE -> turnTo(target, 30);
			case SLAM -> slam(level, target);
			case BREATH -> breathe(level, target);
			case COUGH -> {
				if (actionTicks == 6 || actionTicks == 12 || actionTicks == 20) {
					Vec3 front = position().add(Vec3.directionFromRotation(0, getYRot()).scale(0.7)).add(0, 0.7, 0);
					level.sendParticles(ParticleTypes.LARGE_SMOKE, front.x, front.y, front.z, 8, 0.15, 0.15, 0.15, 0.03);
				}
			}
			case EAT -> {
				if (actionTicks == 14) {
					level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 1.1, getZ(), 3, 0.2, 0.1, 0.2, 0);
				}
			}
			case JOY -> {
				if (actionTicks == 9 || actionTicks == 19 || actionTicks == 29) {
					level.sendParticles(ParticleTypes.HEART, getX(), getY() + 1.6, getZ(), 3, 0.5, 0.4, 0.5, 0.02);
				}
			}
			default -> {
			}
		}

		if (action >= 0 && actionTicks >= LENGTH[action]) {
			int done = action;
			action = -1;

			if (done == SLAM) {
				cooldown = 18;
			} else if (done == BREATH) {
				act(COUGH);
			} else if (done == COUGH) {
				cooldown = 10;
			}
		}
	}

	private void turnTo(LivingEntity target, float step) {
		if (target != null) {
			getLookControl().setLookAt(target, 60, 60);
			float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - getZ(), target.getX() - getX())) - 90;
			yaw = net.minecraft.util.Mth.approachDegrees(getYRot(), yaw, step);
			setYRot(yaw);
			setYBodyRot(yaw);
			setYHeadRot(yaw);
		}
	}

	/** Recolhe o ferro jogado no chão; quem completar as 15 barras vira o dono. */
	private void takeIron(ServerLevel level) {
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(3.5, 1.5, 3.5))) {
			ItemStack stack = item.getItem();

			if (!stack.is(Items.IRON_INGOT) || !(item.getOwner() instanceof ServerPlayer giver) || !item.isAlive()) {
				continue;
			}

			// enquanto há ferro na frente dela, ela para de brigar
			calm = 100;
			setTarget(null);
			setLastHurtByMob(null);
			getLookControl().setLookAt(item, 30, 30);

			if (item.tickCount < 12) {
				continue;
			}

			int used = Math.min(PRICE - fed, stack.getCount());
			fed += used;
			stack.shrink(used);

			if (stack.isEmpty()) {
				item.discard();
			} else {
				item.setItem(stack.copy());
			}

			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.2, getZ(), 10, 0.3, 0.3, 0.3, 0.1);
			giver.sendOverlayMessage(Component.translatable("message.sab.bigorninha.iron", fed));

			if (fed >= PRICE) {
				befriend(level, giver);
				return;
			}

			act(EAT);
		}
	}

	private void befriend(ServerLevel level, ServerPlayer owner) {
		tame(owner);
		setHealth(getMaxHealth());
		setTarget(null);
		slams = 0;
		getNavigation().stop();
		act(JOY);
		level.sendParticles(ParticleTypes.HEART, getX(), getY() + 1.6, getZ(), 9, 0.5, 0.4, 0.5, 0.02);
		owner.sendOverlayMessage(Component.translatable("message.sab.bigorninha.tamed"));
	}

	private void slam(ServerLevel level, LivingEntity target) {
		if (actionTicks < HIT_TICK - 4) {
			turnTo(target, 60);
		}

		if (actionTicks == 6) {
			Vec3 to = target == null ? Vec3.ZERO : target.position().subtract(position()).multiply(1, 0, 1);
			Vec3 leap = to.lengthSqr() > 1.4 ? to.normalize().scale(0.28) : Vec3.ZERO;
			setDeltaMovement(leap.x, 0.4, leap.z);
			play(ModEntities.ANVIL_LEAP, 0.9F, 1);
		}

		if (actionTicks == HIT_TICK) {
			play(ModEntities.ANVIL_SLAM, 1.2F, 0.95F + random.nextFloat() * 0.1F);
			level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 0.1, getZ(), 6, 0.5, 0.1, 0.5, 0);
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.1, getZ(), 12, 0.8, 0.05, 0.8, 0.03);

			if (target != null && distanceTo(target) <= 2.6F + target.getBbWidth() / 2) {
				target.hurtServer(level, damageSources().mobAttack(this), DAMAGE);
			}
		}
	}

	/** Puxa o ar, abre a grade e cospe fogo em leque. */
	private void breathe(ServerLevel level, LivingEntity target) {
		// mira até começar a cospir; depois quem sair do leque escapa
		if (actionTicks < FIRE_FROM) {
			turnTo(target, 40);
		}

		if (actionTicks == FIRE_FROM) {
			play(ModEntities.ANVIL_BREATH, 1.2F, 1);
		}

		if (actionTicks < FIRE_FROM + 2 || actionTicks > FIRE_TO + 2) {
			return;
		}

		Vec3 look = Vec3.directionFromRotation(0, getYRot());
		Vec3 mouth = position().add(look.scale(0.5)).add(0, 0.65, 0);

		if (actionTicks <= FIRE_TO) {
			for (int i = 0; i < 4; i++) {
				Vec3 way = look.add((random.nextDouble() - 0.5) * 0.6, (random.nextDouble() - 0.4) * 0.25, (random.nextDouble() - 0.5) * 0.6);
				level.sendParticles(ParticleTypes.FLAME, mouth.x, mouth.y, mouth.z, 0, way.x, way.y, way.z, 0.32);
			}
		}

		// o fogo leva um instante para chegar longe
		double reach = Math.min(FIRE_REACH, (actionTicks - FIRE_FROM) * 0.7);

		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(FIRE_REACH, 1, FIRE_REACH))) {
			Vec3 to = victim.position().subtract(position()).multiply(1, 0, 1);
			double far = to.length() - victim.getBbWidth() / 2;

			if (far <= reach && burns(victim) && !burned.contains(victim.getId())
					&& (far < 0.6 || to.normalize().dot(look) > 0.8) && hasLineOfSight(victim)
					&& victim.hurtServer(level, damageSources().mobAttack(this), BREATH_DAMAGE)) {
				burned.add(victim.getId());
			}
		}
	}

	/** O fogo da aliada nunca pega no dono, nos amigos nem em bicho manso. */
	private boolean burns(LivingEntity victim) {
		if (victim == this || !victim.isAlive()) {
			return false;
		}

		if (victim == getTarget()) {
			return true;
		}

		return isTame() ? victim instanceof Enemy : victim instanceof Player player && !player.isCreative() && !player.isSpectator();
	}

	/** A selvagem solta uma Casca de Bigorna na metade das vezes. */
	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
		super.dropCustomDeathLoot(level, source, byPlayer);

		if (!isTame() && random.nextBoolean()) {
			spawnAtLocation(level, new ItemStack(com.steelandblood.item.ModItems.ANVIL_SHELL));
		}
	}

	/** Os martelos caem, o fogo engasga e apaga, as chapas se abrem e sobra uma bigorna no chão. */
	@Override
	protected void tickDeath() {
		deathTime++;

		if (!(level() instanceof ServerLevel level)) {
			return;
		}

		setDeltaMovement(0, getDeltaMovement().y, 0);

		if (deathTime == 12 || deathTime == 18) {
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.3, getZ(), 8, 0.6, 0.1, 0.6, 0.1);
		}

		if (deathTime == LAST_PUFF || deathTime == 29) {
			Vec3 pipe = back(0.33, -0.22);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, pipe.x, getY() + 1.4, pipe.z, deathTime == 29 ? 6 : 14, 0.15, 0.2, 0.15, 0.04);
		}

		if (deathTime == CLANG) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())), getX(), getY() + 0.1,
					getZ(), 34, 0.7, 0.1, 0.7, 0.2);
			level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 0.3, getZ(), 6, 0.4, 0.1, 0.4, 0);
		}

		if (deathTime > CLANG && deathTime < 68 && deathTime % 4 == 0) {
			level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.4, getZ(), 3, 0.5, 0.1, 0.5, 0.01);
		}

		if (deathTime >= DEATH_TICKS && !isRemoved()) {
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.2, getZ(), 8, 0.5, 0.1, 0.5, 0.02);
			remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
		}
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!isTame() || !isOwnedBy(player) || hand != InteractionHand.MAIN_HAND) {
			return super.mobInteract(player, hand);
		}

		ItemStack held = player.getItemInHand(hand);

		if (level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}

		if (held.is(Items.IRON_INGOT) && getHealth() < getMaxHealth()) {
			held.consume(1, player);
			heal(4);
			play(ModEntities.ANVIL_REPAIR, 0.8F, 1);
			((ServerLevel) level()).sendParticles(ParticleTypes.HEART, getX(), getY() + 1.6, getZ(), 3, 0.4, 0.3, 0.4, 0);
			return InteractionResult.SUCCESS;
		}

		boolean sit = !isOrderedToSit();
		setOrderedToSit(sit);
		setTarget(null);
		getNavigation().stop();

		if (player instanceof ServerPlayer owner) {
			owner.sendOverlayMessage(Component.translatable("message.sab.bigorninha." + (sit ? "stay" : "follow")));
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
		return !(target instanceof TamableAnimal pet && pet.isOwnedBy(owner));
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// o dono não machuca a própria aliada sem querer
		if (isTame() && source.getEntity() != null && source.getEntity() == getOwner()) {
			return false;
		}

		if (isTame()) {
			setOrderedToSit(false);
		}

		return super.hurtServer(level, source, amount);
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return false;
	}

	@Override
	public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		return null;
	}

	private void play(SoundEvent sound, float volume, float pitch) {
		level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.NEUTRAL, volume, pitch);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModEntities.ANVIL_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModEntities.ANVIL_DEATH;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return isOrderedToSit() ? ModEntities.ANVIL_SNORE : getTarget() == null ? ModEntities.ANVIL_IDLE : null;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 170;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Fed", fed);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		fed = input.getIntOr("Fed", 0);
	}

	/** Chega perto e solta o pulo com pancada. */
	private final class SlamGoal extends Goal {
		private SlamGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity target = getTarget();
			return target != null && target.isAlive() && !isOrderedToSit() && (isTame() || calm <= 0);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity target = getTarget();

			if (target == null || action >= 0) {
				return;
			}

			if (unseen > 160 && !isTame() && target instanceof Player) {
				// selvagem que viu alguém depois de um tempo: bate os martelos antes de vir
				unseen = 0;
				act(NOTICE);
				return;
			}

			unseen = 0;

			getLookControl().setLookAt(target, 30, 30);

			// duas pancadas, no máximo, e vem a baforada
			boolean fire = slams >= 2 || slams == 1 && getId() % 2 == 0;

			if (distanceTo(target) <= (fire ? 3.3F : 2.8F) + target.getBbWidth() / 2) {
				getNavigation().stop();

				if (cooldown <= 0 && onGround()) {
					act(fire ? BREATH : SLAM);
				}
			} else {
				getNavigation().moveTo(target, isTame() ? 1.3 : 1.0);
			}
		}
	}
}
