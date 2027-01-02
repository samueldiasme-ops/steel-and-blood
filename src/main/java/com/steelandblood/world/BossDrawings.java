package com.steelandblood.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.steelandblood.block.BossDrawingBlock;
import com.steelandblood.block.BossDrawingBlock.Boss;
import com.steelandblood.block.ModBlocks;
import com.steelandblood.entity.ModEntities;

/** Os desenhos na porta dos chefes: aparecem sozinhos no lugar certo e chamam o chefe de volta. */
public final class BossDrawings {
	/** Onde fica cada desenho, e para onde ele olha. */
	private record Place(Boss boss, BlockPos pos, Direction facing) {
	}

	private static final Place[] PLACES = {
			new Place(Boss.FERREIRO, new BlockPos(770, 27, 739), Direction.NORTH),
			new Place(Boss.CAMA, new BlockPos(135, 69, 195), Direction.EAST),
			new Place(Boss.POLVO, new BlockPos(701, 65, 211), Direction.WEST),
			new Place(Boss.JAMES, new BlockPos(652, 65, 102), Direction.SOUTH),
			new Place(Boss.CASTELO, new BlockPos(114, 72, 747), Direction.SOUTH),
			new Place(Boss.BAILARINA, new BlockPos(438, 69, 169), Direction.WEST),
			new Place(Boss.SOLDADO, new BlockPos(403, 112, 123), Direction.SOUTH) };
	private static final int EVERY = 20;
	private static final double NEAR = 48;

	private BossDrawings() {
	}

	/** Lugar do desenho deste chefe. */
	public static BlockPos place(Boss boss) {
		return PLACES[boss.ordinal()].pos;
	}

	private static EntityType<?> type(Boss boss) {
		return switch (boss) {
			case FERREIRO -> ModEntities.FERREIRO;
			case CAMA -> ModEntities.WALKING_BED;
			case POLVO -> ModEntities.OCTOPUS;
			case JAMES -> ModEntities.KEEPER;
			case CASTELO -> ModEntities.CASTLE;
			case BAILARINA -> ModEntities.BALLERINA;
			case SOLDADO -> ModEntities.SOLDIER;
		};
	}

	private static BlockPos arena(Boss boss) {
		return PaintedMap.get().point(switch (boss) {
			case FERREIRO -> "centro";
			case CAMA -> "cama";
			case POLVO -> "polvo";
			case JAMES -> "faroleiro";
			case CASTELO -> "castelo";
			case BAILARINA -> "bailarina";
			case SOLDADO -> "soldado";
		});
	}

	private static boolean isOut(ServerLevel level, Boss boss) {
		Vec3 arena = Vec3.atBottomCenterOf(arena(boss));

		for (Entity entity : level.getAllEntities()) {
			// sentado no fim, o Soldado não conta mais como solto
			if (entity.getType() == type(boss) && entity.position().distanceTo(arena) < 60
					&& !(entity instanceof com.steelandblood.entity.SoldierEntity soldier && soldier.isResting())) {
				return true;
			}
		}

		return false;
	}

	/** A arena inteira precisa estar carregada para saber se o chefe está lá. */
	private static boolean isArenaLoaded(ServerLevel level, Boss boss) {
		BlockPos arena = arena(boss);
		return level.isPositionEntityTicking(arena);
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % EVERY != 10) {
			return;
		}

