package com.steelandblood.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.entity.ModEntities;

/** Baldinho do Castelo: por alguns segundos, uma redoma de areia segura todo golpe em quem o usou. */
public class SandBucketItem extends Item {
	public static final int DOME_TICKS = 100;
	public static final int COOLDOWN_TICKS = 1200;
	private static final Map<UUID, Integer> DOMES = new HashMap<>();

	public SandBucketItem(Properties properties) {
		super(properties);
	}

	public static boolean isSafe(Player player) {
		return DOMES.containsKey(player.getUUID());
	}

	static void initialize() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer player) || !isSafe(player)
					|| source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
				return true;
			}

			player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModEntities.CASTLE_ZERO, SoundSource.PLAYERS, 0.8F,
					1.3F);
			return false;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (DOMES.isEmpty()) {
				return;
			}

			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Integer left = DOMES.get(player.getUUID());

				if (left == null) {
					continue;
				}

				double turn = left * 0.31;

				for (int i = 0; i < 9; i++) {
					double high = i / 9.0;
					double wide = 1.5 * Math.sqrt(1 - high * high * 0.9);
					double angle = turn + i * 2.4;
					player.level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
							player.getX() + Math.cos(angle) * wide, player.getY() + high * 2.4, player.getZ() + Math.sin(angle) * wide, 1, 0, 0, 0, 0);
				}

				if (left % 3 == 0) {
					player.level().sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 1.2, player.getZ(), 3, 0.8, 0.8, 0.8, 0);
				}
			}

			DOMES.replaceAll((id, left) -> left - 1);
			DOMES.values().removeIf(left -> left <= 0);
		});
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel) {
			DOMES.put(player.getUUID(), DOME_TICKS);
			player.getCooldowns().addCooldown(player.getItemInHand(hand), COOLDOWN_TICKS);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), ModEntities.CASTLE_SHIELD, SoundSource.PLAYERS, 1.4F, 1.2F);
		}

		return InteractionResult.SUCCESS;
	}
}
