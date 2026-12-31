package com.steelandblood.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.entity.CastleEntity;
import com.steelandblood.entity.OctopusEntity;
import com.steelandblood.entity.PlankEntity;
import com.steelandblood.item.LakeItems;

/** O que a água faz com o jogador: a corrente em espiral do Polvo, as tábuas e a lanterna. */
public final class LakeWater {
	/** Até onde a corrente do ralo alcança. */
	private static final double REACH = 24;
	/** Giro da corrente, em radianos por tick. */
	private static final double SPIN = 0.0065;

	private LakeWater() {
	}

	static void tick(Minecraft client) {
		LocalPlayer player = client.player;

		if (client.level == null || player == null || client.isPaused()) {
			return;
		}

		for (AbstractClientPlayer other : client.level.players()) {
			glow(client, other);
		}

		if (player.isSpectator() || player.getAbilities().flying || player.isPassenger() || BossCutscene.active()) {
			return;
		}

		if (player.isInWater() && LakeItems.walksOnWater(player)) {
			rise(client, player);
		}

		Vec3 fall = player.getDeltaMovement();

		if (fall.y < -0.15 && LakeItems.floats(player)) {
			player.setDeltaMovement(fall.x, Math.max(-0.15, fall.y * 0.7), fall.z);
		}

		PlankEntity plank = plankUnder(client, player);

		if (plank != null) {
			Vec3 drift = plank.drift();
			player.move(MoverType.SELF, new Vec3(drift.x, 0, drift.z));
		}

		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof OctopusEntity boss) {
				current(player, boss, plank != null);
				return;
			}

			if (entity instanceof CastleEntity castle) {
				suck(player, castle);
				return;
			}
		}
	}

	/** A ponte faminta do castelo puxa quem está na frente dela e sem uma parede no caminho. */
	private static void suck(LocalPlayer player, CastleEntity castle) {
		if (!castle.isSucking()) {
			return;
		}

		Vec3 way = castle.mouth().subtract(player.position()).multiply(1, 0, 1);
		Vec3 front = castle.ahead(1, 0).subtract(castle.position()).normalize();
		double distance = way.length();

		if (distance > 24 || distance < 0.6 || way.normalize().dot(front) > -0.35 || castle.isSheltered(player)) {
			return;
		}

		Vec3 pull = way.normalize().scale(player.onGround() ? 0.078 : 0.022);
		player.setDeltaMovement(player.getDeltaMovement().add(pull.x, 0, pull.z));
	}

	/** Com a lanterna, quem está na água sobe até ficar de pé nela. */
	private static void rise(Minecraft client, LocalPlayer player) {
		BlockPos feet = player.blockPosition();

		for (int up = 0; up < 3; up++) {
			BlockPos pos = feet.above(up);

			if (!client.level.getFluidState(pos).is(FluidTags.WATER)) {
				return;
			}

			if (client.level.getFluidState(pos.above()).isEmpty()) {
				Vec3 motion = player.getDeltaMovement();
				double top = pos.getY() + 0.95 - player.getY();
				player.setDeltaMovement(motion.x, Math.max(motion.y, Math.min(0.32, top * 0.5 + 0.06)), motion.z);
				return;
			}
		}

		Vec3 motion = player.getDeltaMovement();
		player.setDeltaMovement(motion.x, Math.max(motion.y, 0.22), motion.z);
	}

	private static PlankEntity plankUnder(Minecraft client, LocalPlayer player) {
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof PlankEntity plank && Math.abs(player.getY() - plank.getBoundingBox().maxY) < 0.12
					&& player.getBoundingBox().inflate(0, 0.15, 0).intersects(plank.getBoundingBox())) {
				return plank;
			}
		}

		return null;
	}

	private static void current(LocalPlayer player, OctopusEntity boss, boolean onPlank) {
		Vec3 offset = player.position().subtract(boss.home());
		double distance = offset.horizontalDistance();
		boolean onWater = player.onGround() && LakeItems.walksOnWater(player) && standsOnWater(player);

		if (distance > REACH || distance < 0.5 || Math.abs(offset.y) > 4 || !player.isInWater() && !onWater && !onPlank) {
			return;
		}

		Vec3 in = new Vec3(-offset.x / distance, 0, -offset.z / distance);
		// a água gira no mesmo sentido das tábuas
		Vec3 around = new Vec3(-offset.z / distance, 0, offset.x / distance);
		double force = boss.current();
		boolean whirl = boss.isWhirling();
		double spin;
		double pull;

		if (onWater || onPlank) {
			// de pé, só o redemoinho puxa, e dá para andar contra ele
			spin = whirl ? 0.012 : 0;
			pull = whirl ? 0.034 : 0;
		} else {
			// na água a velocidade cai 20% por tick: a força compensa isso
			spin = SPIN * Math.min(distance, 14) * (whirl ? 2.6 : force) * 0.2;
			pull = (whirl ? 0.17 : 0.055 * force) * 0.2;
		}

		if (spin == 0 && pull == 0) {
			return;
		}

		player.setDeltaMovement(player.getDeltaMovement().add(around.scale(spin)).add(in.scale(pull)));
	}

	private static boolean standsOnWater(Entity entity) {
		return entity.level().getFluidState(BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ()))
				.is(FluidTags.WATER);
	}

	/** Rastro de luz debaixo de quem anda sobre a água. */
	private static void glow(Minecraft client, AbstractClientPlayer player) {
		if (!player.onGround() || !LakeItems.walksOnWater(player) || !standsOnWater(player)) {
			return;
		}

		for (int i = 0; i < 2; i++) {
			client.level.addParticle(ParticleTypes.WAX_ON, player.getRandomX(0.9), player.getY() + 0.04, player.getRandomZ(0.9), 0,
					0.05, 0);
		}

		if (player.tickCount % 8 == 0 && player.getDeltaMovement().horizontalDistance() > 0.03) {
			client.level.addParticle(ParticleTypes.SPLASH, player.getX(), player.getY() + 0.05, player.getZ(), 0, 0, 0);
		}
	}
}