		for (Place place : PLACES) {
			Vec3 at = Vec3.atBottomCenterOf(place.pos);

			if (level.players().stream().noneMatch(player -> player.position().distanceTo(at) < NEAR)
					|| !level.isPositionEntityTicking(place.pos) || !isArenaLoaded(level, place.boss)) {
				continue;
			}

			BlockState now = level.getBlockState(place.pos);
			BlockState wanted = ModBlocks.BOSS_DRAWING.defaultBlockState().setValue(BossDrawingBlock.BOSS, place.boss)
					.setValue(BossDrawingBlock.FACING, place.facing)
					.setValue(BossDrawingBlock.FULL, !isOut(level, place.boss));

			BlockState top = wanted.setValue(BossDrawingBlock.TOP, true).setValue(BossDrawingBlock.FULL, false);

			if (level.getBlockState(place.pos.above()) != top) {
				level.setBlock(place.pos.above(), top, Block.UPDATE_ALL);
			}

			if (now == wanted) {
				continue;
			}

			if (!now.is(ModBlocks.BOSS_DRAWING)) {
				if (level.getBlockState(place.pos.below()).getCollisionShape(level, place.pos.below()).isEmpty()) {
					level.setBlock(place.pos.below(), Blocks.SPRUCE_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
				}

			} else if (wanted.getValue(BossDrawingBlock.FULL)) {
				// ele acabou de voltar para o papel
				level.playSound(null, place.pos, SoundEvents.PAINTING_PLACE, SoundSource.BLOCKS, 1.5F, 0.8F);
			}

			level.setBlock(place.pos, wanted, Block.UPDATE_ALL);
		}
	}

	/** Alguém tocou no desenho. */
	public static void touch(ServerLevel level, BlockPos pos, BlockState state, Player player) {
		Boss boss = state.getValue(BossDrawingBlock.BOSS);

		if (level.dimension() != PaintedKingdom.LEVEL || !(player instanceof ServerPlayer)) {
			return;
		}

		if (!isArenaLoaded(level, boss) || isOut(level, boss)) {
			player.sendOverlayMessage(Component.translatable("message.sab.drawing_empty"));
			return;
		}

		BlockPos arena = arena(boss);

		switch (boss) {
			case FERREIRO -> {
				ForgeData.wake(level);
				ForgeGate.raiseLadder(level, arena);
				ForgeArena.placeBoss(level, arena, Vec3.atBottomCenterOf(PaintedMap.get().point("porta")));
			}
			case CAMA -> {
				BedArena.place(level, arena);
				Morning.fall(level);
			}
			case POLVO -> {
				DrainArena.unplug(level, arena);
				DrainArena.place(level, arena);
				Storm.gather(level);
			}
			case JAMES -> KeeperArena.place(level, arena);
			case CASTELO -> {
				CastleArena.place(level, arena);
				DesertSun.set(level, false);
			}
			case BAILARINA -> {
				MirrorLake.place(level, arena);
				MirrorLake.set(level, false);
			}
			case SOLDADO -> {
				SoldierYard.place(level, arena);
				SoldierYard.set(level, false);
			}
		}

		level.setBlock(pos, state.setValue(BossDrawingBlock.FULL, false), Block.UPDATE_ALL);
		Vec3 paper = Vec3.atBottomCenterOf(pos).add(0, 1.2, 0);
		level.sendParticles(ParticleTypes.POOF, paper.x, paper.y, paper.z, 30, 0.4, 0.4, 0.4, 0.05);
		level.sendParticles(ParticleTypes.WAX_ON, paper.x, paper.y, paper.z, 40, 0.6, 0.6, 0.6, 0.6);
		level.playSound(null, pos, SoundEvents.PAINTING_BREAK, SoundSource.BLOCKS, 2.0F, 0.6F);
		level.playSound(null, pos, switch (boss) {
			case FERREIRO -> ModEntities.ROAR;
			case CAMA -> ModEntities.BED_GROWL;
			case POLVO -> ModEntities.OCTO_ROAR;
			case JAMES -> ModEntities.KEEPER_ROAR;
			case CASTELO -> ModEntities.CASTLE_LAUGH;
			case BAILARINA -> ModEntities.BALLERINA_CRY;
			case SOLDADO -> ModEntities.SOLDIER_ROAR;
		}, SoundSource.HOSTILE, 1.6F, 0.8F);

		for (ServerPlayer near : level.players()) {
			if (near.position().distanceTo(paper) < 40) {
				near.sendOverlayMessage(Component.translatable("message.sab.drawing_out", type(boss).getDescription()));
			}
		}
	}
}
