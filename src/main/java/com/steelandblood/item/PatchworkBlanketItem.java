package com.steelandblood.item;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;

/**
 * Cobertor de Retalhos: embaixo dele os monstros perdem o jogador de vista por 8 segundos.
 * Bater em alguém acaba com o esconderijo.
 */
public class PatchworkBlanketItem extends Item {
	public static final int HIDE_TICKS = 160;
	public static final int COOLDOWN_TICKS = 1200;

	/** Quem está escondido e até que tick do servidor. */
	private static final Map<UUID, Integer> HIDING = new HashMap<>();

	public PatchworkBlanketItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel server && player instanceof ServerPlayer hider) {
			HIDING.put(player.getUUID(), server.getServer().getTickCount() + HIDE_TICKS);
			hider.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, HIDE_TICKS, 0, false, false, true));
			hider.getCooldowns().addCooldown(player.getItemInHand(hand), COOLDOWN_TICKS);
			hider.sendOverlayMessage(Component.translatable("message.sab.hidden"));
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1.5F,
					0.7F);
			server.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1, player.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
			forget(server, hider);
		}

		return InteractionResult.SUCCESS;
	}

	public static boolean isHiding(Player player) {
		return HIDING.containsKey(player.getUUID());
	}

	private static void forget(ServerLevel level, ServerPlayer player) {
		for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32))) {
			if (mob.getTarget() == player) {
				mob.setTarget(null);
				mob.setLastHurtByMob(null);
				mob.getNavigation().stop();
			}
		}
	}

	private static void reveal(ServerPlayer player) {
		HIDING.remove(player.getUUID());
		player.removeEffect(MobEffects.INVISIBILITY);
	}

	private static void tick(MinecraftServer server) {
		for (Iterator<Map.Entry<UUID, Integer>> all = HIDING.entrySet().iterator(); all.hasNext();) {
			Map.Entry<UUID, Integer> entry = all.next();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());

			if (player == null || !player.isAlive() || server.getTickCount() >= entry.getValue()) {
				all.remove();
			} else {
				forget(player.level(), player);
			}
		}
	}

	static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(PatchworkBlanketItem::tick);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer attacker && isHiding(attacker)) {
				reveal(attacker);
			}

			return InteractionResult.PASS;
		});
	}
}
