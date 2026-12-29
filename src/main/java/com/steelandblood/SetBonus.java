package com.steelandblood;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.item.ModItems;

/** Dano extra do conjunto completo de armadura e dos arcos do mod. */
public final class SetBonus {
	private static final net.minecraft.resources.Identifier SWORD_MODIFIER = SteelAndBlood.id("set_sword_bonus");
	private static final String ARROW_TAG = "sab_dano";
	private static final double ARROW_BASE_DAMAGE = 2.0;

	private SetBonus() {
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server ->
				server.getPlayerList().getPlayers().forEach(SetBonus::updateSwordBonus));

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
			if (set.bow() == bow
					&& player.getItemBySlot(EquipmentSlot.HEAD).is(set.helmet())
					&& player.getItemBySlot(EquipmentSlot.CHEST).is(set.chestplate())
					&& player.getItemBySlot(EquipmentSlot.LEGS).is(set.leggings())
					&& player.getItemBySlot(EquipmentSlot.FEET).is(set.boots())) {
				return set.bonus();
			}
		}

		return 0;
	}
}
