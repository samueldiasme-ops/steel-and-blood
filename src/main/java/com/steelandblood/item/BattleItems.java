package com.steelandblood.item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.PapaSonhosEntity;
import com.steelandblood.entity.SparkEntity;
import com.steelandblood.world.EndlessNight;
import com.steelandblood.world.Morning;
import com.steelandblood.world.PaintedKingdom;

/** As armas feitas com o que os mobs soltam, e o poder de cada uma. */
public final class BattleItems {
	/** O raio, as faíscas e a brasa: não esperam o intervalo entre um golpe e outro. */
	public static final ResourceKey<DamageType> SPARK = ResourceKey.create(Registries.DAMAGE_TYPE, SteelAndBlood.id("faisca"));

	public static final int STING_HITS = 5;
	public static final float STING_BOLT = 6;
	public static final float CLAW_HEAL = 1;
	public static final float CLAW_NIGHT = 0.2F;
	public static final int SPINE_SECONDS = 4;
	public static final double SPINE_REACH = 2.5;
	public static final float SPINE_SWEEP = 0.5F;
	/** Chefe não pega fogo: cada golpe queima na hora. */
	public static final float SPINE_BOSS = 2;
	public static final int BOW_SPARKS = 3;
	public static final double BOW_REACH = 5;
	public static final float BOW_SPARK = 4;

	private static final String CHARGED = "sab_raio";
	/** Quanto o golpe estava carregado: clicar sem parar não conta. */
	private static final float FULL = 0.85F;
	private static final Map<UUID, Float> CHARGE = new HashMap<>();
	private static final Map<UUID, Integer> STINGS = new HashMap<>();
	private static final List<AbstractArrow> FLYING = new ArrayList<>();

	private BattleItems() {
	}

