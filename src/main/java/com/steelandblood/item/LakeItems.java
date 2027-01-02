package com.steelandblood.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.KeeperEntity;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.OctopusEntity;
import com.steelandblood.entity.WalkingBedEntity;

/** Itens do Lago Fundo que fazem alguma coisa: lanterna, guarda-chuva e corrente. */
public final class LakeItems {
	private LakeItems() {
	}

	/** Com a Lanterna do Faroleiro na mão e sem agachar, a água segura o jogador. */
	public static boolean walksOnWater(Player player) {
		return !player.isSpectator() && !player.isShiftKeyDown() && player.isHolding(ModItems.KEEPER_LANTERN);
	}

	static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (floats(player)) {
					player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 8, 0, false, false, false));
				}
			}
		});
	}

	/** De guarda-chuva na mão, caindo no ar. */
	public static boolean floats(net.minecraft.world.entity.player.Player player) {
		return player.isHolding(ModItems.STORM_UMBRELLA) && !player.onGround() && !player.isInWater()
				&& !player.isShiftKeyDown() && !player.isFallFlying();
	}

	/** Corrente do Ralo: agarra um monstro de longe e traz para perto. */
	public static class DrainChainItem extends Item {
		public static final double REACH = 16;
		public static final int COOLDOWN_TICKS = 80;

		public DrainChainItem(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (!(level instanceof ServerLevel server)) {
				return InteractionResult.SUCCESS;
			}

			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getLookAngle();
			LivingEntity found = null;
			double nearest = REACH;

			for (LivingEntity entity : server.getEntitiesOfClass(LivingEntity.class,
					new AABB(eye, eye.add(look.scale(REACH))).inflate(1.5))) {
				if (entity instanceof Player || !entity.isAlive() || !player.hasLineOfSight(entity)) {
					continue;
				}

				var hit = entity.getBoundingBox().inflate(0.4).clip(eye, eye.add(look.scale(REACH)));

				if (hit.isPresent() && hit.get().distanceTo(eye) < nearest) {
					nearest = hit.get().distanceTo(eye);
					found = entity;
				}
			}

			player.getCooldowns().addCooldown(player.getItemInHand(hand), found == null ? 20 : COOLDOWN_TICKS);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), ModEntities.OCTO_CHAIN, SoundSource.PLAYERS, 1.2F,
					1.2F);
			Vec3 end = found == null ? eye.add(look.scale(REACH)) : found.position().add(0, found.getBbHeight() * 0.6, 0);
			Vec3 start = eye.add(0, -0.4, 0);

			for (double d = 0.6; d < start.distanceTo(end); d += 0.35) {
				Vec3 at = start.lerp(end, d / start.distanceTo(end));
				server.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0);
			}

			if (found == null) {
				return InteractionResult.SUCCESS;
			}

			if (found instanceof OctopusEntity || found instanceof KeeperEntity || found instanceof FerreiroEntity
					|| found instanceof WalkingBedEntity || found instanceof com.steelandblood.entity.CastleEntity
					|| found instanceof com.steelandblood.entity.BallerinaEntity || found instanceof com.steelandblood.entity.SoldierEntity) {
				if (player instanceof ServerPlayer reader) {
					reader.sendOverlayMessage(Component.translatable("message.sab.too_heavy"));
				}

				return InteractionResult.SUCCESS;
			}

			Vec3 way = player.position().subtract(found.position());
			double distance = way.horizontalDistance();
			Vec3 flat = way.multiply(1, 0, 1).normalize();
			double speed = Math.min(2.2, Math.max(0, distance - 1.6) * 0.24);
			found.setDeltaMovement(flat.x * speed, Math.clamp(way.y * 0.12 + 0.32, 0.2, 0.9), flat.z * speed);
			found.syncVelocity = true;

			if (found instanceof Mob mob) {
				mob.getNavigation().stop();
			}

			return InteractionResult.SUCCESS;
		}
	}
}
