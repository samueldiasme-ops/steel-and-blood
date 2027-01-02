package com.steelandblood.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import com.steelandblood.entity.ModEntities;

/** Corneta do Soldado: um toque de ataque dá força e velocidade a todos os jogadores por perto. */
public class BugleItem extends Item {
	public static final int EFFECT_TICKS = 200;
	public static final int COOLDOWN_TICKS = 1200;
	public static final double REACH = 16;

	public BugleItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel server) {
			player.getCooldowns().addCooldown(player.getItemInHand(hand), COOLDOWN_TICKS);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), ModEntities.SOLDIER_BUGLE, SoundSource.PLAYERS, 2.2F, 1);

			for (ServerPlayer friend : server.players()) {
				if (friend.isAlive() && !friend.isSpectator() && friend.distanceTo(player) <= REACH) {
					friend.addEffect(new MobEffectInstance(MobEffects.STRENGTH, EFFECT_TICKS, 0));
					friend.addEffect(new MobEffectInstance(MobEffects.SPEED, EFFECT_TICKS, 0));
					server.sendParticles(ParticleTypes.WAX_ON, friend.getX(), friend.getY() + 1, friend.getZ(), 24, 0.5, 0.7, 0.5, 0.5);
				}
			}
		}

		return InteractionResult.SUCCESS;
	}
}
