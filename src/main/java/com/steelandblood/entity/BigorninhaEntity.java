package com.steelandblood.entity;

import java.util.EnumSet;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Bigorninha: golem pequeno, pesado e lento que pula e cai com uma pancada (2 corações e meio).
 * Jogando 15 barras de ferro perto dela, vira aliada de quem jogou: segue, luta junto,
 * senta com o botão direito e se conserta com ferro.
 */
public class BigorninhaEntity extends TamableAnimal {
	public static final float DAMAGE = 5;
	public static final float HEALTH = 16;
	public static final int PRICE = 15;
	public static final int ATTACK_TICKS = 25;
	public static final int HIT_TICK = 15;
	public static final int IDLE = 0;
	public static final int WALK = 1;
	public static final int ATTACK = 2;
	public static final int SIT = 3;

	private static final EntityDataAccessor<Integer> ANIM =
			SynchedEntityData.defineId(BigorninhaEntity.class, EntityDataSerializers.INT);

	private int fed;
	private int calm;
	private int attackTicks = -1;
	private int cooldown;
	// cliente
	private int clientAnimStart;

	public BigorninhaEntity(EntityType<? extends BigorninhaEntity> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	@Override
	protected void tickDeath() {
		Tumble.tick(this, Blocks.BLACKSTONE.defaultBlockState(), SoundEvents.ANVIL_LAND, 1.4F);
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
			clientAnimStart = tickCount;
		}
	}

	public int anim() {
		return entityData.get(ANIM);
	}

	public float animTime(float partial) {
		return tickCount - clientAnimStart + partial;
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

		int next;

		if (attackTicks >= 0) {
			slam(level);
			next = attackTicks >= 0 ? ATTACK : IDLE;
		} else if (isOrderedToSit()) {
			next = SIT;
		} else {
			next = getDeltaMovement().horizontalDistanceSqr() > 2.5E-4 || !getNavigation().isDone() ? WALK : IDLE;
		}

		if (next != anim()) {
			entityData.set(ANIM, next);
		}

		if (next == WALK && tickCount % 10 == 0) {
			play(ModEntities.STEP, 0.25F, 1.7F);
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

			play(SoundEvents.ANVIL_USE, 0.5F, 1.7F);
			level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.2, getZ(), 10, 0.3, 0.3, 0.3, 0.1);
			giver.sendOverlayMessage(Component.translatable("message.sab.bigorninha.iron", fed));

			if (fed >= PRICE) {
				befriend(level, giver);
				return;
			}
		}
	}

	private void befriend(ServerLevel level, ServerPlayer owner) {
		tame(owner);
		setHealth(getMaxHealth());
		setTarget(null);
		attackTicks = -1;
		getNavigation().stop();
		play(SoundEvents.ANVIL_LAND, 0.6F, 1.6F);
		level.sendParticles(ParticleTypes.HEART, getX(), getY() + 1.6, getZ(), 9, 0.5, 0.4, 0.5, 0.02);
		owner.sendOverlayMessage(Component.translatable("message.sab.bigorninha.tamed"));
	}

	private void slam(ServerLevel level) {
		LivingEntity target = getTarget();
		attackTicks++;
		getNavigation().stop();

		if (attackTicks < HIT_TICK - 4 && target != null) {
			getLookControl().setLookAt(target, 60, 60);
			float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - getZ(), target.getX() - getX())) - 90;
			setYRot(yaw);
			setYBodyRot(yaw);
		}

		if (attackTicks == 6 && target != null) {
			Vec3 to = target.position().subtract(position()).multiply(1, 0, 1);
			Vec3 leap = to.lengthSqr() > 1.4 ? to.normalize().scale(0.28) : Vec3.ZERO;
			setDeltaMovement(leap.x, 0.4, leap.z);
			play(ModEntities.HAMMER_SWING, 0.5F, 1.8F);
		}

		if (attackTicks == HIT_TICK) {
			play(ModEntities.HAMMER_HIT, 0.5F, 1.6F);
			level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 0.1, getZ(), 6, 0.5, 0.1, 0.5, 0);
			level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.1, getZ(), 12, 0.8, 0.05, 0.8, 0.03);

			if (target != null && distanceTo(target) <= 2.6F + target.getBbWidth() / 2) {
				target.hurtServer(level, damageSources().mobAttack(this), DAMAGE);
			}
		}

		if (attackTicks >= ATTACK_TICKS) {
			attackTicks = -1;
			cooldown = 18;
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
			play(SoundEvents.ANVIL_USE, 0.5F, 1.8F);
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
		return SoundEvents.IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.IRON_GOLEM_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 1.6F;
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

			if (target == null || attackTicks >= 0) {
				return;
			}

			getLookControl().setLookAt(target, 30, 30);

			if (distanceTo(target) <= 2.8F + target.getBbWidth() / 2) {
				getNavigation().stop();

				if (cooldown <= 0 && onGround()) {
					attackTicks = 0;
				}
			} else {
				getNavigation().moveTo(target, isTame() ? 1.3 : 1.0);
			}
		}
	}
}
