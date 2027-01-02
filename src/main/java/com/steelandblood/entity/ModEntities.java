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
					.sized(2.6F * FerreiroEntity.SCALE, 3.35F * FerreiroEntity.SCALE)
					.eyeHeight(2.8F * FerreiroEntity.SCALE)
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
					.updateInterval(1)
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

	private static final ResourceKey<EntityType<?>> SPARK_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("raio"));

	public static final EntityType<SparkEntity> SPARK = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			SPARK_KEY, EntityType.Builder.<SparkEntity>of(SparkEntity::new, MobCategory.MISC)
					.sized(0.2F, 0.2F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(20)
					.noLootTable()
					.build(SPARK_KEY));

	private static final ResourceKey<EntityType<?>> PAPA_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("papa_sonhos"));

	public static final EntityType<PapaSonhosEntity> PAPA_SONHOS = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			PAPA_KEY, EntityType.Builder.of(PapaSonhosEntity::new, MobCategory.MONSTER)
					.sized(1.2F, 3.4F)
					.eyeHeight(3.0F)
					.clientTrackingRange(10)
					.build(PAPA_KEY));

	private static final ResourceKey<EntityType<?>> FRAMER_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("moldureiro"));

	public static final EntityType<MoldureiroEntity> FRAMER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			FRAMER_KEY, EntityType.Builder.of(MoldureiroEntity::new, MobCategory.MISC)
					.sized(0.7F, 1.98F)
					.eyeHeight(1.7F)
					.clientTrackingRange(10)
					.build(FRAMER_KEY));

	private static final ResourceKey<EntityType<?>> OCTOPUS_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("polvo_do_ralo"));

	public static final EntityType<OctopusEntity> OCTOPUS = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			OCTOPUS_KEY, EntityType.Builder.<OctopusEntity>of(OctopusEntity::new, MobCategory.MONSTER)
					.sized(4.7F * OctopusEntity.SCALE, 4.2F * OctopusEntity.SCALE)
					.eyeHeight(3.0F * OctopusEntity.SCALE)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(OCTOPUS_KEY));

	private static final ResourceKey<EntityType<?>> KEEPER_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("faroleiro_afogado"));

	public static final EntityType<KeeperEntity> KEEPER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			KEEPER_KEY, EntityType.Builder.<KeeperEntity>of(KeeperEntity::new, MobCategory.MONSTER)
					.sized(1.9F * KeeperEntity.SCALE, 5.2F * KeeperEntity.SCALE)
					.eyeHeight(4.6F * KeeperEntity.SCALE)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(KEEPER_KEY));

	private static final ResourceKey<EntityType<?>> UMBRELLA_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("guarda_chuva_viva"));

	public static final EntityType<UmbrellaEntity> UMBRELLA = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			UMBRELLA_KEY, EntityType.Builder.<UmbrellaEntity>of(UmbrellaEntity::new, MobCategory.MONSTER)
					.sized(1.7F, 2.6F)
					.eyeHeight(1.6F)
					.clientTrackingRange(10)
					.build(UMBRELLA_KEY));

	private static final ResourceKey<EntityType<?>> SAILOR_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("marujo_da_garrafa"));

	public static final EntityType<SailorEntity> SAILOR = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			SAILOR_KEY, EntityType.Builder.<SailorEntity>of(SailorEntity::new, MobCategory.MONSTER)
					.sized(1.2F, 2.2F)
					.eyeHeight(1.4F)
					.clientTrackingRange(10)
					.build(SAILOR_KEY));

	private static final ResourceKey<EntityType<?>> LENS_LIZARD_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("lagarto_da_lupa"));

	public static final EntityType<LensLizardEntity> LENS_LIZARD = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			LENS_LIZARD_KEY, EntityType.Builder.<LensLizardEntity>of(LensLizardEntity::new, MobCategory.MONSTER)
					.sized(1.5F, 1.5F)
					.eyeHeight(1.1F)
					.clientTrackingRange(10)
					.build(LENS_LIZARD_KEY));

	private static final ResourceKey<EntityType<?>> BURIED_BEAR_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("urso_enterrado"));

	public static final EntityType<BuriedBearEntity> BURIED_BEAR = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			BURIED_BEAR_KEY, EntityType.Builder.<BuriedBearEntity>of(BuriedBearEntity::new, MobCategory.MONSTER)
					.sized(1.3F, 2.3F)
					.eyeHeight(1.8F)
					.clientTrackingRange(10)
					.build(BURIED_BEAR_KEY));

	private static final ResourceKey<EntityType<?>> LAST_APPLE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("ultima_maca"));

	public static final EntityType<LastAppleEntity> LAST_APPLE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			LAST_APPLE_KEY, EntityType.Builder.<LastAppleEntity>of(LastAppleEntity::new, MobCategory.MONSTER)
					.sized(1.25F, 3.6F)
					.eyeHeight(2.9F)
					.clientTrackingRange(10)
					.build(LAST_APPLE_KEY));

	private static final ResourceKey<EntityType<?>> LAKE_SHOT_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("tiro_do_lago"));

	public static final EntityType<LakeShotEntity> LAKE_SHOT = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			LAKE_SHOT_KEY, EntityType.Builder.<LakeShotEntity>of(LakeShotEntity::new, MobCategory.MISC)
					.sized(0.5F, 0.5F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(10)
					.noLootTable()
					.build(LAKE_SHOT_KEY));

	private static final ResourceKey<EntityType<?>> PLANK_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("tabua"));

	public static final EntityType<PlankEntity> PLANK = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			PLANK_KEY, EntityType.Builder.<PlankEntity>of(PlankEntity::new, MobCategory.MISC)
					.sized(1.9F, 0.2F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(200)
					.noLootTable()
					.build(PLANK_KEY));

	private static final ResourceKey<EntityType<?>> CASTLE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("castelo_esquecido"));

	public static final EntityType<CastleEntity> CASTLE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			CASTLE_KEY, EntityType.Builder.<CastleEntity>of(CastleEntity::new, MobCategory.MONSTER)
					.sized(5.2F, 9.0F)
					.eyeHeight(6.6F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(CASTLE_KEY));

	private static final ResourceKey<EntityType<?>> BALLERINA_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("bailarina_de_gelo"));

	public static final EntityType<BallerinaEntity> BALLERINA = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			BALLERINA_KEY, EntityType.Builder.<BallerinaEntity>of(BallerinaEntity::new, MobCategory.MONSTER)
					.sized(1.7F, 6.2F)
					.eyeHeight(5.6F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(BALLERINA_KEY));

	private static final ResourceKey<EntityType<?>> SOLDIER_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("soldado_que_esperou"));

	public static final EntityType<SoldierEntity> SOLDIER = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			SOLDIER_KEY, EntityType.Builder.<SoldierEntity>of(SoldierEntity::new, MobCategory.MONSTER)
					.sized(4.4F, 13)
					.eyeHeight(11.2F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(SOLDIER_KEY));

	private static final ResourceKey<EntityType<?>> ICE_LINE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("risco_no_gelo"));

	public static final EntityType<IceLineEntity> ICE_LINE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			ICE_LINE_KEY, EntityType.Builder.<IceLineEntity>of(IceLineEntity::new, MobCategory.MISC)
					.sized(0.2F, 0.2F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(20)
					.noLootTable()
					.build(ICE_LINE_KEY));

	private static final ResourceKey<EntityType<?>> TAILOR_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("atelie"));

	/** Dona Linha, Seu Carretel e o Cabideiro. */
	public static final EntityType<TailorEntity> TAILOR = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			TAILOR_KEY, EntityType.Builder.<TailorEntity>of(TailorEntity::new, MobCategory.MISC)
					.sized(0.95F, 1.95F)
					.eyeHeight(1.5F)
					.fireImmune()
					.clientTrackingRange(10)
					.noLootTable()
					.build(TAILOR_KEY));

	private static final ResourceKey<EntityType<?>> HENCHMAN_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("capanga"));

	public static final EntityType<HenchmanEntity> HENCHMAN = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			HENCHMAN_KEY, EntityType.Builder.<HenchmanEntity>of(HenchmanEntity::new, MobCategory.MONSTER)
					.sized(0.7F, 1.9F)
					.eyeHeight(1.6F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(HENCHMAN_KEY));

	private static final ResourceKey<EntityType<?>> BALL_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("bola_de_praia"));

	public static final EntityType<BeachBallEntity> BEACH_BALL = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			BALL_KEY, EntityType.Builder.<BeachBallEntity>of(BeachBallEntity::new, MobCategory.MISC)
					.sized(2.2F, 2.2F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(BALL_KEY));

	private static final ResourceKey<EntityType<?>> CASTLE_PROP_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("coisa_do_castelo"));

	public static final EntityType<CastlePropEntity> CASTLE_PROP = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			CASTLE_PROP_KEY, EntityType.Builder.<CastlePropEntity>of(CastlePropEntity::new, MobCategory.MISC)
					.sized(2.2F, 2.4F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(20)
					.noLootTable()
					.build(CASTLE_PROP_KEY));

	private static final ResourceKey<EntityType<?>> TEMPLE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("templo_da_luz"));

	public static final EntityType<LightTempleEntity> LIGHT_TEMPLE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			TEMPLE_KEY, EntityType.Builder.<LightTempleEntity>of(LightTempleEntity::new, MobCategory.MISC)
					.sized(0.5F, 0.5F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(20)
					.noLootTable()
					.build(TEMPLE_KEY));

	private static final ResourceKey<EntityType<?>> COG_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("engrenagem"));

	public static final EntityType<CogEntity> COG = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			COG_KEY, EntityType.Builder.<CogEntity>of(CogEntity::new, MobCategory.MISC)
					.sized(1.3F, 1.5F)
					.fireImmune()
					.clientTrackingRange(6)
					.updateInterval(20)
					.noSave()
					.noLootTable()
					.build(COG_KEY));

	private static final ResourceKey<EntityType<?>> COG_MACHINE_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("maquina_do_portao"));

	public static final EntityType<CogMachineEntity> COG_MACHINE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			COG_MACHINE_KEY, EntityType.Builder.<CogMachineEntity>of(CogMachineEntity::new, MobCategory.MISC)
					.sized(0.5F, 0.5F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(20)
					.noSave()
					.noLootTable()
					.build(COG_MACHINE_KEY));

	private static final ResourceKey<EntityType<?>> TOY_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("peca_do_mobile"));

	public static final EntityType<ToyEntity> TOY = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			TOY_KEY, EntityType.Builder.<ToyEntity>of(ToyEntity::new, MobCategory.MISC)
					.sized(1.0F, 0.5F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(100)
					.noSave()
					.noLootTable()
					.build(TOY_KEY));

	private static final ResourceKey<EntityType<?>> BATH_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("peca_da_banheira"));

	public static final EntityType<BathEntity> BATH = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			BATH_KEY, EntityType.Builder.<BathEntity>of(BathEntity::new, MobCategory.MISC)
					.sized(1.0F, 1.0F)
					.fireImmune()
					.clientTrackingRange(8)
					.updateInterval(100)
					.noSave()
					.noLootTable()
					.build(BATH_KEY));

	private static final ResourceKey<EntityType<?>> GIANT_DUCK_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, SteelAndBlood.id("patinho_gigante"));

	public static final EntityType<DuckEntity> GIANT_DUCK = Registry.register(BuiltInRegistries.ENTITY_TYPE,
			GIANT_DUCK_KEY, EntityType.Builder.<DuckEntity>of(DuckEntity::new, MobCategory.MISC)
					.sized(5.6F, 7.6F)
					.fireImmune()
					.clientTrackingRange(10)
					.updateInterval(1)
					.noLootTable()
					.build(GIANT_DUCK_KEY));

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
	public static final SoundEvent PAPA_CRAWL = register("papa_rasteja");
	public static final SoundEvent PAPA_FREEZE = register("papa_congela");
	public static final SoundEvent PAPA_BREATH = register("papa_respira");
	public static final SoundEvent PAPA_OPEN = register("papa_abre");
	public static final SoundEvent PAPA_GRAB = register("papa_agarra");
	public static final SoundEvent PAPA_BITE = register("papa_morde");
	public static final SoundEvent PAPA_SCARED = register("papa_medo");
	public static final SoundEvent PAPA_HURT = register("papa_dor");
	public static final SoundEvent PAPA_DEATH = register("papa_morte");

	public static final SoundEvent OCTO_ROAR = register("polvo_rugido");
	public static final SoundEvent OCTO_HURT = register("polvo_dor");
	public static final SoundEvent OCTO_SUCKER = register("polvo_ventosa");
	public static final SoundEvent OCTO_CHAIN = register("polvo_corrente");
	public static final SoundEvent OCTO_SLAM = register("polvo_impacto");
	public static final SoundEvent OCTO_INK = register("polvo_tinta");
	public static final SoundEvent OCTO_SPLAT = register("polvo_poca");
	public static final SoundEvent OCTO_WHIRL = register("polvo_redemoinho");
	public static final SoundEvent OCTO_WAVE = register("polvo_onda");
	public static final SoundEvent OCTO_SHUT = register("polvo_tampa");
	public static final SoundEvent OCTO_POP = register("polvo_estouro");
	public static final SoundEvent OCTO_BITE = register("polvo_mordida");
	public static final SoundEvent OCTO_BUBBLES = register("polvo_bolhas");
	public static final SoundEvent OCTO_GRATE = register("polvo_grelha");
	public static final SoundEvent DUCK = register("polvo_pato");
	public static final SoundEvent OCTO_SWEEP = register("polvo_varre");
	public static final SoundEvent KEEPER_LIGHT = register("faroleiro_luz");
	public static final SoundEvent KEEPER_BURN = register("faroleiro_queima");
	public static final SoundEvent KEEPER_STEP = register("faroleiro_passo");
	public static final SoundEvent KEEPER_ROAR = register("faroleiro_rugido");
	public static final SoundEvent KEEPER_HURT = register("faroleiro_dor");
	public static final SoundEvent KEEPER_ANCHOR = register("faroleiro_ancora");
	public static final SoundEvent KEEPER_ROCK = register("faroleiro_pedra");
	public static final SoundEvent KEEPER_THROW = register("faroleiro_lanca");
	public static final SoundEvent KEEPER_CHAIN = register("faroleiro_puxa");
	public static final SoundEvent KEEPER_PINCH = register("faroleiro_belisco");
	public static final SoundEvent KEEPER_DEATH = register("faroleiro_morte");
	public static final SoundEvent KEEPER_TIDE = register("faroleiro_mare");
	public static final SoundEvent GUARD_STEP = register("esqueleto_passo");
	public static final SoundEvent GUARD_RATTLE = register("esqueleto_canto");
	public static final SoundEvent GUARD_ALERT = register("esqueleto_alerta");
	public static final SoundEvent GUARD_SWING = register("esqueleto_espada_ar");
	public static final SoundEvent GUARD_SLAM = register("esqueleto_espada_chao");
	public static final SoundEvent GUARD_LUNGE = register("esqueleto_escudo_ar");
	public static final SoundEvent GUARD_BASH = register("esqueleto_escudada");
	public static final SoundEvent GUARD_BLOCK = register("esqueleto_bloqueio");
	public static final SoundEvent GUARD_OPEN = register("esqueleto_guarda_abre");
	public static final SoundEvent GUARD_HURT = register("esqueleto_dor");
	public static final SoundEvent GUARD_DEATH = register("esqueleto_morte");
	public static final SoundEvent UMBRELLA_HUM = register("guarda_canto");
	public static final SoundEvent UMBRELLA_TWIRL = register("guarda_gira");
	public static final SoundEvent UMBRELLA_FOLD = register("guarda_fecha");
	public static final SoundEvent UMBRELLA_DIVE = register("guarda_mergulho");
	public static final SoundEvent UMBRELLA_STICK = register("guarda_crava");
	public static final SoundEvent UMBRELLA_TUG = register("guarda_presa");
	public static final SoundEvent UMBRELLA_POP = register("guarda_abre");
	public static final SoundEvent UMBRELLA_WARN = register("guarda_aviso");
	public static final SoundEvent UMBRELLA_BOLT = register("guarda_raio");
	public static final SoundEvent UMBRELLA_HURT = register("guarda_dor");
	public static final SoundEvent UMBRELLA_DEATH = register("guarda_morte");
	public static final SoundEvent SAILOR_STEP = register("marujo_passo");
	public static final SoundEvent LIZARD_STEP = register("lagarto_passo");
	public static final SoundEvent LIZARD_IDLE = register("lagarto_canto");
	public static final SoundEvent LIZARD_NOTICE = register("lagarto_aviso");
	public static final SoundEvent LIZARD_RAISE = register("lagarto_arma");
	public static final SoundEvent LIZARD_BEAM = register("lagarto_raio");
	public static final SoundEvent LIZARD_FIZZLE = register("lagarto_apaga");
	public static final SoundEvent LIZARD_SWING = register("lagarto_cabo");
	public static final SoundEvent LIZARD_SNORE = register("lagarto_ronca");
	public static final SoundEvent LIZARD_HURT = register("lagarto_dor");
	public static final SoundEvent LIZARD_DEATH = register("lagarto_morte");
	public static final SoundEvent BEAR_STEP = register("urso_passo");
	public static final SoundEvent BEAR_IDLE = register("urso_canto");
	public static final SoundEvent BEAR_EAR = register("urso_orelha");
	public static final SoundEvent BEAR_BURST = register("urso_brota");
	public static final SoundEvent BEAR_LEAP = register("urso_salto");
	public static final SoundEvent BEAR_HUG = register("urso_abraco");
	public static final SoundEvent BEAR_SQUEEZE = register("urso_aperta");
	public static final SoundEvent BEAR_RELEASE = register("urso_solta");
	public static final SoundEvent BEAR_SWIPE = register("urso_patada");
	public static final SoundEvent BEAR_DIG = register("urso_enterra");
	public static final SoundEvent BEAR_HURT = register("urso_dor");
	public static final SoundEvent BEAR_DEATH = register("urso_morte");
	public static final SoundEvent ANVIL_STEP = register("bigorninha_passo");
	public static final SoundEvent ANVIL_IDLE = register("bigorninha_canto");
	public static final SoundEvent ANVIL_NOTICE = register("bigorninha_aviso");
	public static final SoundEvent ANVIL_LEAP = register("bigorninha_pulo");
	public static final SoundEvent ANVIL_SLAM = register("bigorninha_pancada");
	public static final SoundEvent ANVIL_INHALE = register("bigorninha_inspira");
	public static final SoundEvent ANVIL_BREATH = register("bigorninha_baforada");
	public static final SoundEvent ANVIL_COUGH = register("bigorninha_tosse");
	public static final SoundEvent ANVIL_EAT = register("bigorninha_come");
	public static final SoundEvent ANVIL_JOY = register("bigorninha_festa");
	public static final SoundEvent ANVIL_SNORE = register("bigorninha_ronca");
	public static final SoundEvent ANVIL_REPAIR = register("bigorninha_conserta");
	public static final SoundEvent ANVIL_HURT = register("bigorninha_dor");
	public static final SoundEvent ANVIL_DEATH = register("bigorninha_morte");
	public static final SoundEvent SAILOR_IDLE = register("marujo_canto");
	public static final SoundEvent SAILOR_SALUTE = register("marujo_saudacao");
	public static final SoundEvent SAILOR_AIM = register("marujo_arma");
	public static final SoundEvent SAILOR_SHAKE = register("marujo_sacode");
	public static final SoundEvent SAILOR_PLUG = register("marujo_tampa");
	public static final SoundEvent SAILOR_OPEN = register("marujo_abre");
	public static final SoundEvent SAILOR_ROLL = register("marujo_rola");
	public static final SoundEvent SAILOR_SLAM = register("marujo_atropela");
	public static final SoundEvent SAILOR_DIZZY = register("marujo_tonto");
	public static final SoundEvent SAILOR_PINCH = register("marujo_belisco");
	public static final SoundEvent SAILOR_CORK = register("marujo_rolha");
	public static final SoundEvent SAILOR_CLOSE = register("marujo_fecha");
	public static final SoundEvent SAILOR_CLINK = register("marujo_tinido");
	public static final SoundEvent SAILOR_HURT = register("marujo_dor");
	public static final SoundEvent SAILOR_DEATH = register("marujo_morte");
	public static final SoundEvent CASTLE_STEP = register("castelo_passo");
	public static final SoundEvent CASTLE_LAUGH = register("castelo_riso");
	public static final SoundEvent CASTLE_GUFFAW = register("castelo_gargalhada");
	public static final SoundEvent CASTLE_MOCK = register("castelo_deboche");
	public static final SoundEvent CASTLE_GRUMBLE = register("castelo_resmungo");
	public static final SoundEvent CASTLE_SNEEZE = register("castelo_espirro");
	public static final SoundEvent CASTLE_LAMENT = register("castelo_lamento");
	public static final SoundEvent CASTLE_TUNE = register("castelo_cantiga");
	public static final SoundEvent CASTLE_ROAR = register("castelo_rugido");
	public static final SoundEvent CASTLE_GREAT_ROAR = register("castelo_rugido_forte");
	public static final SoundEvent CASTLE_SLAM = register("castelo_pancada");
	public static final SoundEvent CASTLE_SHIELD = register("castelo_redoma");
	public static final SoundEvent CASTLE_ZERO = register("castelo_zero");
	public static final SoundEvent CASTLE_SHIELD_DOWN = register("castelo_redoma_cai");
	public static final SoundEvent CASTLE_HURT = register("castelo_dor");
	public static final SoundEvent CASTLE_THROW = register("castelo_joga");
	public static final SoundEvent CASTLE_BUCKET = register("castelo_balde");
	public static final SoundEvent CASTLE_BUCKET_HIT = register("castelo_preso");
	public static final SoundEvent CASTLE_BUCKET_BREAK = register("castelo_balde_quebra");
	public static final SoundEvent CASTLE_SHOOT = register("castelo_cospe");
	public static final SoundEvent CASTLE_TOWER_LAND = register("castelo_torre_cai");
	public static final SoundEvent CASTLE_SUCK = register("castelo_suga");
	public static final SoundEvent CASTLE_GATE = register("castelo_boca");
	public static final SoundEvent CASTLE_BITE = register("castelo_morde");
	public static final SoundEvent CASTLE_CRUMBLE = register("castelo_desmonta");
	public static final SoundEvent CASTLE_AVALANCHE = register("castelo_avalanche");
	public static final SoundEvent CASTLE_RISE = register("castelo_surge");
	public static final SoundEvent CASTLE_QUAKE = register("castelo_terremoto");
	public static final SoundEvent CASTLE_BALL_FLY = register("castelo_zum");
	public static final SoundEvent CASTLE_REBOUND = register("castelo_rebate");
	public static final SoundEvent CASTLE_PADDLE = register("castelo_pa");
	public static final SoundEvent CASTLE_TOWER = register("castelo_torre");
	public static final SoundEvent CASTLE_URCHIN_FLY = register("castelo_ourico_voa");
	public static final SoundEvent CASTLE_URCHIN = register("castelo_ourico");
	public static final SoundEvent CASTLE_GULP = register("castelo_engole");
	public static final SoundEvent CASTLE_CRACK = register("castelo_racha");
	public static final SoundEvent CASTLE_EXPLODE = register("castelo_explode");
	public static final SoundEvent HENCHMAN_RISE = register("capanga_surge");
	public static final SoundEvent HENCHMAN_CHORUS = register("capanga_coro");
	public static final SoundEvent HENCHMAN_CAST = register("capanga_lanca");
	public static final SoundEvent HENCHMAN_CATCH = register("capanga_fisga");
	public static final SoundEvent HENCHMAN_DIG = register("capanga_cava");
	public static final SoundEvent HENCHMAN_SURFACE = register("capanga_sai");
	public static final SoundEvent HENCHMAN_RAKE = register("capanga_ancinhada");
	public static final SoundEvent HENCHMAN_BLOCK = register("capanga_bloqueia");
	public static final SoundEvent HENCHMAN_THRUST = register("capanga_espeta");
	public static final SoundEvent HENCHMAN_FLY = register("capanga_berro");
	public static final SoundEvent HENCHMAN_STUCK = register("capanga_entala");
	public static final SoundEvent HENCHMAN_HURT = register("capanga_dor");
	public static final SoundEvent HENCHMAN_DEATH = register("capanga_morte");
	public static final SoundEvent TOY_NOTE = register("torre_nota");
	public static final SoundEvent TOY_BASS = register("torre_grave");
	public static final SoundEvent TOY_CRANK = register("torre_manivela");
	public static final SoundEvent TOY_DONE = register("torre_fim");
	public static final SoundEvent TOY_SHEET = register("torre_lencol");
	public static final SoundEvent TOY_CRIB = register("torre_cerca");
	public static final SoundEvent TOY_SPRING = register("torre_mola");
	public static final SoundEvent TOY_LAMP = register("torre_abajur");
	public static final SoundEvent TOY_DOMINO = register("torre_domino");
	public static final SoundEvent TOY_STUCK = register("torre_range");
	public static final SoundEvent TOY_WAKE = register("torre_acorda");
	public static final SoundEvent TOY_SLIDE = register("torre_escorrega");
	public static final SoundEvent BATH_QUACK = register("banho_qua");
	public static final SoundEvent BATH_VALVE = register("banho_valvula");
	public static final SoundEvent BATH_JAM = register("banho_trava");
	public static final SoundEvent BATH_FILL = register("banho_enche");
	public static final SoundEvent BATH_FREEZE = register("banho_gelo");
	public static final SoundEvent BATH_CRACK = register("banho_racha");
	public static final SoundEvent BATH_BREAK = register("banho_quebra");
	public static final SoundEvent BATH_DRAIN = register("banho_ralo");
	public static final SoundEvent BATH_PLUG = register("banho_tampa");
	public static final SoundEvent BATH_SPLASH = register("banho_splash");
	public static final SoundEvent BATH_TENTACLE = register("banho_tentaculo");
	public static final SoundEvent BATH_SLAP = register("banho_tapa");
	public static final SoundEvent BATH_LAUGH = register("banho_risada");
	public static final SoundEvent BATH_GATE = register("banho_comporta");
	public static final SoundEvent BATH_BUTTON = register("banho_botao");
	public static final SoundEvent BATH_RIDE = register("banho_descida");
	public static final SoundEvent BATH_CRASH = register("banho_batida");
	public static final SoundEvent BATH_SLIP = register("banho_escapa");
	public static final SoundEvent BATH_FANFARE = register("banho_fim");
	public static final SoundEvent COG_LIFT = register("engrenagem_pega");
	public static final SoundEvent COG_DROP = register("engrenagem_solta");
	public static final SoundEvent COG_FIT = register("engrenagem_encaixa");
	public static final SoundEvent COG_JAM = register("engrenagem_trava");
	public static final SoundEvent COG_SPIT = register("engrenagem_cospe");
	public static final SoundEvent COG_TURN = register("engrenagem_gira");
	public static final SoundEvent COG_GATE = register("engrenagem_portao");
	public static final SoundEvent COG_TICK = register("engrenagem_tique");
	public static final SoundEvent COG_STEP = register("engrenagem_passo");
	public static final SoundEvent SOLDIER_HURT = register("soldado_dor");
	public static final SoundEvent SOLDIER_CREAK = register("soldado_range");
	public static final SoundEvent SOLDIER_WAKES = register("soldado_acorda");
	public static final SoundEvent SOLDIER_STEP = register("soldado_passo");
	public static final SoundEvent SOLDIER_RATCHET = register("soldado_catraca");
	public static final SoundEvent SOLDIER_HOLD = register("soldado_segura");
	public static final SoundEvent SOLDIER_BLADE = register("soldado_lamina");
	public static final SoundEvent SOLDIER_RETURN = register("soldado_volta");
	public static final SoundEvent SOLDIER_SCRAPE = register("soldado_raspa");
	public static final SoundEvent SOLDIER_IMPACT = register("soldado_impacto");
	public static final SoundEvent SOLDIER_RING = register("soldado_anel");
	public static final SoundEvent SOLDIER_SHOULDER = register("soldado_ombro");
	public static final SoundEvent SOLDIER_BREAK = register("soldado_quebra");
	public static final SoundEvent SOLDIER_KNOCK = register("soldado_batida");
	public static final SoundEvent SOLDIER_LEAP = register("soldado_pulo");
	public static final SoundEvent SOLDIER_TAP = register("soldado_toque");
	public static final SoundEvent SOLDIER_CUT = register("soldado_corte");
	public static final SoundEvent SOLDIER_THRUST = register("soldado_estocada");
	public static final SoundEvent SOLDIER_PARRY = register("soldado_apara");
	public static final SoundEvent SOLDIER_BREATH = register("soldado_cansa");
	public static final SoundEvent SOLDIER_WOOD = register("soldado_madeira");
	public static final SoundEvent SOLDIER_WAKE = register("soldado_desperta");
	public static final SoundEvent SOLDIER_TICK = register("soldado_tique");
	public static final SoundEvent SOLDIER_SALUTE = register("soldado_sentido");
	public static final SoundEvent SOLDIER_ATEASE = register("soldado_descanso");
	public static final SoundEvent SOLDIER_SIT = register("soldado_senta");
	public static final SoundEvent SOLDIER_GIFT = register("soldado_medalha");
	public static final SoundEvent SOLDIER_GATE = register("soldado_portao");
	public static final SoundEvent SOLDIER_BUGLE = register("soldado_corneta");
	public static final SoundEvent SOLDIER_ROAR = register("soldado_grito");
	public static final SoundEvent BALLERINA_HURT = register("bailarina_dor");
	public static final SoundEvent BALLERINA_TUNE = register("bailarina_cantiga");
	public static final SoundEvent BALLERINA_BURST = register("bailarina_estoura");
	public static final SoundEvent BALLERINA_TURN = register("bailarina_gira");
	public static final SoundEvent BALLERINA_GLIDE = register("bailarina_patina");
	public static final SoundEvent BALLERINA_BLADE = register("bailarina_lamina");
	public static final SoundEvent BALLERINA_SPIN = register("bailarina_piao");
	public static final SoundEvent BALLERINA_SHARDS = register("bailarina_lascas");
	public static final SoundEvent BALLERINA_JUMP = register("bailarina_salta");
	public static final SoundEvent BALLERINA_LAND = register("bailarina_cai");
	public static final SoundEvent BALLERINA_CRACK = register("bailarina_racha");
	public static final SoundEvent BALLERINA_STUCK = register("bailarina_presa");
	public static final SoundEvent BALLERINA_TWIN = register("bailarina_reflexo");
	public static final SoundEvent BALLERINA_SHATTER = register("bailarina_estilhaca");
	public static final SoundEvent BALLERINA_LIGHT = register("bailarina_holofote");
	public static final SoundEvent BALLERINA_CRY = register("bailarina_grito");
	public static final SoundEvent BALLERINA_FACE = register("bailarina_rosto");
	public static final SoundEvent BALLERINA_TICK = register("bailarina_tique");
	public static final SoundEvent BALLERINA_SNOW = register("bailarina_neve");
	public static final SoundEvent BALLERINA_KEY_FALL = register("bailarina_chave");
	public static final SoundEvent BALLERINA_STAIR = register("bailarina_degrau");
	public static final SoundEvent BALLERINA_BOX = register("bailarina_caixinha");
	public static final SoundEvent TEMPLE_MIRROR = register("templo_espelho");
	public static final SoundEvent TEMPLE_SEAL = register("templo_selo");
	public static final SoundEvent TEMPLE_DARK = register("templo_apaga");
	public static final SoundEvent TEMPLE_DOOR = register("templo_porta");
	public static final SoundEvent BED_DOOR = register("cama_porta");
	public static final SoundEvent BED_BUTTON = register("cama_botao");
	public static final SoundEvent BED_SCREAM = register("cama_grito");
	public static final SoundEvent BED_GROAN = register("cama_gemido");
	public static final SoundEvent BED_FIRE = register("cama_fogo");
	public static final SoundEvent BED_ASH = register("cama_cinza");

	public static final SoundEvent LAST_APPLE_LEAVES = register("ultima_maca_folhas");
	public static final SoundEvent LAST_APPLE_WAKE = register("ultima_maca_acorda");
	public static final SoundEvent LAST_APPLE_STEP = register("ultima_maca_passo");
	public static final SoundEvent LAST_APPLE_IDLE = register("ultima_maca_canto");
	public static final SoundEvent LAST_APPLE_ARM = register("ultima_maca_braco");
	public static final SoundEvent LAST_APPLE_HIT = register("ultima_maca_acerta");
	public static final SoundEvent LAST_APPLE_SHAKE = register("ultima_maca_treme");
	public static final SoundEvent LAST_APPLE_SNOW = register("ultima_maca_neve");
	public static final SoundEvent LAST_APPLE_ROOT = register("ultima_maca_raiz");
	public static final SoundEvent LAST_APPLE_FALLS = register("ultima_maca_cai");
	public static final SoundEvent LAST_APPLE_HURT = register("ultima_maca_dor");
	public static final SoundEvent LAST_APPLE_DEATH = register("ultima_maca_morte");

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
		FabricDefaultAttributeRegistry.register(OCTOPUS, OctopusEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(FRAMER, MoldureiroEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(KEEPER, KeeperEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(UMBRELLA, UmbrellaEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SAILOR, SailorEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(LENS_LIZARD, LensLizardEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BURIED_BEAR, BuriedBearEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(LAST_APPLE, LastAppleEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CASTLE, CastleEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SOLDIER, SoldierEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BALLERINA, BallerinaEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(TAILOR, TailorEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(HENCHMAN, HenchmanEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BIGORNINHA, BigorninhaEntity.createAttributes());
	}

	private ModEntities() {
	}
}
