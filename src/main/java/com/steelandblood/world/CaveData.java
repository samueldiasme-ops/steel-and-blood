package com.steelandblood.world;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.SteelAndBlood;
import com.steelandblood.entity.FerreiroEntity;
import com.steelandblood.entity.ModEntities;

/**
 * O que a caverna precisa lembrar: onde ela está e os marcos do caminho até o Ferreiro,
 * para o som do martelo vir sempre da passagem certa.
 */
public class CaveData extends SavedData {
	/** Ponto de um túnel: distância andando até a arena e qual é o próximo ponto no caminho. */
	public record Mark(BlockPos pos, int distance, int next) {
		static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(
				BlockPos.CODEC.fieldOf("pos").forGetter(Mark::pos),
				Codec.INT.fieldOf("distance").forGetter(Mark::distance),
				Codec.INT.fieldOf("next").forGetter(Mark::next)).apply(i, Mark::new));
	}

	private record Cave(BoundingBox area, BoundingBox arena, List<Mark> marks) {
		static final Codec<Cave> CODEC = RecordCodecBuilder.create(i -> i.group(
				BoundingBox.CODEC.fieldOf("area").forGetter(Cave::area),
				BoundingBox.CODEC.fieldOf("arena").forGetter(Cave::arena),
				Mark.CODEC.listOf().fieldOf("marks").forGetter(Cave::marks)).apply(i, Cave::new));
	}

	private static final Codec<CaveData> CODEC = Cave.CODEC.listOf().xmap(
			list -> new CaveData(list.stream().findFirst()), data -> data.cave.stream().toList());

	private static final SavedDataType<CaveData> TYPE =
			new SavedDataType<>(SteelAndBlood.id("cave"), CaveData::new, CODEC, null);

	private Optional<Cave> cave;

	public CaveData() {
		this.cave = Optional.empty();
	}

	private CaveData(Optional<Cave> cave) {
		this.cave = cave;
	}

	static void set(ServerLevel level, BoundingBox area, BoundingBox arena, List<Mark> marks) {
		CaveData data = level.getDataStorage().computeIfAbsent(TYPE);
		data.cave = Optional.of(new Cave(area, arena, new ArrayList<>(marks)));
		data.setDirty();
	}

	/** Está dentro da caverna, antes da arena? */
	static boolean isInCave(ServerLevel level, BlockPos pos) {
		CaveData data = level.getDataStorage().get(TYPE);
		return data != null && data.cave.isPresent() && data.cave.get().area().isInside(pos)
				&& !data.cave.get().arena().isInside(pos)
				&& data.cave.get().marks().stream().anyMatch(mark -> mark.pos().closerThan(pos, 15));
	}

	/** De onde o martelo "soa" para quem está aqui; vazio fora da caverna ou já na arena. */
	public static Optional<Vec3> hammerFrom(ServerLevel level, Vec3 at) {
		CaveData data = level.getDataStorage().get(TYPE);
		if (data == null || data.cave.isEmpty()) {
			return Optional.empty();
		}
		Cave cave = data.cave.get();
		BlockPos here = BlockPos.containing(at);
		if (!cave.area().isInside(here) || cave.arena().isInside(here)) {
			return Optional.empty();
		}

		Mark near = null;
		double best = 900;
		for (Mark mark : cave.marks()) {
			double d = mark.pos().distToCenterSqr(at.x, at.y, at.z);
			if (d < best) {
				best = d;
				near = mark;
			}
		}
		if (near == null) {
			return Optional.empty();
		}

		Mark ahead = cave.marks().get(cave.marks().get(near.next()).next());
		Vec3 to = Vec3.atCenterOf(ahead.pos()).subtract(at);
		return Optional.of(at.add(to.normalize().scale(10)));
	}

	static void initialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerLevel level : server.getAllLevels()) {
				CaveData data = level.getDataStorage().get(TYPE);
				if (data == null || data.cave.isEmpty()) {
					continue;
				}
				long time = level.getGameTime();
				if (time % 20 == 0) {
					ForgeCave.protectTrader(level, data.cave.get().area());
				}
				if (time % 70 != 0 && time % 70 != 9) {
					continue;
				}
				// o Ferreiro morto não martela mais
				if (ForgeData.isQuiet(level)) {
					continue;
				}
				for (ServerPlayer player : level.players()) {
					hammerFrom(level, player.position()).ifPresent(from -> level.playSound(null, from.x, from.y, from.z,
							ModEntities.HAMMER_HIT, SoundSource.AMBIENT, 0.9F, 0.55F));
				}
			}
		});

		// Dentro da caverna só aparecem os mobs do mod
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			CaveData data = level.getDataStorage().get(TYPE);
			if (data != null && data.cave.isPresent() && entity instanceof net.minecraft.world.entity.Mob mob
					&& mob.getType().getCategory() == MobCategory.MONSTER && !mob.hasCustomName()
					&& !(mob instanceof FerreiroEntity)
					&& !mob.getType().builtInRegistryHolder().is(BossAreas.ALLOWED)
					&& data.cave.get().area().isInside(mob.blockPosition())) {
				BossAreas.discardLater(mob);
			}
		});
	}
}
