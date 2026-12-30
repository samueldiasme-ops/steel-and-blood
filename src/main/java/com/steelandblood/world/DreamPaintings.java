package com.steelandblood.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.block.DreamPaintingBlock;
import com.steelandblood.block.ModBlocks;

/** Atravessar a tela: quem encosta no quadro pendurado por um instante entra no reino. */
public final class DreamPaintings {
	/** Meio segundo encostado: ninguém entra só de esbarrar. */
	public static final int TOUCH_TICKS = 10;
	private static final double GAP = 0.12;
	private static final Map<UUID, Integer> TOUCHING = new HashMap<>();

	private DreamPaintings() {
	}

	public static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
				tick(player);
			}
		});
	}

	private static void tick(ServerPlayer player) {
		BlockPos canvas = touched(player);

		if (canvas == null) {
			TOUCHING.remove(player.getUUID());
			return;
		}

		ServerLevel level = player.level();
		BlockState state = level.getBlockState(canvas);
		int ticks = TOUCHING.merge(player.getUUID(), 1, Integer::sum);

		if (state.is(ModBlocks.DREAM_SKETCH)) {
			if (ticks % 40 == 5) {
				player.sendOverlayMessage(Component.translatable("message.sab.sketch"));
			}

			return;
		}

		if (ticks == 2) {
			level.playSound(null, canvas, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.5F, 0.6F);
		}

		level.sendParticles(ParticleTypes.WAX_ON, player.getX(), player.getY() + 1, player.getZ(), 6, 0.4, 0.7, 0.4, 0.5);

		if (ticks < TOUCH_TICKS) {
			return;
		}

		TOUCHING.remove(player.getUUID());
		level.playSound(null, canvas, SoundEvents.PAINTING_BREAK, SoundSource.BLOCKS, 1.5F, 0.6F);
		PaintedKingdom.enter(player, GlobalPos.of(level.dimension(), inFront(level, player, canvas, state)));
	}

	/** Pedaço do quadro em que o corpo do jogador está encostado, ou nada. */
	private static BlockPos touched(ServerPlayer player) {
		if (player.isSpectator() || !player.isAlive() || player.isPassenger()) {
			return null;
		}

		AABB body = player.getBoundingBox();
		BlockPos feet = player.blockPosition();

		for (BlockPos pos : new BlockPos[] { feet, feet.above() }) {
			BlockState state = player.level().getBlockState(pos);

			if (!(state.getBlock() instanceof DreamPaintingBlock)) {
				continue;
			}

			double gap = switch (state.getValue(DreamPaintingBlock.FACING)) {
				case SOUTH -> body.minZ - pos.getZ();
				case EAST -> body.minX - pos.getX();
				case WEST -> pos.getX() + 1 - body.maxX;
				default -> pos.getZ() + 1 - body.maxZ;
			};

			if (gap < GAP) {
				return pos;
			}
		}

		return null;
	}

	/** Na volta, o jogador sai de costas para a tela, um passo à frente dela. */
	private static BlockPos inFront(ServerLevel level, ServerPlayer player, BlockPos canvas, BlockState state) {
		BlockPos feet = new BlockPos(canvas.getX(), player.blockPosition().getY(), canvas.getZ());
		BlockPos front = feet.relative(state.getValue(DreamPaintingBlock.FACING));
		return level.getBlockState(front).getCollisionShape(level, front).isEmpty()
				&& level.getBlockState(front.above()).getCollisionShape(level, front.above()).isEmpty() ? front : feet;
	}

	/** Para onde olhar ao sair: de costas para o quadro que estiver ali, se ainda houver um. */
	static float yawAt(ServerLevel level, BlockPos at, float otherwise) {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			for (int k = 0; k <= 1; k++) {
				for (int up = 0; up <= 1; up++) {
					BlockState state = level.getBlockState(at.relative(facing.getOpposite(), k).above(up));

					if (state.is(ModBlocks.DREAM_PAINTING) && state.getValue(DreamPaintingBlock.FACING) == facing) {
						return facing.toYRot();
					}
				}
			}
		}

		return otherwise;
	}
}
