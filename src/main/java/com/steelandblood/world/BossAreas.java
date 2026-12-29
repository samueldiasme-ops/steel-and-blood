package com.steelandblood.world;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.steelandblood.SteelAndBlood;

/**
 * Áreas de boss: nenhum mob aparece dentro delas. Toda arena nova deve chamar {@link #add}.
 * Só passam os tipos listados na tag sab:boss_area_allowed (os próprios chefes).
 */
public class BossAreas extends SavedData {
	private static final TagKey<EntityType<?>> ALLOWED =
			TagKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("boss_area_allowed"));

	private static final Codec<BossAreas> CODEC =
			BoundingBox.CODEC.listOf().xmap(BossAreas::new, data -> data.areas);

	private static final SavedDataType<BossAreas> TYPE =
			new SavedDataType<>(SteelAndBlood.id("boss_areas"), BossAreas::new, CODEC, null);

	/** Mobs a remover no fim do tick (não se remove uma entidade enquanto ela está carregando). */
	private static final List<Mob> PENDING = new ArrayList<>();

	private final List<BoundingBox> areas;

	public BossAreas() {
		this.areas = new ArrayList<>();
	}

	private BossAreas(List<BoundingBox> areas) {
		this.areas = new ArrayList<>(areas);
	}

	public static void add(ServerLevel level, BoundingBox area) {
		BossAreas data = level.getDataStorage().computeIfAbsent(TYPE);

		if (!data.areas.contains(area)) {
			data.areas.add(area);
			data.setDirty();
		}

		// Tira o que já estava dentro quando a arena foi criada
		for (Mob mob : level.getEntitiesOfClass(Mob.class,
				new net.minecraft.world.phys.AABB(area.minX(), area.minY(), area.minZ(),
						area.maxX() + 1, area.maxY() + 1, area.maxZ() + 1))) {
			if (isBlocked(mob)) {
				mob.discard();
			}
		}
	}

	private static boolean isBlocked(Mob mob) {
		// Aldeões, pets domados e mobs com nome que o jogador levar continuam
		return mob.getType().getCategory() != MobCategory.MISC
				&& !mob.hasCustomName()
				&& !(mob instanceof TamableAnimal pet && pet.isTame())
				&& !mob.getType().builtInRegistryHolder().is(ALLOWED);
	}

	public static void initialize() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && isBlocked(mob)) {
				BossAreas data = level.getDataStorage().get(TYPE);

				if (data != null && data.areas.stream().anyMatch(area -> area.isInside(mob.blockPosition()))) {
					PENDING.add(mob);
				}
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			PENDING.forEach(Mob::discard);
			PENDING.clear();
		});
	}
}
