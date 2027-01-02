package com.steelandblood.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.entity.FilmedBoss;
import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.SoldierEntity;

/** Caixinha de Música da Bailarina: enquanto ela toca, os inimigos comuns em volta ficam parados, escutando. */
public class MusicBoxItem extends Item {
	public static final int HOLD_TICKS = 100;
	public static final int COOLDOWN_TICKS = 300;
	public static final double REACH = 9;

	private static final String MARK = "sab_escutando";
	/** Quem está parado e por quanto tempo ainda. */
	private static final Map<UUID, Held> HELD = new HashMap<>();

	private static final class Held {
		final Mob mob;
		final boolean free;
		int left = HOLD_TICKS;

		Held(Mob mob) {
			this.mob = mob;
			free = !mob.isNoAi();
		}
	}

	public MusicBoxItem(Properties properties) {
		super(properties);
	}

	public static boolean isHeld(Mob mob) {
		return HELD.containsKey(mob.getUUID());
	}

	private static void release(Mob mob) {
		mob.setNoAi(false);
		mob.removeTag(MARK);
	}

	static void initialize() {
		// se o pedaço do mundo fechou no meio da música, quem estava parado acorda quando ele abrir de novo
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && mob.entityTags().contains(MARK) && !isHeld(mob)) {
				release(mob);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (HELD.isEmpty()) {
				return;
			}

			HELD.values().removeIf(held -> {
				Mob mob = held.mob;

				if (mob.isRemoved() || !mob.isAlive() || --held.left <= 0) {
					if (held.free) {
						release(mob);
					}

					return true;
				}

				mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);

				if (mob.level() instanceof ServerLevel level && held.left % 8 == 0) {
					level.sendParticles(ParticleTypes.NOTE, mob.getX(), mob.getY() + mob.getBbHeight() + 0.3, mob.getZ(), 1, 0.3, 0.1, 0.3, 1);
				}

				return false;
			});
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			// quem estava escutando não pode ficar parado para sempre no mundo salvo
			HELD.values().stream().filter(held -> held.free).forEach(held -> release(held.mob));
			HELD.clear();
		});
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel server) {
			player.getCooldowns().addCooldown(player.getItemInHand(hand), COOLDOWN_TICKS);
			level.playSound(null, player.getX(), player.getY(), player.getZ(), ModEntities.BALLERINA_BOX, SoundSource.PLAYERS, 1.6F, 1.0F);
			server.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1, player.getZ(), 50, 2.5, 0.6, 2.5, 0.05);

			// de todos os chefes, só o soldadinho de dentro do gigante para para ouvir
			for (SoldierEntity soldier : server.getEntitiesOfClass(SoldierEntity.class, player.getBoundingBox().inflate(REACH + 7))) {
				if (soldier.isOver() || soldier.distanceTo(player) > (soldier.isSmall() ? REACH + 1 : REACH + 7)) {
					continue;
				}

				if (!soldier.listen(server) && !soldier.isSmall() && player instanceof net.minecraft.server.level.ServerPlayer reader) {
					reader.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.sab.soldier_big"));
				}
			}

			for (Mob mob : server.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(REACH),
					mob -> mob instanceof Enemy && !(mob instanceof FilmedBoss) && mob.isAlive() && mob.distanceTo(player) <= REACH)) {
				if (!isHeld(mob)) {
					Held held = new Held(mob);
					HELD.put(mob.getUUID(), held);

					if (held.free) {
						mob.addTag(MARK);
					}

					mob.setNoAi(true);
				}
			}
		}

		return InteractionResult.SUCCESS;
	}
}
