package com.steelandblood.entity;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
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

	private static final ResourceKey<EntityType<?>> SKELETON_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("esqueleto_guarda"));

	public static final EntityType<SkeletonGuardEntity> SKELETON_GUARD = Registry.register(
			BuiltInRegistries.ENTITY_TYPE, SKELETON_KEY,
			EntityType.Builder.of(SkeletonGuardEntity::new, MobCategory.MONSTER)
					.sized(1.5F, 4.9F)
					.eyeHeight(4.4F)
					.clientTrackingRange(10)
					.build(SKELETON_KEY));

	private static final ResourceKey<EntityType<?>> ANVIL_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("bigorninha"));

	public static final EntityType<BigorninhaEntity> BIGORNINHA = Registry.register(
			BuiltInRegistries.ENTITY_TYPE, ANVIL_KEY,
			EntityType.Builder.of(BigorninhaEntity::new, MobCategory.CREATURE)
					.sized(1.1F, 1.35F)
					.eyeHeight(1.1F)
					.fireImmune()
					.clientTrackingRange(10)
					.noLootTable()
					.build(ANVIL_KEY));

	/** A música da luta, composta pelo Samuel. */
	public static final SoundEvent MUSIC = register("music.ferreiro");
	/** O som que o Samuel gravou, no giro do martelo. */
	public static final SoundEvent SPIN_SOUND = sound("giro");
	public static final SoundEvent STEP = sound("passo");
	public static final SoundEvent KICK_SWING = sound("chute_ar");
	public static final SoundEvent KICK_HIT = sound("chute_impacto");
	public static final SoundEvent HAMMER_SWING = sound("martelo_ar");
	public static final SoundEvent HAMMER_HIT = sound("martelo_impacto");
	public static final SoundEvent SLAM_HIT = sound("chao_impacto");
	public static final SoundEvent SPIN_WIND = sound("giro_vento");
	public static final SoundEvent CHAIN_DRAG = sound("corrente_arrasta");
	public static final SoundEvent CHAIN_THROW = sound("corrente_lanca");
	public static final SoundEvent CHAIN_PULL = sound("corrente_puxa");
	public static final SoundEvent CHAIN_BREAK = sound("corrente_quebra");
	public static final SoundEvent ROAR = sound("rugido");
	public static final SoundEvent HURT = sound("dor");
	public static final SoundEvent BREATHE = sound("respira");
	public static final SoundEvent DEATH = sound("morte");
	// prontos para as próximas partes (investida e morte final)
	public static final SoundEvent WALL = sound("parede");
	public static final SoundEvent DAZED = sound("tontura");
	public static final SoundEvent STALACTITE = sound("estalactite");

	private static SoundEvent register(String name) {
		Identifier id = SteelAndBlood.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	private static SoundEvent sound(String name) {
		return register("ferreiro_" + name);
	}

	public static void initialize() {
		FabricDefaultAttributeRegistry.register(FERREIRO, FerreiroEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SKELETON_GUARD, SkeletonGuardEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BIGORNINHA, BigorninhaEntity.createAttributes());
	}

	private ModEntities() {
	}
}