	static void initialize() {
		AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			if (!level.isClientSide() && !player.isSpectator()) {
				CHARGE.put(player.getUUID(), player.getAttackStrengthScale(0.5F));
			}

			return InteractionResult.PASS;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			CHARGE.remove(handler.player.getUUID());
			STINGS.remove(handler.player.getUUID());
		});

		// só a flecha com a corda toda puxada leva o raio
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof AbstractArrow arrow && arrow.isCritArrow() && arrow.tickCount == 0
					&& arrow.getOwner() instanceof Player && arrow.getWeaponItem() != null
					&& arrow.getWeaponItem().is(ModItems.STORM_BOW)) {
				arrow.addTag(CHARGED);
				FLYING.add(arrow);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> trails());
		ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, base, taken, blocked) -> {
			if (taken > 0) {
				arrowHit(target, source);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register(BattleItems::arrowHit);
	}

	private static boolean charged(Player player) {
		return CHARGE.getOrDefault(player.getUUID(), 0F) >= FULL;
	}

	static DamageSource spark(ServerLevel level, Player player) {
		return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SPARK), player);
	}

	/** Quem pode ser atingido de tabela: monstro de verdade, nunca amigo, bicho manso ou morador. */
	public static boolean isFoe(LivingEntity entity, Player player) {
		if (!entity.isAlive() || entity instanceof Player || entity instanceof TamableAnimal pet && pet.isTame()) {
			return false;
		}

		if (entity instanceof PapaSonhosEntity && entity.level() instanceof ServerLevel level && Morning.isPeaceful(level)) {
			return false;
		}

		return entity instanceof Enemy || entity instanceof Mob mob && mob.getTarget() == player
				|| entity.getType() == ModEntities.BIGORNINHA;
	}

	public static boolean isBoss(LivingEntity entity) {
		return entity.getMaxHealth() >= 200;
	}

	private static Vec3 middle(LivingEntity entity) {
		return entity.position().add(0, entity.getBbHeight() * 0.6, 0);
	}

	private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch + (level.getRandom().nextFloat() - 0.5F) * 0.1F);
	}

	private static void burst(ServerLevel level, ParticleOptions particle, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(particle, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	// ---------- Ferrão da Tempestade

	/** Golpes já guardados para o próximo raio. */
	public static int stings(Player player) {
		return STINGS.getOrDefault(player.getUUID(), 0);
	}

	/** Cada golpe carregado junta eletricidade; no quinto, cai um raio. */
	static class StormSting extends Item {
		StormSting(Properties properties) {
			super(properties);
		}

		@Override
		public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
			super.hurtEnemy(stack, target, attacker);

			if (!(attacker instanceof ServerPlayer player) || !charged(player)) {
				return;
			}

			ServerLevel level = player.level();
			int hits = stings(player) + 1;
			Vec3 at = middle(target);

			if (hits < STING_HITS) {
				STINGS.put(player.getUUID(), hits);
				burst(level, ParticleTypes.ELECTRIC_SPARK, at, 3 + hits * 3, 0.3, 0.1 * hits);
				sound(level, at, ModEntities.UMBRELLA_BOLT, 0.12F + 0.05F * hits, 1.5F + 0.12F * hits);
				return;
			}

			STINGS.remove(player.getUUID());
			SparkEntity.draw(level, target.position().add(0.6, 16, -0.6), target.position(), 0.14F);
			burst(level, ParticleTypes.ELECTRIC_SPARK, at, 40, 0.5, 0.5);
			sound(level, at, ModEntities.UMBRELLA_BOLT, 1.4F, 1.05F);

			if (target.isAlive()) {
				target.hurtServer(level, spark(level, player), STING_BOLT);
			}
		}

		/** Com o raio pronto, a ponta solta faísca na mão. */
		@Override
		public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot) {
			if (slot == EquipmentSlot.MAINHAND && owner instanceof Player player && stings(player) == STING_HITS - 1
					&& level.getGameTime() % 3 == 0) {
				Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
				Vec3 tip = player.position().add(look.scale(0.9)).add(-look.z * 0.45, 1.5, look.x * 0.45);
				burst(level, ParticleTypes.ELECTRIC_SPARK, tip, 1, 0.08, 0.02);
			}
		}
	}

	// ---------- Garra do Pesadelo

	/** Noite de verdade, ou a noite que mora no bioma da Cama Andante. */
	public static boolean isNight(Level level, Vec3 at) {
		if (level.dimension() == PaintedKingdom.LEVEL && EndlessNight.night(at) > 0.5F) {
			return !(level instanceof ServerLevel server && Morning.isPeaceful(server));
		}

		return level.isDarkOutside() && !level.isThundering();
	}

	/** Cada golpe carregado devolve meio coração; à noite bate mais forte, e o olho acende. */
	static class NightmareClaw extends Item {
		NightmareClaw(Properties properties) {
			super(properties);
		}

		@Override
		public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
			return source.getEntity() instanceof Player player && isNight(player.level(), player.position()) ? damage * CLAW_NIGHT : 0;
		}

		@Override
		public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
			super.hurtEnemy(stack, target, attacker);

			if (!(attacker instanceof ServerPlayer player) || !charged(player)) {
				return;
			}

			ServerLevel level = player.level();
			Vec3 from = middle(target);
			sound(level, from, ModEntities.PAPA_SCRATCH, 0.5F, 1.5F);

			if (player.getHealth() >= player.getMaxHealth()) {
				return;
			}

			player.heal(CLAW_HEAL);
			Vec3 to = middle(player);

			// a vida sai do monstro e vem até você
			for (int i = 0; i < 6; i++) {
				Vec3 at = from.lerp(to, i / 6.0);
				burst(level, ParticleTypes.WITCH, at, 1, 0.08, 0);
			}

			level.sendParticles(ParticleTypes.HEART, to.x, to.y + 0.9, to.z, 1, 0.2, 0.1, 0.2, 0);
		}

		@Override
		public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot) {
			if (slot == null || slot.getType() != EquipmentSlot.Type.HAND || level.getGameTime() % 20 != 0) {
				return;
			}

			boolean lit = isNight(level, owner.position());

			if (lit != stack.has(DataComponents.CUSTOM_MODEL_DATA)) {
				if (lit) {
					stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(true), List.of(), List.of()));
				} else {
					stack.remove(DataComponents.CUSTOM_MODEL_DATA);
				}
			}
		}
	}

	// ---------- Espinha em Brasa

	/** Põe fogo e varre: quem estiver em volta do alvo leva metade do golpe e queima junto. */
	static class EmberSpine extends Item {
		EmberSpine(Properties properties) {
			super(properties);
		}

		private static void burn(ServerLevel level, ServerPlayer player, LivingEntity target) {
			burst(level, ParticleTypes.FLAME, middle(target), 12, 0.35, 0.04);

			if (!target.isAlive()) {
				return;
			}

			if (isBoss(target)) {
				target.hurtServer(level, spark(level, player), SPINE_BOSS);
			} else {
				target.igniteForSeconds(SPINE_SECONDS);
			}
		}

		@Override
		public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
			super.hurtEnemy(stack, target, attacker);

			if (!(attacker instanceof ServerPlayer player) || !charged(player)) {
				return;
			}

			ServerLevel level = player.level();
			Vec3 at = middle(target);
			sound(level, at, SoundEvents.FIRECHARGE_USE, 0.5F, 1.3F);
			float damage = (float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * SPINE_SWEEP;
			burn(level, player, target);
			Vec3 look = Vec3.directionFromRotation(0, player.getYRot());

			// um leque de fogo na frente
			for (int i = -5; i <= 5; i++) {
				Vec3 way = look.yRot(i * 0.2F);
				Vec3 spot = player.position().add(way.scale(2.6)).add(0, 1.0 + Math.abs(i) * 0.03, 0);
				level.sendParticles(ParticleTypes.FLAME, spot.x, spot.y, spot.z, 0, way.x, 0.05, way.z, 0.12);
			}

			for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(SPINE_REACH, 0.6, SPINE_REACH))) {
				if (near == target || !isFoe(near, player) || near.distanceTo(player) > 7) {
					continue;
				}

				if (near.hurtServer(level, spark(level, player), damage)) {
					near.knockback(0.35, player.getX() - near.getX(), player.getZ() - near.getZ(), spark(level, player), damage);
					burn(level, player, near);
				}
			}
		}
	}

	// ---------- Arco-Relâmpago

	private static void trails() {
		for (Iterator<AbstractArrow> list = FLYING.iterator(); list.hasNext();) {
			AbstractArrow arrow = list.next();

			if (arrow.isRemoved() || arrow.tickCount > 60 || arrow.getDeltaMovement().lengthSqr() < 0.01
					|| !(arrow.level() instanceof ServerLevel level)) {
				list.remove();
				continue;
			}

			for (int i = 0; i < 3; i++) {
				Vec3 at = arrow.position().subtract(arrow.getDeltaMovement().scale(i / 3.0));
				burst(level, ParticleTypes.ELECTRIC_SPARK, at, 1, 0.04, 0);
			}
		}
	}

	/** A flecha carregada acertou: as faíscas pulam para quem estiver perto. */
	private static void arrowHit(LivingEntity target, DamageSource source) {
		if (!(source.getDirectEntity() instanceof AbstractArrow arrow) || !(source.getEntity() instanceof ServerPlayer player)
				|| !(target.level() instanceof ServerLevel level) || !arrow.removeTag(CHARGED)) {
			return;
		}

		Vec3 from = middle(target);
		burst(level, ParticleTypes.ELECTRIC_SPARK, from, 16, 0.3, 0.3);
		sound(level, from, ModEntities.UMBRELLA_BOLT, 0.7F, 1.5F);
		level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(BOW_REACH),
				near -> near != target && isFoe(near, player) && near.distanceTo(target) <= BOW_REACH + 1 && target.hasLineOfSight(near))
				.stream().sorted(Comparator.comparingDouble(near -> near.distanceToSqr(target))).limit(BOW_SPARKS).forEach(near -> {
					SparkEntity.draw(level, from, middle(near), 0.05F);
					burst(level, ParticleTypes.ELECTRIC_SPARK, middle(near), 8, 0.25, 0.2);
					near.hurtServer(level, spark(level, player), BOW_SPARK);
				});
	}
}
