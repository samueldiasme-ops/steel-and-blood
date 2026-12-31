package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.ModEntities;
import com.steelandblood.entity.ToyEntity;
import com.steelandblood.world.PaintedKingdom;
import com.steelandblood.world.ToyTower;

/** Leva o jogador junto com a peça em que ele está e o faz descer pelo escorregador de lençol. */
public final class ToyRide {
	private static final double SPEED = 0.46;
	private static int slid = -100;

	private ToyRide() {
	}

	static void tick(Minecraft client) {
		LocalPlayer player = client.player;

		if (client.level == null || player == null || client.isPaused() || client.level.dimension() != PaintedKingdom.LEVEL
				|| player.isSpectator() || player.getAbilities().flying || player.isPassenger() || BossCutscene.active()) {
			return;
		}

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof ToyEntity toy && toy.carries(player)) {
				Vec3 drift = toy.drift();

				if (drift.lengthSqr() > 0) {
					player.move(MoverType.SELF, drift);
				}

				return;
			}
		}

		slide(client, player);
	}

	private static void slide(Minecraft client, LocalPlayer player) {
		if (player.isShiftKeyDown() || !ToyTower.isTower(client.level, player.position())) {
			return;
		}

		Vec3 way = player.position().subtract(Vec3.atLowerCornerOf(ToyTower.origin()));
		int row = (int) Math.floor(-5 - way.x);

		if (row < 0 || row >= ToyTower.SLIDE || way.z < -1.1 || way.z > 2.1) {
			return;
		}

		BlockPos step = ToyTower.origin().offset(-6 - row, 31 - row, 0);
		double over = way.y - (way.x + 37);

		if (over < -0.6 || over > 0.9 || !(client.level.getBlockState(step).getBlock() instanceof StairBlock)) {
			return;
		}

		// puxa para o meio do lençol
		player.setDeltaMovement(-SPEED, Math.min(player.getDeltaMovement().y, -SPEED), (0.5 - way.z) * 0.12);

		if (player.tickCount - slid > 60 || player.tickCount < slid) {
			client.level.playLocalSound(player.getX(), player.getY(), player.getZ(), ModEntities.TOY_SLIDE, SoundSource.PLAYERS, 0.9F, 1, false);
			slid = player.tickCount;
		}
	}
}
