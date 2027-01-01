package com.steelandblood;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.item.BattleItems;
import com.steelandblood.item.ModItems;

/** Dano extra do conjunto completo de armadura e dos arcos do mod. */
public final class SetBonus {
	private static final Identifier SWORD_MODIFIER = SteelAndBlood.id("set_sword_bonus");
	private static final Identifier DIVE = SteelAndBlood.id("set_dive");
	private static final Identifier BRACE = SteelAndBlood.id("set_brace");
	private static final String SIGHT_TAG = "sab_visao";
	public static final int SCORCH_SECONDS = 4;
	private static final String ARROW_TAG = "sab_dano";
	private static final double ARROW_BASE_DAMAGE = 2.0;

	private SetBonus() {
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server ->
				server.getPlayerList().getPlayers().forEach(SetBonus::updateSwordBonus));

		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(player -> {
			dive(player);
			brace(player);
		}));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, base, taken, blocked) -> scorch(target, source));

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!(entity instanceof AbstractArrow arrow) || !(arrow.getOwner() instanceof Player player)) {
				return;
			}

			ItemStack weapon = arrow.getWeaponItem();

			if (weapon == null || !(weapon.getItem() instanceof BowItem)) {
				return;
			}

			double multiplier = 1.0 + bonus(player, true);

			if (weapon.getItem() == ModItems.ONIRITA_BOW) {
				multiplier *= ModItems.ONIRITA_BOW_DAMAGE;
			} else if (weapon.getItem() == ModItems.UMBRITA_BOW) {
				multiplier *= ModItems.UMBRITA_BOW_DAMAGE;
			} else if (weapon.getItem() == ModItems.STORM_BOW) {
				multiplier *= ModItems.STORM_BOW_DAMAGE;
			}

			// A etiqueta fica salva na flecha e impede multiplicar duas vezes.
			if (multiplier != 1.0 && arrow.addTag(ARROW_TAG)) {
				arrow.setBaseDamage(ARROW_BASE_DAMAGE * multiplier);
			}
		});
	}

	private static void updateSwordBonus(ServerPlayer player) {
		AttributeInstance damage = player.getAttribute(Attributes.ATTACK_DAMAGE);

		if (damage == null) {
			return;
		}

		float bonus = player.getMainHandItem().is(ItemTags.SWORDS) ? bonus(player, false) : 0;

		if (bonus > 0) {
			damage.addOrUpdateTransientModifier(new AttributeModifier(SWORD_MODIFIER, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		} else {
			damage.removeModifier(SWORD_MODIFIER);
		}
	}

	/** Bônus do conjunto completo que o jogador veste, para espada ou arco. */
	private static float bonus(Player player, boolean bow) {
		for (ModItems.ArmorSet set : ModItems.ARMOR_SETS) {
			if (set.isWornBy(player)) {
				return bow ? set.bow() : set.sword();
			}
		}

		return 0;
	}

	private static void modify(Player player, Holder<Attribute> kind, Identifier id, double amount, AttributeModifier.Operation operation, boolean on) {
		AttributeInstance attribute = player.getAttribute(kind);

		if (attribute == null || attribute.hasModifier(id) == on) {
			return;
		}

		if (on) {
			attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
		} else {
			attribute.removeModifier(id);
		}
	}

	/** Escafandrista: debaixo d'água não falta ar, não falta luz, e o nado rende mais. */
	private static void dive(ServerPlayer player) {
		boolean under = player.isUnderWater() && ModItems.DIVER.isWornBy(player);
		modify(player, Attributes.WATER_MOVEMENT_EFFICIENCY, DIVE, 1, AttributeModifier.Operation.ADD_VALUE, under);
		modify(player, Attributes.MOVEMENT_SPEED, DIVE, 0.6, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, under);

		if (under) {
			player.setAirSupply(player.getMaxAirSupply());
			MobEffectInstance sight = player.getEffect(MobEffects.NIGHT_VISION);

			// renova antes dos 10 segundos finais, quando a visão começa a piscar
			if (sight == null || sight.getDuration() < 240 && !sight.isInfiniteDuration()) {
				player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 320, 0, true, false, false));
				player.addTag(SIGHT_TAG);
			}
		} else if (player.entityTags().contains(SIGHT_TAG)) {
			player.removeTag(SIGHT_TAG);
			MobEffectInstance sight = player.getEffect(MobEffects.NIGHT_VISION);

			// só tira a visão que a própria armadura deu
			if (sight != null && sight.isAmbient() && !sight.isVisible()) {
				player.removeEffect(MobEffects.NIGHT_VISION);
			}
		}
	}

	/** Bigorna Viva: 20% menos dano e nenhum empurrão. */
	private static void brace(ServerPlayer player) {
		boolean worn = ModItems.ANVIL.isWornBy(player);
		modify(player, Attributes.KNOCKBACK_RESISTANCE, BRACE, 1, AttributeModifier.Operation.ADD_VALUE, worn);
		modify(player, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, BRACE, 1, AttributeModifier.Operation.ADD_VALUE, worn);

		if (worn && player.level().getGameTime() % 20 == 0) {
			player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 50, 0, true, false, true));
		}
	}

	/** Quem bate na Bigorna Viva encosta na fornalha e pega fogo. */
	private static void scorch(LivingEntity target, DamageSource source) {
		if (target instanceof ServerPlayer player && source.getDirectEntity() instanceof LivingEntity foe && foe != player
				&& source.getEntity() == foe && ModItems.ANVIL.isWornBy(player) && !BattleItems.isBoss(foe)
				&& foe.distanceTo(player) < 7) {
			foe.igniteForSeconds(SCORCH_SECONDS);
			player.level().sendParticles(ParticleTypes.FLAME, foe.getX(), foe.getY() + foe.getBbHeight() * 0.5, foe.getZ(), 14, 0.3, 0.4, 0.3, 0.05);
			player.level().playSound(null, foe.getX(), foe.getY(), foe.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.5F, 1.1F);
		}
	}
}
