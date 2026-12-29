package com.steelandblood.item;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;

import com.steelandblood.entity.BlanketEntity;
import com.steelandblood.entity.ModEntities;

/**
 * Cobertor de Retalhos: embaixo dele os monstros perdem o jogador de vista por 8 segundos.
 * Machucar alguém acaba com o esconderijo, e os chefes acham o jogador mesmo assim.
 */
public class PatchworkBlanketItem extends Item {
	public static final int HIDE_TICKS = 160;
	public static final int COOLDOWN_TICKS = 1200;

	/** Quem está escondido, até que tick do servidor e debaixo de qual cobertor. */
	private record Hiding(int until, BlanketEntity blanket) {
	}

	private static final Map<UUID, Hiding> HIDING = new ConcurrentHashMap<>();

	public PatchworkBlanketItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		// preso nas mãos ou na boca do chefe, não dá para se cobrir
		if (player.isPassenger() || isHiding(player)) {
			return InteractionResult.FAIL;
		}

		if (level instanceof ServerLevel server && player instanceof ServerPlayer hider) {
			BlanketEntity blanket = ModEntities.BLANKET.create(server, EntitySpawnReason.TRIGGERED);
			blanket.cover(hider);
			server.addFreshEntity(blanket);
			HIDING.put(player.getUUID(), new Hiding(server.getServer().getTickCount() + HIDE_TICKS, blanket));
			hider.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, HIDE_TICKS, 0, false, false, false));
			hider.getCooldowns().addCooldown(player.getItemInHand(hand), COOLDOWN_TICKS);
			hider.sendOverlayMessage(Component.translatable("message.sab.hidden"));
			level.playSound(null, player.getX(), player.getY(), player.getZ(), ModEntities.BED_BLANKET, SoundSource.PLAYERS, 1.5F,
					0.9F);
			forget(server, hider);
		}

		return InteractionResult.SUCCESS;
	}

	public static boolean isHiding(Player player) {
		return HIDING.containsKey(player.getUUID());
	}

	/** Quem já estava atrás do jogador desiste. */
	private static void forget(ServerLevel level, ServerPlayer player) {
		for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32))) {
			if (mob.getTarget() == player) {
				mob.setTarget(null);
				mob.getNavigation().stop();
			}

			if (mob.getLastHurtByMob() == player) {
				mob.setLastHurtByMob(null);
			}
		}
	}

	private static void reveal(ServerPlayer player, boolean caught) {
		Hiding hiding = HIDING.remove(player.getUUID());

		if (hiding != null) {
			hiding.blanket.lift();
			player.removeEffect(MobEffects.INVISIBILITY);
			player.sendOverlayMessage(Component.translatable(caught ? "message.sab.revealed" : "message.sab.hidden_end"));
		}
	}

	private static void tick(MinecraftServer server) {
		for (Map.Entry<UUID, Hiding> entry : HIDING.entrySet()) {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());

			if (player == null || !player.isAlive() || entry.getValue().blanket.isRemoved()) {
				HIDING.remove(entry.getKey());

				// morreu, saiu do jogo ou mudou de dimensão
				if (player != null) {
					player.removeEffect(MobEffects.INVISIBILITY);
				}
			} else if (server.getTickCount() >= entry.getValue().until) {
				reveal(player, false);
			} else {
				forget(player.level(), player);
			}
		}
	}

	static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(PatchworkBlanketItem::tick);
		// cada mundo conta o tempo do zero: nada passa de um para o outro
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> HIDING.clear());
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer attacker) {
				reveal(attacker, true);
			}

			return InteractionResult.PASS;
		});
		// flecha, poção ou qualquer outro jeito de machucar também entrega o esconderijo
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (source.getEntity() instanceof ServerPlayer attacker && attacker != entity) {
				reveal(attacker, true);
			}
		});
	}
}
