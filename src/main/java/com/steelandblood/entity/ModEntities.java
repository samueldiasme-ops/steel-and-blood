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

	private static final ResourceKey<EntityType<?>> BED_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("cama_andante"));

	public static final EntityType<WalkingBedEntity> WALKING_BED = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			BED_KEY, EntityType.Builder.of(WalkingBedEntity::new, MobCategory.MONSTER)
					.sized(3.4F, 3.8F)
					.eyeHeight(2.6F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(BED_KEY));

	private static final ResourceKey<EntityType<?>> HANDS_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("maos_da_sombra"));

	public static final EntityType<ShadowHandsEntity> SHADOW_HANDS = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			HANDS_KEY, EntityType.Builder.<ShadowHandsEntity>of(ShadowHandsEntity::new, MobCategory.MISC)
					.sized(1.6F, 0.4F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(2)
					.noLootTable()
					.build(HANDS_KEY));

	private static final ResourceKey<EntityType<?>> BLANKET_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("cobertor_em_uso"));

	public static final EntityType<BlanketEntity> BLANKET = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			BLANKET_KEY, EntityType.Builder.<BlanketEntity>of(BlanketEntity::new, MobCategory.MISC)
					.sized(0.5F, 0.5F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(2)
					.noLootTable()
					.build(BLANKET_KEY));

	private static final ResourceKey<EntityType<?>> PAPA_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("papa_sonhos"));

	public static final EntityType<PapaSonhosEntity> PAPA_SONHOS = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			PAPA_KEY, EntityType.Builder.of(PapaSonhosEntity::new, MobCategory.MONSTER)
					.sized(1.1F, 3.3F)
					.eyeHeight(2.8F)
					.clientTrackingRange(10)
					.build(PAPA_KEY));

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

	public static final SoundEvent BED_LULLABY = register("cama_caixinha");
	public static final SoundEvent BED_CREAK = register("cama_range");
	public static final SoundEvent BED_GROWL = register("cama_rosna");
	public static final SoundEvent BED_ROAR = register("cama_rugido");
	public static final SoundEvent BED_HURT = register("cama_dor");
	public static final SoundEvent BED_DEATH = register("cama_morte");
	public static final SoundEvent BED_STEP = register("cama_passo");
	public static final SoundEvent BED_HAND = register("cama_mao");
	public static final SoundEvent BED_PUDDLE = register("cama_poca");
	public static final SoundEvent BED_JUMP = register("cama_pulo");
	public static final SoundEvent BED_SLAM = register("cama_impacto");
	public static final SoundEvent BED_BREAK = register("cama_quebra");
	public static final SoundEvent BED_SWING = register("cama_porrete");
	public static final SoundEvent BED_BLANKET = register("cama_cobertor");
	public static final SoundEvent BED_CHEW = register("cama_mastiga");
	public static final SoundEvent BED_SPIT = register("cama_cospe");
	public static final SoundEvent PAPA_LULLABY = register("papa_caixinha");
	public static final SoundEvent PAPA_DARK = register("papa_apaga");
	public static final SoundEvent PAPA_APPEAR = register("papa_surge");
	public static final SoundEvent PAPA_SCRATCH = register("papa_arranha");
	public static final SoundEvent PAPA_SCARED = register("papa_medo");
	public static final SoundEvent PAPA_HURT = register("papa_dor");
	public static final SoundEvent PAPA_DEATH = register("papa_morte");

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
		FabricDefaultAttributeRegistry.register(WALKING_BED, WalkingBedEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(PAPA_SONHOS, PapaSonhosEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BIGORNINHA, BigorninhaEntity.createAttributes());
	}

	private ModEntities() {
	}
}
