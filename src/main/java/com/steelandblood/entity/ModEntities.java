package com.steelandblood.entity;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;

import com.steelandblood.SteelAndBlood;

public final class ModEntities {
	private static final ResourceKey<EntityType<?>> FERREIRO_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("ferreiro_caido"));

	public static final EntityType<FerreiroEntity> FERREIRO = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			FERREIRO_KEY, EntityType.Builder.of(FerreiroEntity::new, MobCategory.MONSTER)
					.sized(2.6F, 3.35F)
					.eyeHeight(2.8F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(FERREIRO_KEY));

	/** O som que o Samuel gravou, no giro do martelo. */
	public static final SoundEvent SPIN_SOUND = Registry.register(BuiltInRegistries.SOUND_EVENT,
			SteelAndBlood.id("ferreiro_giro"), SoundEvent.createVariableRangeEvent(SteelAndBlood.id("ferreiro_giro")));

	public static void initialize() {
		FabricDefaultAttributeRegistry.register(FERREIRO, FerreiroEntity.createAttributes());
	}

	private ModEntities() {
	}
}
